package com.guilin.tourism.service.miniapp;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.guilin.tourism.common.api.ResultCode;
import com.guilin.tourism.common.exception.BizException;
import com.guilin.tourism.domain.entity.content.Attraction;
import com.guilin.tourism.domain.entity.content.AttractionTerrain;
import com.guilin.tourism.domain.entity.content.ContentArticle;
import com.guilin.tourism.domain.entity.content.RuralResource;
import com.guilin.tourism.domain.entity.content.ScenicSpot;
import com.guilin.tourism.domain.entity.content.SpotZone;
import com.guilin.tourism.domain.entity.merchant.Product;
import com.guilin.tourism.domain.entity.profile.UserFavorite;
import com.guilin.tourism.domain.entity.profile.VisitorFeedback;
import com.guilin.tourism.domain.entity.route.UserRoute;
import com.guilin.tourism.domain.entity.system.SysConfig;
import com.guilin.tourism.domain.mapper.content.AttractionMapper;
import com.guilin.tourism.domain.mapper.content.AttractionTerrainMapper;
import com.guilin.tourism.domain.mapper.content.ContentArticleMapper;
import com.guilin.tourism.domain.mapper.content.RuralResourceMapper;
import com.guilin.tourism.domain.mapper.content.ScenicSpotMapper;
import com.guilin.tourism.domain.mapper.content.SpotZoneMapper;
import com.guilin.tourism.domain.mapper.merchant.ProductMapper;
import com.guilin.tourism.domain.mapper.profile.UserFavoriteMapper;
import com.guilin.tourism.domain.mapper.profile.VisitorFeedbackMapper;
import com.guilin.tourism.domain.mapper.route.UserRouteMapper;
import com.guilin.tourism.domain.mapper.system.SysConfigMapper;
import com.guilin.tourism.domain.row.ProductCardRow;
import com.guilin.tourism.domain.row.HeatCellRow;
import com.guilin.tourism.service.traffic.TrafficStatService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 小程序游客端专用聚合服务。
 *
 * <p>把「首页一屏要展示的内容」「景区详情页的多块数据」一次组装好，
 * 减少小程序端的请求次数——这在山区别弱网下尤其重要。</p>
 */
@Service
public class MiniAppService {

    private final SysConfigMapper configMapper;
    private final ContentArticleMapper articleMapper;
    private final ScenicSpotMapper spotMapper;
    private final SpotZoneMapper zoneMapper;
    private final AttractionMapper attractionMapper;
    private final AttractionTerrainMapper terrainMapper;
    private final RuralResourceMapper ruralMapper;
    private final UserRouteMapper routeMapper;
    private final ProductMapper productMapper;
    private final VisitorFeedbackMapper feedbackMapper;
    private final UserFavoriteMapper favoriteMapper;
    private final TrafficStatService trafficStatService;
    private final ObjectMapper objectMapper;

    public MiniAppService(SysConfigMapper configMapper, ContentArticleMapper articleMapper,
                          ScenicSpotMapper spotMapper, SpotZoneMapper zoneMapper,
                          AttractionMapper attractionMapper, AttractionTerrainMapper terrainMapper,
                          RuralResourceMapper ruralMapper, UserRouteMapper routeMapper,
                          ProductMapper productMapper, VisitorFeedbackMapper feedbackMapper,
                          UserFavoriteMapper favoriteMapper, TrafficStatService trafficStatService,
                          ObjectMapper objectMapper) {
        this.configMapper = configMapper;
        this.articleMapper = articleMapper;
        this.spotMapper = spotMapper;
        this.zoneMapper = zoneMapper;
        this.attractionMapper = attractionMapper;
        this.terrainMapper = terrainMapper;
        this.ruralMapper = ruralMapper;
        this.routeMapper = routeMapper;
        this.productMapper = productMapper;
        this.feedbackMapper = feedbackMapper;
        this.favoriteMapper = favoriteMapper;
        this.trafficStatService = trafficStatService;
        this.objectMapper = objectMapper;
    }

    /** 人群标签：小程序端选择后用于景点筛选与算法权重 */
    public static final Map<Integer, String> PERSONA_NAMES = Map.of(
            1, "普通游客", 2, "摄影爱好者", 3, "亲子家庭", 4, "老年游客", 5, "徒步爱好者");

    /** 首页整合数据：轮播 + 公告 + 官方路线 + 热门景区 + 乡村打卡点 + 人群标签 */
    public record HomeData(List<Map<String, String>> banners, List<ContentArticle> notices,
                           ContentArticle popupNotice, List<UserRoute> officialRoutes,
                           List<ScenicSpot> hotSpots, List<RuralResource> ruralSpots,
                           List<Map<String, Object>> personas) {
    }

