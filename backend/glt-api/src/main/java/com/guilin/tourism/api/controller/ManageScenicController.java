package com.guilin.tourism.api.controller;

import com.guilin.tourism.common.api.PageResult;
import com.guilin.tourism.common.api.Result;
import com.guilin.tourism.domain.entity.content.Attraction;
import com.guilin.tourism.domain.entity.content.ContentArticle;
import com.guilin.tourism.domain.entity.content.ScenicSpot;
import com.guilin.tourism.domain.entity.route.RouteItem;
import com.guilin.tourism.domain.entity.route.UserRoute;
import com.guilin.tourism.service.manage.ManageScenicService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 景区资源管理接口（对应「景区资源管理模块」）。
 *
 * <pre>
 * 景区信息 ：GET/POST/PUT /manage/scenic/spots      POST /manage/scenic/spots/{id}/disable
 * 景点管理 ：GET /manage/scenic/attractions         POST/PUT /manage/scenic/attractions
 *            POST /manage/scenic/attractions/{id}/status
 * 景区公告 ：GET/POST/DELETE /manage/scenic/notices
 * 游览路线 ：GET /manage/scenic/routes              POST /manage/scenic/routes/official
 *            GET /manage/scenic/routes/{routeNo}/items
 *            POST /manage/scenic/routes/{routeNo}/recommend   DELETE /manage/scenic/routes/{routeNo}
 * </pre>
 *
 * <p>这里维护的景区、景点、公告、路线都会同步出现在微信小程序游客端。</p>
 */
@RestController
@RequestMapping("/api/v1/manage/scenic")
public class ManageScenicController {

    private final ManageScenicService service;

    public ManageScenicController(ManageScenicService service) {
        this.service = service;
    }

    @GetMapping("/spots")
    @PreAuthorize("hasAuthority('scenic:manage')")
    public Result<PageResult<ScenicSpot>> spots(@RequestParam(required = false) String keyword,
                                                @RequestParam(required = false) Integer status,
                                                @RequestParam(defaultValue = "1") long page,
                                                @RequestParam(defaultValue = "10") long size) {
        return Result.ok(service.pageSpots(keyword, status, page, size));
    }

    @PostMapping("/spots")
    @PreAuthorize("hasAuthority('scenic:manage')")
    public Result<ScenicSpot> createSpot(@RequestBody ScenicSpot spot) {
        spot.setId(null);
        return Result.ok("景区已新增", service.saveSpot(spot));
    }

    @PutMapping("/spots")
    @PreAuthorize("hasAuthority('scenic:manage')")
    public Result<ScenicSpot> updateSpot(@RequestBody ScenicSpot spot) {
        return Result.ok("景区信息已更新", service.saveSpot(spot));
    }

    @PostMapping("/spots/{spotId}/disable")
    @PreAuthorize("hasAuthority('scenic:manage')")
    public Result<Void> disableSpot(@PathVariable Long spotId) {
        service.disableSpot(spotId);
        return Result.ok("景区已停用", null);
    }

    /* ---------------- 景点 ---------------- */

    @GetMapping("/attractions")
    @PreAuthorize("hasAuthority('scenic:manage')")
    public Result<List<Attraction>> attractions(@RequestParam(required = false) Long spotId,
                                                @RequestParam(required = false) String keyword) {
        return Result.ok(service.listAttractions(spotId, keyword));
    }

    @PostMapping("/attractions")
    @PreAuthorize("hasAuthority('scenic:manage')")
    public Result<Attraction> createAttraction(@RequestBody Attraction attraction) {
        attraction.setId(null);
        return Result.ok("景点已新增", service.saveAttraction(attraction));
    }

    @PutMapping("/attractions")
    @PreAuthorize("hasAuthority('scenic:manage')")
    public Result<Attraction> updateAttraction(@RequestBody Attraction attraction) {
        return Result.ok("景点已更新", service.saveAttraction(attraction));
    }

    @PostMapping("/attractions/{attractionId}/status")
    @PreAuthorize("hasAuthority('scenic:manage')")
    public Result<Attraction> attractionStatus(@PathVariable Long attractionId,
                                               @RequestParam(defaultValue = "1") int status) {
        return Result.ok(status == 1 ? "景点已上架" : "景点已下架",
                service.changeAttractionStatus(attractionId, status));
    }

    /* ---------------- 公告 ---------------- */

    @GetMapping("/notices")
    @PreAuthorize("hasAuthority('scenic:manage')")
    public Result<PageResult<ContentArticle>> notices(@RequestParam(required = false) Integer category,
                                                      @RequestParam(required = false) Integer publishStatus,
                                                      @RequestParam(defaultValue = "1") long page,
                                                      @RequestParam(defaultValue = "10") long size) {
        return Result.ok(service.pageNotices(category, publishStatus, page, size));
    }

    @PostMapping("/notices")
    @PreAuthorize("hasAuthority('scenic:manage')")
    public Result<ContentArticle> saveNotice(@RequestBody ContentArticle article) {
        return Result.ok("公告已保存", service.saveNotice(article));
    }

    @DeleteMapping("/notices/{id}")
    @PreAuthorize("hasAuthority('scenic:manage')")
    public Result<Void> deleteNotice(@PathVariable Long id) {
        service.deleteNotice(id);
        return Result.ok("公告已删除", null);
    }

    /* ---------------- 路线 ---------------- */

    @GetMapping("/routes")
    @PreAuthorize("hasAuthority('scenic:manage')")
    public Result<PageResult<UserRoute>> routes(@RequestParam(required = false) String keyword,
                                                @RequestParam(required = false) Integer source,
                                                @RequestParam(required = false) Integer recommended,
                                                @RequestParam(defaultValue = "1") long page,
                                                @RequestParam(defaultValue = "10") long size) {
        return Result.ok(service.pageRoutes(keyword, source, recommended, page, size));
    }

    @GetMapping("/routes/{routeNo}/items")
    @PreAuthorize("hasAuthority('scenic:manage')")
    public Result<List<RouteItem>> routeItems(@PathVariable String routeNo) {
        return Result.ok(service.routeItems(routeNo));
    }

    @PostMapping("/routes/official")
    @PreAuthorize("hasAuthority('scenic:manage')")
    public Result<UserRoute> createOfficial(@RequestParam String routeName,
                                            @RequestParam(required = false) Long spotId,
                                            @RequestParam(required = false) Double dayCount,
                                            @RequestParam(required = false) Integer budget,
                                            @RequestParam(required = false) Double totalHours,
                                            @RequestParam(required = false) Integer totalCost,
                                            @RequestParam(required = false) List<Long> attractionIds) {
        return Result.ok("官方线路已录入",
                service.createOfficialRoute(routeName, spotId, dayCount, budget, totalHours, totalCost, attractionIds));
    }

    @PostMapping("/routes/{routeNo}/recommend")
    @PreAuthorize("hasAuthority('scenic:manage')")
    public Result<UserRoute> recommend(@PathVariable String routeNo,
                                       @RequestParam(defaultValue = "true") boolean recommended) {
        return Result.ok(recommended ? "已推荐到小程序首页" : "已取消推荐",
                service.markRecommended(routeNo, recommended));
    }

    @DeleteMapping("/routes/{routeNo}")
    @PreAuthorize("hasAuthority('scenic:manage')")
    public Result<Void> deleteRoute(@PathVariable String routeNo) {
        service.deleteRoute(routeNo);
        return Result.ok("路线已删除", null);
    }
}