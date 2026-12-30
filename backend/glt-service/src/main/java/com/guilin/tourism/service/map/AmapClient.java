package com.guilin.tourism.service.map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 高德 Web 服务（REST）客户端。
 *
 * <p>为什么放在后端而不是前端直连：</p>
 * <ul>
 *   <li>key 只在服务端，静态底图用 &lt;img&gt; 调本服务的代理接口，前端拿不到 key；</li>
 *   <li>配额与失败重试集中一处，页面不会被第三方超时拖住；</li>
 *   <li>外部数据必须标注来源，这一层统一打 {@code source=amap} 标记，
 *       与平台自有 POI 分开，符合大赛「数据诚实」要求。</li>
 * </ul>
 *
 * <p>没有配置 key（环境变量 {@code GLT_AMAP_KEY}）时 {@link #enabled()} 为 false，
 * 所有方法返回空结果，调用方回落到平台自有坐标 + 直线距离估算，
 * 页面与智能体都不会因为缺 key 而报错。</p>
 *
 * <p>坐标系：平台内部存 WGS-84，高德要求 GCJ-02。入参统一按 WGS-84 传，
 * 这里做一次 {@link #wgs84ToGcj02} 转换；返回值原样带回 GCJ-02 坐标并注明。</p>
 */
@Component
public class AmapClient {

    private static final Logger log = LoggerFactory.getLogger(AmapClient.class);
    private static final long TTL_MS = 10 * 60 * 1000L;
    private static final Duration TIMEOUT = Duration.ofSeconds(3);

    private static final double PI = Math.PI;
    private static final double EE = 0.00669342162296594323;
    private static final double SEMI_MAJOR = 6378245.0;

    private final ObjectMapper mapper;
    private final HttpClient http;
    private final String key;
    private final String baseUrl;
    private final boolean enabled;
    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();

    public AmapClient(ObjectMapper mapper,
                      @Value("${glt.amap.key:}") String key,
                      @Value("${glt.amap.base-url:https://restapi.amap.com}") String baseUrl) {
        this.mapper = mapper;
        this.key = key == null ? "" : key.trim();
        this.baseUrl = baseUrl;
        this.enabled = !this.key.isEmpty();
        this.http = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
        log.info("高德 Web 服务：{}", enabled ? "已启用（key 长度 " + this.key.length() + "）" : "未配置 key，使用平台自有坐标");
    }

    public boolean enabled() {
        return enabled;
    }

    public String provider() {
        return enabled ? "amap" : "platform";
    }

    /** 逆地理编码：坐标 → 结构化地址。 */
    public Optional<Map<String, Object>> regeo(double lng, double lat) {
        if (!enabled) {
            return Optional.empty();
        }
        double[] gcj = wgs84ToGcj02(lng, lat);
        JsonNode root = getJson("/v3/geocode/regeo", Map.of(
                "location", fmt(gcj[0], gcj[1]),
                "extensions", "base"));
        if (root == null) {
            return Optional.empty();
        }
        JsonNode rc = root.path("regeocode");
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("address", rc.path("formatted_address").asText(""));
        JsonNode comp = rc.path("addressComponent");
        out.put("province", comp.path("province").asText(""));
        out.put("city", comp.path("city").asText(""));
        out.put("district", comp.path("district").asText(""));
        out.put("township", comp.path("township").asText(""));
        out.put("longitude", gcj[0]);
        out.put("latitude", gcj[1]);
        out.put("coordinateSystem", "GCJ-02");
        out.put("source", "amap");
        return Optional.of(out);
    }

    /** 周边搜索：按半径取 POI，返回名称、地址、距离（米）与坐标。 */
    public List<Map<String, Object>> around(double lng, double lat, int radius, String keywords, int limit) {
        if (!enabled) {
            return List.of();
        }
        double[] gcj = wgs84ToGcj02(lng, lat);
        Map<String, String> q = new LinkedHashMap<>();
        q.put("location", fmt(gcj[0], gcj[1]));
        q.put("radius", String.valueOf(Math.max(100, Math.min(radius, 50000))));
        q.put("offset", String.valueOf(Math.max(1, Math.min(limit, 25))));
        q.put("page", "1");
        q.put("sortrule", "distance");
        q.put("extensions", "base");
        if (keywords != null && !keywords.isBlank()) {
            q.put("keywords", keywords.trim());
        }
        JsonNode root = getJson("/v3/place/around", q);
        if (root == null) {
            return List.of();
        }
        List<Map<String, Object>> items = new ArrayList<>();
        for (JsonNode poi : root.path("pois")) {
            String location = poi.path("location").asText("");
            String[] pair = location.split(",");
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("name", poi.path("name").asText(""));
            row.put("address", poi.path("address").asText(""));
            row.put("type", poi.path("type").asText(""));
            row.put("distanceMeters", poi.path("distance").asInt(0));
            if (pair.length == 2) {
                row.put("longitude", pair[0]);
                row.put("latitude", pair[1]);
            }
            row.put("source", "amap");
            items.add(row);
        }
        return items;
    }

    /** 驾车路径规划：只取第一条方案的里程、时长与过路费。 */
    public Optional<Map<String, Object>> driving(double fromLng, double fromLat, double toLng, double toLat) {
        if (!enabled) {
            return Optional.empty();
        }
        double[] from = wgs84ToGcj02(fromLng, fromLat);
        double[] to = wgs84ToGcj02(toLng, toLat);
        JsonNode root = getJson("/v3/direction/driving", Map.of(
                "origin", fmt(from[0], from[1]),
                "destination", fmt(to[0], to[1]),
                "extensions", "base",
                "strategy", "0"));
        if (root == null) {
            return Optional.empty();
        }
        JsonNode path = root.path("route").path("paths").path(0);
        if (path.isMissingNode()) {
            return Optional.empty();
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("distanceMeters", path.path("distance").asInt(0));
        out.put("durationSeconds", path.path("duration").asInt(0));
        out.put("tolls", path.path("tolls").asDouble(0));
        out.put("trafficLights", path.path("traffic_lights").asInt(0));
        out.put("steps", path.path("steps").size());
        out.put("source", "amap");
        return Optional.of(out);
    }

    /** 静态底图：返回 PNG 字节，前端用 &lt;img&gt; 直接显示，key 不出后端。 */
    public Optional<byte[]> staticMap(double lng, double lat, int zoom, int width, int height) {
        if (!enabled) {
            return Optional.empty();
        }
        double[] gcj = wgs84ToGcj02(lng, lat);
        int w = Math.max(200, Math.min(width, 1024));
        int h = Math.max(160, Math.min(height, 1024));
        int z = Math.max(3, Math.min(zoom, 17));
        Map<String, String> q = new LinkedHashMap<>();
        q.put("location", fmt(gcj[0], gcj[1]));
        q.put("zoom", String.valueOf(z));
        q.put("size", w + "*" + h);
        q.put("scale", "1");
        q.put("markers", "mid,0x0D7F74,A:" + fmt(gcj[0], gcj[1]));
        byte[] bytes = getBytes("/v3/staticmap", q);
        return Optional.ofNullable(bytes);
    }

    /** 天气：按行政区 adcode 查询实况，失败返回空。 */
    public Optional<Map<String, Object>> weather(String adcode) {
        if (!enabled || adcode == null || adcode.isBlank()) {
            return Optional.empty();
        }
        JsonNode root = getJson("/v3/weather/weatherInfo", Map.of("city", adcode, "extensions", "base"));
        if (root == null) {
            return Optional.empty();
        }
        JsonNode live = root.path("lives").path(0);
        if (live.isMissingNode()) {
            return Optional.empty();
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("province", live.path("province").asText(""));
        out.put("city", live.path("city").asText(""));
        out.put("weather", live.path("weather").asText(""));
        out.put("temperature", live.path("temperature").asText(""));
        out.put("wind", live.path("winddirection").asText("") + live.path("windpower").asText(""));
        out.put("humidity", live.path("humidity").asText(""));
        out.put("reportTime", live.path("reporttime").asText(""));
        out.put("source", "amap");
        return Optional.of(out);
    }

    /** WGS-84 → GCJ-02（国内偏移校正）。境外坐标原样返回。 */
    public static double[] wgs84ToGcj02(double lng, double lat) {
        if (outOfChina(lng, lat)) {
            return new double[]{lng, lat};
        }
        double dLat = transformLat(lng - 105.0, lat - 35.0);
        double dLng = transformLng(lng - 105.0, lat - 35.0);
        double radLat = lat / 180.0 * PI;
        double magic = Math.sin(radLat);
        magic = 1 - EE * magic * magic;
        double sqrtMagic = Math.sqrt(magic);
        dLat = (dLat * 180.0) / ((SEMI_MAJOR * (1 - EE)) / (magic * sqrtMagic) * PI);
        dLng = (dLng * 180.0) / (SEMI_MAJOR / sqrtMagic * Math.cos(radLat) * PI);
        return new double[]{lng + dLng, lat + dLat};
    }

    private static boolean outOfChina(double lng, double lat) {
        return lng < 72.004 || lng > 137.8347 || lat < 0.8293 || lat > 55.8271;
    }

    private static double transformLat(double x, double y) {
        double ret = -100.0 + 2.0 * x + 3.0 * y + 0.2 * y * y + 0.1 * x * y + 0.2 * Math.sqrt(Math.abs(x));
        ret += (20.0 * Math.sin(6.0 * x * PI) + 20.0 * Math.sin(2.0 * x * PI)) * 2.0 / 3.0;
        ret += (20.0 * Math.sin(y * PI) + 40.0 * Math.sin(y / 3.0 * PI)) * 2.0 / 3.0;
        ret += (160.0 * Math.sin(y / 12.0 * PI) + 320 * Math.sin(y * PI / 30.0)) * 2.0 / 3.0;
        return ret;
    }

    private static double transformLng(double x, double y) {
        double ret = 300.0 + x + 2.0 * y + 0.1 * x * x + 0.1 * x * y + 0.1 * Math.sqrt(Math.abs(x));
        ret += (20.0 * Math.sin(6.0 * x * PI) + 20.0 * Math.sin(2.0 * x * PI)) * 2.0 / 3.0;
        ret += (20.0 * Math.sin(x * PI) + 40.0 * Math.sin(x / 3.0 * PI)) * 2.0 / 3.0;
        ret += (150.0 * Math.sin(x / 12.0 * PI) + 300.0 * Math.sin(x / 30.0 * PI)) * 2.0 / 3.0;
        return ret;
    }

    private static String fmt(double lng, double lat) {
        return String.format(java.util.Locale.ROOT, "%.6f,%.6f", lng, lat);
    }

    private JsonNode getJson(String path, Map<String, String> query) {
        byte[] body = getBytes(path, query);
        if (body == null) {
            return null;
        }
        try {
            JsonNode root = mapper.readTree(body);
            if (!"1".equals(root.path("status").asText())) {
                log.warn("高德接口 {} 返回失败：{} {}", path,
                        root.path("info").asText(""), root.path("infocode").asText(""));
                return null;
            }
            return root;
        } catch (Exception e) {
            log.warn("高德接口 {} 解析失败：{}", path, e.getMessage());
            return null;
        }
    }

    private byte[] getBytes(String path, Map<String, String> query) {
        String url = buildUrl(path, query);
        CacheEntry cached = cache.get(url);
        if (cached != null && cached.expiresAt > System.currentTimeMillis()) {
            return cached.body;
        }
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(TIMEOUT)
                    .header("User-Agent", "guilin-smart-tourism/1.0")
                    .GET()
                    .build();
            HttpResponse<byte[]> response = http.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() != 200) {
                log.warn("高德接口 {} HTTP {}", path, response.statusCode());
                return null;
            }
            byte[] body = response.body();
            cache.put(url, new CacheEntry(body, System.currentTimeMillis() + TTL_MS));
            return body;
        } catch (Exception e) {
            // 外部服务不可用不能影响主流程：调用方会回落到平台自有数据
            log.warn("高德接口 {} 调用失败：{}", path, e.getMessage());
            return null;
        }
    }

    private String buildUrl(String path, Map<String, String> query) {
        StringBuilder sb = new StringBuilder(baseUrl).append(path).append("?key=").append(enc(key));
        for (Map.Entry<String, String> entry : query.entrySet()) {
            sb.append('&').append(enc(entry.getKey())).append('=').append(enc(entry.getValue()));
        }
        return sb.toString();
    }

    private static String enc(String value) {
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8);
    }

    private record CacheEntry(byte[] body, long expiresAt) {
    }
}