    /** 景区详情：基础信息 + 实时拥挤度 + 景点 + 周边服务 + 公告 */
    public record SpotDetail(ScenicSpot spot, int currentCount, double capacityRate, String crowdLevel,
                             String crowdTip, List<Attraction> attractions,
                             List<ProductCardRow> aroundServices, List<ContentArticle> notices) {
    }

    public HomeData home(int bannerLimit) {
        List<Map<String, String>> banners = new ArrayList<>();
        SysConfig bannerConfig = configMapper.selectOne(Wrappers.<SysConfig>lambdaQuery()
                .eq(SysConfig::getConfigKey, "mini.banner").last("LIMIT 1"));
        if (bannerConfig != null && bannerConfig.getConfigValue() != null) {
            try {
                JsonNode arr = objectMapper.readTree(bannerConfig.getConfigValue());
                for (JsonNode node : arr) {
                    Map<String, String> item = new HashMap<>();
                    item.put("title", node.path("title").asText(""));
                    item.put("image", node.path("image").asText(""));
                    item.put("sub", node.path("sub").asText(""));
                    item.put("tag", node.path("tag").asText(""));
                    banners.add(item);
                }
            } catch (Exception ignored) {
                // 配置格式异常时不影响首页其它内容
            }
        }

        List<ContentArticle> notices = articleMapper.selectList(Wrappers.<ContentArticle>lambdaQuery()
                .eq(ContentArticle::getPublishStatus, 1)
                .in(ContentArticle::getCategory, List.of(1, 2, 5))
                .orderByDesc(ContentArticle::getIsTop)
                .orderByDesc(ContentArticle::getPublishedAt)
                .last("LIMIT " + Math.max(1, Math.min(10, bannerLimit))));

        // 首页弹窗：优先取置顶的客流/限流公告
        ContentArticle popup = notices.stream()
                .filter(n -> n.getIsTop() != null && n.getIsTop() == 1)
                .findFirst().orElse(notices.isEmpty() ? null : notices.get(0));

        List<UserRoute> official = routeMapper.selectList(Wrappers.<UserRoute>lambdaQuery()
                .and(w -> w.eq(UserRoute::getSource, 2).or().eq(UserRoute::getIsRecommended, 1))
                .orderByDesc(UserRoute::getIsRecommended)
                .orderByDesc(UserRoute::getId)
                .last("LIMIT 6"));

        List<ScenicSpot> hotSpots = spotMapper.selectList(Wrappers.<ScenicSpot>lambdaQuery()
                .eq(ScenicSpot::getStatus, 1)
                .orderByDesc(ScenicSpot::getIsPilot)
                .orderByAsc(ScenicSpot::getId)
                .last("LIMIT 6"));

        List<RuralResource> rural = ruralMapper.selectList(Wrappers.<RuralResource>lambdaQuery()
                .eq(RuralResource::getStatus, 1)
                .orderByDesc(RuralResource::getFarmerCount)
                .last("LIMIT 6"));

        List<Map<String, Object>> personas = new ArrayList<>();
        PERSONA_NAMES.forEach((code, name) -> {
            Map<String, Object> item = new HashMap<>();
            item.put("code", code);
            item.put("name", name);
            personas.add(item);
        });
        personas.sort(Comparator.comparing(m -> (Integer) m.get("code")));

        // 给每个景区补一个当前拥挤度，首页直接展示
        return new HomeData(banners, notices, popup, official, hotSpots, rural, personas);
    }

    /** 景区详情 */
    public SpotDetail spotDetail(Long spotId, Long userId) {
        ScenicSpot spot = spotMapper.selectById(spotId);
        if (spot == null) {
            throw new BizException(ResultCode.SPOT_NOT_FOUND);
        }
        int current = 0;
        double rate = 0;
        String crowdLevel = "未知";
        String tip = "暂无实时客流数据";
        try {
            TrafficStatService.Realtime realtime = trafficStatService.realtime(spotId);
            current = realtime.currentCount();
            rate = realtime.capacityRate();
            crowdLevel = realtime.warnLevel();
            if (rate >= 85) {
                tip = "当前承载率 " + rate + "%，接近上限，建议错峰前往或改约次日";
            } else if (rate >= 60) {
                tip = "当前客流偏多（承载率 " + rate + "%），建议 14:00 前或 16:00 后入园";
            } else {
                tip = "当前客流宽松（承载率 " + rate + "%），适合游览";
            }
        } catch (Exception ignored) {
            // 硬件还没上报数据时不影响详情页其它内容
        }

        List<Attraction> attractions = attractionMapper.selectList(Wrappers.<Attraction>lambdaQuery()
                .eq(Attraction::getSpotId, spotId)
                .eq(Attraction::getStatus, 1)
                .orderByAsc(Attraction::getId));

        // 周边服务：该景区下的商品（餐饮、民宿、停车等）
        List<ProductCardRow> around = productMapper.selectProductCards(null, spotId, null);

        List<ContentArticle> notices = articleMapper.selectList(Wrappers.<ContentArticle>lambdaQuery()
                .eq(ContentArticle::getPublishStatus, 1)
                .and(w -> w.eq(ContentArticle::getSpotId, spotId).or().isNull(ContentArticle::getSpotId))
                .orderByDesc(ContentArticle::getPublishedAt)
                .last("LIMIT 5"));

        return new SpotDetail(spot, current, rate, crowdLevel, tip, attractions, around, notices);
    }

