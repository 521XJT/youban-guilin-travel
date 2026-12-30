package com.guilin.tourism.api.controller;

import com.guilin.tourism.common.api.Result;
import com.guilin.tourism.service.map.AmapClient;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * 高德 Web 服务代理接口（对应「地图与定位」页与小程序的地图能力）。
 *
 * <p>三条设计约束：</p>
 * <ol>
 *   <li>key 只在服务端：静态底图走 {@code /static}，前端用 &lt;img&gt; 直接引用，浏览器里看不到 key；</li>
 *   <li>缺 key 不报错：{@code /status} 明确返回 {@code enabled=false} 与回落策略，页面据此显示提示而不是空白；</li>
 *   <li>外部数据必须可辨识：每条 POI / 路线都带 {@code source=amap}，与平台自有坐标分开，</li>
 * </ol>
 *
 * <p>入参坐标统一按 WGS-84 传（与浏览器 Geolocation、平台数据库一致），
 * 由 {@link AmapClient} 内部转 GCJ-02，返回值注明 {@code coordinateSystem=GCJ-02}。</p>
 */
@RestController
@RequestMapping("/api/v1/map")
public class MapController {

    private final AmapClient amap;

    public MapController(AmapClient amap) {
        this.amap = amap;
    }

    /** 能力状态：页面据此决定显示真底图还是示意图。 */
    @GetMapping("/status")
    public Result<Map<String, Object>> status() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("enabled", amap.enabled());
        data.put("provider", amap.provider());
        data.put("coordinateSystem", amap.enabled() ? "GCJ-02" : "WGS-84");
        data.put("capabilities", amap.enabled()
                ? List.of("place/around", "geocode/regeo", "direction/driving", "staticmap", "weather")
                : List.of());
        data.put("fallback", amap.enabled() ? null
                : "未配置 GLT_AMAP_KEY：使用平台自有坐标 + 直线距离，底图显示为示意图");
        return Result.ok(data);
    }

    /** 周边 POI：外部数据，返回项带 source=amap。 */
    @GetMapping("/around")
    public Result<Map<String, Object>> around(@RequestParam double lat,
                                              @RequestParam double lng,
                                              @RequestParam(defaultValue = "3000") int radius,
                                              @RequestParam(required = false) String keywords,
                                              @RequestParam(defaultValue = "10") int limit) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("center", String.format(java.util.Locale.ROOT, "%.4f, %.4f", lat, lng));
        data.put("radius", radius);
        data.put("items", amap.around(lng, lat, radius, keywords, limit));
        data.put("source", "amap");
        data.put("coordinateSystem", "GCJ-02");
        return Result.ok(data);
    }

    @GetMapping("/regeo")
    public Result<Map<String, Object>> regeo(@RequestParam double lat, @RequestParam double lng) {
        return amap.regeo(lng, lat)
                .map(Result::ok)
                .orElseGet(() -> Result.ok(Map.of(
                        "source", "platform",
                        "available", false,
                        "tip", "未配置高德 key 或服务不可用，无法做逆地理编码")));
    }

    /** 驾车路线：里程 / 时长 / 过路费。缺 key 时返回 available=false，前端回落到分段速度模型。 */
    @GetMapping("/route")
    public Result<Map<String, Object>> route(@RequestParam double fromLat,
                                             @RequestParam double fromLng,
                                             @RequestParam double toLat,
                                             @RequestParam double toLng) {
        Map<String, Object> fallback = new LinkedHashMap<>();
        fallback.put("available", false);
        fallback.put("source", "platform");
        fallback.put("straightKm", Math.round(com.guilin.tourism.common.util.GeoUtils
                .distanceKm(fromLat, fromLng, toLat, toLng) * 100) / 100.0);
        fallback.put("tip", "无高德 key：按直线距离 + 分段速度模型估算，属于估计值不是实测");
        return amap.driving(fromLng, fromLat, toLng, toLat)
                .map(Result::ok)
                .orElseGet(() -> Result.ok(fallback));
    }

    @GetMapping("/weather")
    public Result<Map<String, Object>> weather(@RequestParam String adcode) {
        return amap.weather(adcode)
                .map(Result::ok)
                .orElseGet(() -> Result.ok(Map.of("available", false, "source", "platform",
                        "tip", "未配置高德 key，天气数据不可用")));
    }

    /** 静态底图代理：key 留在服务端，浏览器只拿到图片。 */
    @GetMapping(value = "/static", produces = MediaType.IMAGE_PNG_VALUE)
    public ResponseEntity<byte[]> staticMap(@RequestParam double lat,
                                            @RequestParam double lng,
                                            @RequestParam(defaultValue = "11") int zoom,
                                            @RequestParam(defaultValue = "720") int width,
                                            @RequestParam(defaultValue = "420") int height) {
        return amap.staticMap(lng, lat, zoom, width, height)
                .map(bytes -> ResponseEntity.ok()
                        .cacheControl(CacheControl.maxAge(10, TimeUnit.MINUTES).cachePublic())
                        .contentType(MediaType.IMAGE_PNG)
                        .body(bytes))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
