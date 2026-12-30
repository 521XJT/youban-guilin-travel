package com.guilin.tourism.service.manage;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.guilin.tourism.common.api.PageResult;
import com.guilin.tourism.common.api.ResultCode;
import com.guilin.tourism.common.exception.BizException;
import com.guilin.tourism.common.util.BizNoGenerator;
import com.guilin.tourism.domain.entity.content.Attraction;
import com.guilin.tourism.domain.entity.content.ContentArticle;
import com.guilin.tourism.domain.entity.content.ScenicSpot;
import com.guilin.tourism.domain.entity.route.RouteItem;
import com.guilin.tourism.domain.entity.route.UserRoute;
import com.guilin.tourism.domain.mapper.content.AttractionMapper;
import com.guilin.tourism.domain.mapper.content.ContentArticleMapper;
import com.guilin.tourism.domain.mapper.content.ScenicSpotMapper;
import com.guilin.tourism.domain.mapper.route.RouteItemMapper;
import com.guilin.tourism.domain.mapper.route.UserRouteMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

/**
 * 景区资源管理服务：景区基础资料、景点、景区公告、游览路线。
 * 对应大创方案里的「景区资源管理模块」。
 *
 * <p>这里维护的数据全部落到 MySQL，小程序端通过 {@code /api/v1/mini/**} 与
 * {@code /api/v1/scenic/**} 读取，形成「管理端配置 → 小程序展示」的闭环。</p>
 */
@Service
public class ManageScenicService {

    private final ScenicSpotMapper spotMapper;
    private final AttractionMapper attractionMapper;
    private final ContentArticleMapper articleMapper;
    private final UserRouteMapper routeMapper;
    private final RouteItemMapper routeItemMapper;

    public ManageScenicService(ScenicSpotMapper spotMapper, AttractionMapper attractionMapper,
                               ContentArticleMapper articleMapper, UserRouteMapper routeMapper,
                               RouteItemMapper routeItemMapper) {
        this.spotMapper = spotMapper;
        this.attractionMapper = attractionMapper;
        this.articleMapper = articleMapper;
        this.routeMapper = routeMapper;
        this.routeItemMapper = routeItemMapper;
    }

    /* ---------------- 景区信息 ---------------- */

    public PageResult<ScenicSpot> pageSpots(String keyword, Integer status, long current, long size) {
        Page<ScenicSpot> page = spotMapper.selectPage(new Page<>(current, size),
                Wrappers.<ScenicSpot>lambdaQuery()
                        .like(keyword != null && !keyword.isBlank(), ScenicSpot::getSpotName, keyword)
                        .eq(status != null, ScenicSpot::getStatus, status)
                        .orderByDesc(ScenicSpot::getIsPilot)
                        .orderByAsc(ScenicSpot::getId));
        return PageResult.of(page.getTotal(), page.getCurrent(), page.getSize(), page.getRecords());
    }

    @Transactional(rollbackFor = Exception.class)
    public ScenicSpot saveSpot(ScenicSpot spot) {
        if (spot.getSpotName() == null || spot.getSpotName().isBlank()) {
            throw new BizException(ResultCode.PARAM_ERROR, "景区名称不能为空");
        }
        if (spot.getMaxCapacity() != null && spot.getMaxCapacity() <= 0) {
            throw new BizException(ResultCode.PARAM_ERROR, "最大承载量必须大于 0");
        }
        if (spot.getId() == null) {
            spot.setSpotCode(spot.getSpotCode() == null ? BizNoGenerator.next("SP") : spot.getSpotCode());
            spot.setStatus(spot.getStatus() == null ? 1 : spot.getStatus());
            spot.setIsPilot(spot.getIsPilot() == null ? 0 : spot.getIsPilot());
            spotMapper.insert(spot);
        } else {
            spotMapper.updateById(spot);
        }
        return spotMapper.selectById(spot.getId());
    }

    /** 逻辑删除：把景区置为停用，不物理删除历史数据 */
    @Transactional(rollbackFor = Exception.class)
    public void disableSpot(Long spotId) {
        ScenicSpot exist = spotMapper.selectById(spotId);
        if (exist == null) {
            throw new BizException(ResultCode.NOT_FOUND, "景区不存在");
        }
        ScenicSpot update = new ScenicSpot();
        update.setId(spotId);
        update.setStatus(0);
        spotMapper.updateById(update);
    }

    /* ---------------- 景点管理 ---------------- */