    /**
     * 景点列表：支持按人群标签筛选。
     * 人群适配规则：摄影看观景机位、亲子看是否适合儿童、老年看缓坡与爬升、徒步看体力强度。
     */
    public List<Map<String, Object>> attractions(Long spotId, Integer personaType, String keyword, String sortBy) {
        List<Attraction> list = attractionMapper.selectList(Wrappers.<Attraction>lambdaQuery()
                .eq(spotId != null, Attraction::getSpotId, spotId)
                .eq(Attraction::getStatus, 1)
                .like(keyword != null && !keyword.isBlank(), Attraction::getAttrName, keyword)
                .orderByAsc(Attraction::getId));

        Map<Long, AttractionTerrain> terrainMap = new HashMap<>();
        for (AttractionTerrain t : terrainMapper.selectList(Wrappers.<AttractionTerrain>lambdaQuery())) {
            terrainMap.put(t.getAttractionId(), t);
        }

        List<Map<String, Object>> result = new ArrayList<>();
        for (Attraction a : list) {
            AttractionTerrain t = terrainMap.get(a.getId());
            if (!matchPersona(personaType, a, t)) {
                continue;
            }
            Map<String, Object> item = new HashMap<>();
            item.put("id", a.getId());
            item.put("name", a.getAttrName());
            item.put("type", a.getAttrType());
            item.put("regionName", a.getRegionName());
            item.put("ticketPrice", a.getTicketPrice());
            item.put("suggestMinutes", a.getSuggestMinutes());
            item.put("bestTimeDesc", a.getBestTimeDesc());
            item.put("intro", a.getIntro());
            item.put("tags", a.getTags());
            item.put("climbHeight", t == null ? 0 : t.getClimbHeight());
            item.put("walkDistance", t == null ? BigDecimal.ZERO : t.getWalkDistance());
            item.put("difficulty", t == null ? 1 : t.getDifficulty());
            item.put("elderFriendly", t == null || t.getElderFriendly() == null || t.getElderFriendly() == 1);
            item.put("childFriendly", t == null || t.getChildFriendly() == null || t.getChildFriendly() == 1);
            item.put("signalLevel", t == null ? 2 : t.getSignalLevel());
            item.put("terrainRemark", t == null ? "" : t.getRemark());
            item.put("suitablePersonas", suitablePersonas(t));
            result.add(item);
        }

        if ("price".equals(sortBy)) {
            result.sort(Comparator.comparing(m -> ((BigDecimal) m.get("ticketPrice")).doubleValue()));
        } else if ("climb".equals(sortBy)) {
            result.sort(Comparator.comparing(m -> ((Integer) m.get("climbHeight"))));
        }
        return result;
    }

    /** 该景点适合哪些人群（用于列表上的标签展示） */
    private List<String> suitablePersonas(AttractionTerrain t) {
        List<String> names = new ArrayList<>();
        names.add("普通游客");
        if (t != null && t.getDifficulty() != null && t.getDifficulty() >= 3) {
            names.add("徒步爱好者");
        }
        if (t == null || t.getChildFriendly() == null || t.getChildFriendly() == 1) {
            names.add("亲子家庭");
        }
        if (t != null && t.getElderFriendly() != null && t.getElderFriendly() == 1
                && t.getClimbHeight() != null && t.getClimbHeight() <= 150) {
            names.add("老年游客");
        }
        if (t != null && t.getSignalLevel() != null && t.getSignalLevel() >= 3) {
            names.add("摄影爱好者");
        }
        return names;
    }

    private boolean matchPersona(Integer personaType, Attraction a, AttractionTerrain t) {
        if (personaType == null || personaType == 1) {
            return true;
        }
        return switch (personaType) {
            case 2 -> a.getAttrType() != null && (a.getAttrType() == 6 || a.getAttrType() == 1);
            case 3 -> t == null || t.getChildFriendly() == null || t.getChildFriendly() == 1;
            case 4 -> t == null || ((t.getElderFriendly() == null || t.getElderFriendly() == 1)
                    && (t.getClimbHeight() == null || t.getClimbHeight() <= 150));
            case 5 -> t != null && t.getDifficulty() != null && t.getDifficulty() >= 3;
            default -> true;
        };
    }

    /** 官方推荐路线（管理端录入，小程序可直接选用） */
    public List<UserRoute> officialRoutes() {
        return routeMapper.selectList(Wrappers.<UserRoute>lambdaQuery()
                .and(w -> w.eq(UserRoute::getSource, 2).or().eq(UserRoute::getIsRecommended, 1))
                .orderByDesc(UserRoute::getIsRecommended)
                .orderByDesc(UserRoute::getId));
    }

    /** 提交反馈 / 投诉 */
    @Transactional(rollbackFor = Exception.class)
    public VisitorFeedback submitFeedback(Long userId, Integer fbType, String content,
                                          String contact, Long spotId) {
        if (content == null || content.isBlank()) {
            throw new BizException(ResultCode.PARAM_ERROR, "请填写反馈内容");
        }
        VisitorFeedback fb = new VisitorFeedback();
        fb.setUserId(userId);
        fb.setFbType(fbType == null ? 2 : fbType);
        fb.setContent(content);
        fb.setContact(contact);
        fb.setSpotId(spotId);
        fb.setStatus(0);
        fb.setCreatedAt(LocalDateTime.now());
        feedbackMapper.insert(fb);
        return fb;
    }

    /** 我的反馈（含管理端回复） */
    public List<VisitorFeedback> myFeedback(Long userId) {
        return feedbackMapper.selectList(Wrappers.<VisitorFeedback>lambdaQuery()
                .eq(userId != null, VisitorFeedback::getUserId, userId)
                .orderByDesc(VisitorFeedback::getId));
    }

    /** 我的收藏 */
    public List<UserFavorite> favorites(Long userId, Integer bizType) {
        return favoriteMapper.selectList(Wrappers.<UserFavorite>lambdaQuery()
                .eq(UserFavorite::getUserId, userId)
                .eq(bizType != null, UserFavorite::getBizType, bizType)
                .orderByDesc(UserFavorite::getId));
    }

    /** 添加收藏（重复收藏直接忽略） */
    @Transactional(rollbackFor = Exception.class)
    public UserFavorite addFavorite(Long userId, Integer bizType, Long bizId, String bizNo, String bizName) {
        Long exists = favoriteMapper.selectCount(Wrappers.<UserFavorite>lambdaQuery()
                .eq(UserFavorite::getUserId, userId)
                .eq(UserFavorite::getBizType, bizType)
                .eq(bizId != null, UserFavorite::getBizId, bizId)
                .eq(bizNo != null, UserFavorite::getBizNo, bizNo));
        if (exists != null && exists > 0) {
            return favoriteMapper.selectOne(Wrappers.<UserFavorite>lambdaQuery()
                    .eq(UserFavorite::getUserId, userId)
                    .eq(UserFavorite::getBizType, bizType)
                    .last("LIMIT 1"));
        }
        UserFavorite fav = new UserFavorite();
        fav.setUserId(userId);
        fav.setBizType(bizType);
        fav.setBizId(bizId);
        fav.setBizNo(bizNo);
        fav.setBizName(bizName);
        fav.setCreatedAt(LocalDateTime.now());
        favoriteMapper.insert(fav);
        return fav;
    }

    /** 取消收藏 */
    @Transactional(rollbackFor = Exception.class)
    public void removeFavorite(Long userId, Integer bizType, Long bizId, String bizNo) {
        favoriteMapper.delete(Wrappers.<UserFavorite>lambdaQuery()
                .eq(UserFavorite::getUserId, userId)
                .eq(UserFavorite::getBizType, bizType)
                .eq(bizId != null, UserFavorite::getBizId, bizId)
                .eq(bizNo != null, UserFavorite::getBizNo, bizNo));
    }

    /** 离线包：一次返回小程序需要缓存的路线 + 景区资料，用于山区弱网 */
    public Map<String, Object> offlinePackage(Long userId, Long spotId) {
        Map<String, Object> pack = new HashMap<>();
        pack.put("generatedAt", LocalDateTime.now().toString());
        pack.put("spots", spotMapper.selectList(Wrappers.<ScenicSpot>lambdaQuery().eq(ScenicSpot::getStatus, 1)));
        if (spotId != null) {
            pack.put("zones", zoneMapper.selectList(Wrappers.<SpotZone>lambdaQuery().eq(SpotZone::getSpotId, spotId)));
            pack.put("attractions", attractions(spotId, null, null, null));
        }
        pack.put("officialRoutes", officialRoutes());
        pack.put("products", productMapper.selectProductCards(null, null, null).stream().limit(30).toList());
        return pack;
    }

    /** 当前热力（景区页地图用） */
    public List<HeatCellRow> heat(Long spotId) {
        return trafficStatService.heat(spotId, LocalDate.now());
    }
}