    /** 景点列表（后台维护用，含停用景点） */
    public List<Attraction> listAttractions(Long spotId, String keyword) {
        return attractionMapper.selectList(Wrappers.<Attraction>lambdaQuery()
                .eq(spotId != null, Attraction::getSpotId, spotId)
                .like(keyword != null && !keyword.isBlank(), Attraction::getAttrName, keyword)
                .orderByAsc(Attraction::getSpotId)
                .orderByAsc(Attraction::getId));
    }

    @Transactional(rollbackFor = Exception.class)
    public Attraction saveAttraction(Attraction attraction) {
        if (attraction.getAttrName() == null || attraction.getAttrName().isBlank()) {
            throw new BizException(ResultCode.PARAM_ERROR, "景点名称不能为空");
        }
        if (attraction.getSpotId() == null) {
            throw new BizException(ResultCode.PARAM_ERROR, "请选择所属景区");
        }
        if (attraction.getId() == null) {
            attraction.setAttrCode(attraction.getAttrCode() == null
                    ? BizNoGenerator.next("AT") : attraction.getAttrCode());
            attraction.setStatus(attraction.getStatus() == null ? 1 : attraction.getStatus());
            attractionMapper.insert(attraction);
        } else {
            attractionMapper.updateById(attraction);
        }
        return attractionMapper.selectById(attraction.getId());
    }

    @Transactional(rollbackFor = Exception.class)
    public Attraction changeAttractionStatus(Long attractionId, int status) {
        Attraction exist = attractionMapper.selectById(attractionId);
        if (exist == null) {
            throw new BizException(ResultCode.NOT_FOUND, "景点不存在");
        }
        Attraction update = new Attraction();
        update.setId(attractionId);
        update.setStatus(status);
        attractionMapper.updateById(update);
        return attractionMapper.selectById(attractionId);
    }

    /* ---------------- 景区公告 ---------------- */

    public PageResult<ContentArticle> pageNotices(Integer category, Integer publishStatus, long current, long size) {
        Page<ContentArticle> page = articleMapper.selectPage(new Page<>(current, size),
                Wrappers.<ContentArticle>lambdaQuery()
                        .eq(category != null, ContentArticle::getCategory, category)
                        .eq(publishStatus != null, ContentArticle::getPublishStatus, publishStatus)
                        .orderByDesc(ContentArticle::getIsTop)
                        .orderByDesc(ContentArticle::getId));
        return PageResult.of(page.getTotal(), page.getCurrent(), page.getSize(), page.getRecords());
    }

    @Transactional(rollbackFor = Exception.class)
    public ContentArticle saveNotice(ContentArticle article) {
        if (article.getTitle() == null || article.getTitle().isBlank()) {
            throw new BizException(ResultCode.PARAM_ERROR, "公告标题不能为空");
        }
        if (article.getId() == null) {
            article.setCategory(article.getCategory() == null ? 1 : article.getCategory());
            if (article.getPublishStatus() == null) {
                article.setPublishStatus(1);
            }
            if (article.getIsTop() == null) {
                article.setIsTop(0);
            }
            if (article.getPublishStatus() == 1) {
                article.setPublishedAt(LocalDateTime.now());
            }
            article.setViewCount(0);
            article.setCreatedAt(LocalDateTime.now());
            article.setUpdatedAt(LocalDateTime.now());
            articleMapper.insert(article);
        } else {
            if (article.getPublishStatus() != null && article.getPublishStatus() == 1
                    && article.getPublishedAt() == null) {
                article.setPublishedAt(LocalDateTime.now());
            }
            article.setUpdatedAt(LocalDateTime.now());
            articleMapper.updateById(article);
        }
        return articleMapper.selectById(article.getId());
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteNotice(Long id) {
        articleMapper.deleteById(id);
    }

    /* ---------------- 游览路线 ---------------- */

    public PageResult<UserRoute> pageRoutes(String keyword, Integer source, Integer recommended,
                                            long current, long size) {
        Page<UserRoute> page = routeMapper.selectPage(new Page<>(current, size),
                Wrappers.<UserRoute>lambdaQuery()
                        .like(keyword != null && !keyword.isBlank(), UserRoute::getRouteName, keyword)
                        .eq(source != null, UserRoute::getSource, source)
                        .eq(recommended != null, UserRoute::getIsRecommended, recommended)
                        .orderByDesc(UserRoute::getIsRecommended)
                        .orderByDesc(UserRoute::getId));
        return PageResult.of(page.getTotal(), page.getCurrent(), page.getSize(), page.getRecords());
    }

    /** 标记 / 取消「推荐到小程序首页」 */
    @Transactional(rollbackFor = Exception.class)
    public UserRoute markRecommended(String routeNo, boolean recommended) {
        UserRoute route = getRoute(routeNo);
        UserRoute update = new UserRoute();
        update.setId(route.getId());
        update.setIsRecommended(recommended ? 1 : 0);
        update.setUpdatedAt(LocalDateTime.now());
        routeMapper.updateById(update);
        return routeMapper.selectById(route.getId());
    }

    /**
     * 官方录入一条推荐线路（区别于游客用算法生成的历史路线）。
     * 传入景点顺序时会同步写入 route_item，小程序路线详情即可展示时间轴。
     */
    @Transactional(rollbackFor = Exception.class)
    public UserRoute createOfficialRoute(String routeName, Long spotId, Double dayCount, Integer budget,
                                         Double totalHours, Integer totalCost, List<Long> attractionIds) {
        if (routeName == null || routeName.isBlank()) {
            throw new BizException(ResultCode.PARAM_ERROR, "路线名称不能为空");
        }
        UserRoute route = new UserRoute();
        route.setRouteNo(BizNoGenerator.nextRouteNo());
        route.setUserId(1L);
        route.setRouteName(routeName.startsWith("官方推荐") ? routeName : "官方推荐 · " + routeName);
        route.setPersonaType(1);
        route.setTravelDate(LocalDate.now().plusDays(7));
        route.setDayCount(BigDecimal.valueOf(dayCount == null ? 1.0 : dayCount));
        route.setBudgetAmount(BigDecimal.valueOf(budget == null ? 500 : budget));
        route.setPowerLevel(1);
        route.setStrategyType(1);
        route.setTotalHours(BigDecimal.valueOf(totalHours == null ? 7.5 : totalHours));
        route.setTotalCost(BigDecimal.valueOf(totalCost == null ? 400 : totalCost));
        route.setTotalWalkKm(BigDecimal.valueOf(5.0));
        route.setTotalClimbM(100);
        route.setCrowdLevel(2);
        route.setMatchScore(BigDecimal.valueOf(95.0));
        route.setPlanStatus(3);
        route.setIsSaved(1);
        route.setSource(2);
        route.setIsRecommended(1);
        route.setCreatedAt(LocalDateTime.now());
        route.setUpdatedAt(LocalDateTime.now());
        routeMapper.insert(route);

        if (attractionIds != null && !attractionIds.isEmpty()) {
            List<Attraction> attractions = attractionMapper.selectBatchIds(attractionIds);
            int seq = 1;
            LocalTime cursor = LocalTime.of(8, 30);
            for (Long attractionId : attractionIds) {
                Attraction attraction = attractions.stream()
                        .filter(a -> a.getId().equals(attractionId)).findFirst().orElse(null);
                if (attraction == null) {
                    continue;
                }
                int stay = attraction.getSuggestMinutes() == null ? 90 : attraction.getSuggestMinutes();
                RouteItem item = new RouteItem();
                item.setRouteId(route.getId());
                item.setSeqNo(seq++);
                item.setItemType(1);
                item.setAttractionId(attraction.getId());
                item.setItemName(attraction.getAttrName());
                item.setStartTime(cursor);
                item.setEndTime(cursor.plusMinutes(stay));
                item.setStayMinutes(stay);
                item.setCostAmount(attraction.getTicketPrice() == null ? BigDecimal.ZERO : attraction.getTicketPrice());
                item.setWalkDistance(BigDecimal.valueOf(1.2));
                item.setClimbHeight(60);
                item.setTransportMode(1);
                item.setCrowdLevel(2);
                item.setTipText("官方推荐线路节点，建议按顺序游览并预留机动时间");
                routeItemMapper.insert(item);
                cursor = cursor.plusMinutes(stay + 30L);
            }
        }
        return routeMapper.selectById(route.getId());
    }

    /** 路线详情节点：后台预览官方线路的时间轴 */
    public List<RouteItem> routeItems(String routeNo) {
        UserRoute route = getRoute(routeNo);
        return routeItemMapper.selectList(Wrappers.<RouteItem>lambdaQuery()
                .eq(RouteItem::getRouteId, route.getId())
                .orderByAsc(RouteItem::getSeqNo));
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteRoute(String routeNo) {
        UserRoute route = getRoute(routeNo);
        routeItemMapper.delete(Wrappers.<RouteItem>lambdaQuery().eq(RouteItem::getRouteId, route.getId()));
        routeMapper.deleteById(route.getId());
    }

    private UserRoute getRoute(String routeNo) {
        UserRoute route = routeMapper.selectOne(Wrappers.<UserRoute>lambdaQuery()
                .eq(UserRoute::getRouteNo, routeNo).last("LIMIT 1"));
        if (route == null) {
            throw new BizException(ResultCode.ROUTE_NOT_FOUND);
        }
        return route;
    }
}