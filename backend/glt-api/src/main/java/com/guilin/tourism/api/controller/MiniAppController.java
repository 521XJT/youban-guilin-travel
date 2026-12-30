package com.guilin.tourism.api.controller;

import com.guilin.tourism.common.api.Result;
import com.guilin.tourism.domain.entity.profile.UserFavorite;
import com.guilin.tourism.domain.entity.profile.VisitorFeedback;
import com.guilin.tourism.domain.row.HeatCellRow;
import com.guilin.tourism.service.miniapp.MiniAppLoginService;
import com.guilin.tourism.service.miniapp.MiniAppService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 小程序游客端接口（对应小程序的首页 / 景区游览 / 个人中心模块）。
 *
 * <pre>
 * POST /api/v1/mini/login                     微信一键登录（演示：code 派生 openid 落库）
 * GET  /api/v1/mini/home                      首页整合数据（轮播 / 公告 / 官方路线 / 热门景区 / 打卡点 / 人群标签）
 * GET  /api/v1/mini/spot/{spotId}             景区详情（含实时拥挤度与错峰建议、周边服务、公告）
 * GET  /api/v1/mini/attractions               景点列表（按人群标签 / 关键词 / 排序筛选）
 * GET  /api/v1/mini/official-routes           管理端录入的官方推荐路线
 * GET  /api/v1/mini/heat                      景区热力分布（地图用）
 * GET  /api/v1/mini/offline-package           离线包（路线 + 景区资料 + 商品，用于山区弱网）
 * POST /api/v1/mini/feedback                  提交投诉 / 建议
 * GET  /api/v1/mini/feedback                  我的反馈（含管理端回复）
 * GET  /api/v1/mini/favorites                 我的收藏
 * POST /api/v1/mini/favorites                 添加收藏
 * POST /api/v1/mini/favorites/remove          取消收藏
 * </pre>
 *
 * <p>这些接口对小程序开放匿名访问（浏览与下单不需要登录态），
 * 需要身份的操作通过 userId 区分，接正式微信登录后应改为登录态校验。</p>
 */
@RestController
@RequestMapping("/api/v1/mini")
public class MiniAppController {

    private final MiniAppService service;
    private final MiniAppLoginService loginService;
    private final com.guilin.tourism.service.traffic.TrafficForecastService forecastService;
    private final com.guilin.tourism.service.miniapp.VisitorAdvisorService advisorService;

    public MiniAppController(MiniAppService service, MiniAppLoginService loginService,
                             com.guilin.tourism.service.traffic.TrafficForecastService forecastService,
                             com.guilin.tourism.service.miniapp.VisitorAdvisorService advisorService) {
        this.service = service;
        this.loginService = loginService;
        this.forecastService = forecastService;
        this.advisorService = advisorService;
    }

    /**
     * 出行建议（游客端智能决策）：把实时客流 + 当日预测折算成「先去哪、几点去、几点避开」。
     */
    @GetMapping("/travel-advice")
    public Result<com.guilin.tourism.service.miniapp.VisitorAdvisorService.Advice> travelAdvice(
            @RequestParam Long spotId,
            @RequestParam(required = false) String date) {
        return Result.ok(advisorService.travelAdvice(spotId,
                (date == null || date.isBlank()) ? null : java.time.LocalDate.parse(date)));
    }

    /**
     * 行程体检：检查游客自排行程的时间冲突、跨景区赶路时间、高峰时段与开闭园越界。
     */
    @PostMapping("/itinerary/check")
    @SuppressWarnings("unchecked")
    public Result<com.guilin.tourism.service.miniapp.VisitorAdvisorService.CheckResult> checkItinerary(
            @RequestBody Map<String, Object> body) {
        List<com.guilin.tourism.service.miniapp.VisitorAdvisorService.PlanItem> items = new java.util.ArrayList<>();
        Object raw = body.get("items");
        if (raw instanceof List<?> list) {
            for (Object o : list) {
                if (!(o instanceof Map)) {
                    continue;
                }
                Map<String, Object> m = (Map<String, Object>) o;
                items.add(new com.guilin.tourism.service.miniapp.VisitorAdvisorService.PlanItem(
                        m.get("spotId") == null ? null : Long.valueOf(String.valueOf(m.get("spotId"))),
                        m.get("spotName") == null ? null : String.valueOf(m.get("spotName")),
                        m.get("date") == null ? null : String.valueOf(m.get("date")),
                        m.get("arriveHour") == null ? null : Integer.valueOf(String.valueOf(m.get("arriveHour"))),
                        m.get("stayHours") == null ? null : Integer.valueOf(String.valueOf(m.get("stayHours")))));
            }
        }
        return Result.ok(advisorService.checkItinerary(items));
    }

    /**
     * 个性化推荐：按游客画像（人群标签）对同一个景区给出亲子 / 银发 / 摄影三套差异化方案。
     */
    @GetMapping("/personalize")
    public Result<com.guilin.tourism.service.miniapp.VisitorAdvisorService.Personalize> personalize(
            @RequestParam(required = false) Long userId,
            @RequestParam Long spotId,
            @RequestParam(required = false) String date,
            @RequestParam(required = false, defaultValue = "false") boolean avoidCrowd) {
        return Result.ok(advisorService.personalize(userId, spotId,
                (date == null || date.isBlank()) ? null : java.time.LocalDate.parse(date), avoidCrowd));
    }

    /**
     * 客流预测（游客端）：明天/指定日期的小时级客流预测、峰值时段与错峰建议。
     * 路线规划用的就是这份预测数据。
     */
    @GetMapping("/forecast")
    public Result<com.guilin.tourism.service.traffic.TrafficForecastService.Forecast> forecast(
            @RequestParam Long spotId,
            @RequestParam(required = false) String date) {
        java.time.LocalDate target = (date == null || date.isBlank())
                ? null : java.time.LocalDate.parse(date);
        return Result.ok(forecastService.forecast(spotId, target));
    }

    /** 微信登录：请求体 {code, nickname, avatarUrl} */
    @PostMapping("/login")
    public Result<Map<String, Object>> login(@RequestBody Map<String, Object> body) {
        return Result.ok("登录成功", loginService.wxLogin(
                body.get("code") == null ? null : String.valueOf(body.get("code")),
                body.get("nickname") == null ? null : String.valueOf(body.get("nickname")),
                body.get("avatarUrl") == null ? null : String.valueOf(body.get("avatarUrl"))));
    }

    @GetMapping("/home")
    public Result<MiniAppService.HomeData> home(@RequestParam(defaultValue = "5") int bannerLimit) {
        return Result.ok(service.home(bannerLimit));
    }

    @GetMapping("/spot/{spotId}")
    public Result<MiniAppService.SpotDetail> spotDetail(@PathVariable Long spotId,
                                                        @RequestParam(required = false) Long userId) {
        return Result.ok(service.spotDetail(spotId, userId));
    }

    @GetMapping("/attractions")
    public Result<List<Map<String, Object>>> attractions(@RequestParam(required = false) Long spotId,
                                                         @RequestParam(required = false) Integer persona,
                                                         @RequestParam(required = false) String keyword,
                                                         @RequestParam(required = false) String sort) {
        return Result.ok(service.attractions(spotId, persona, keyword, sort));
    }

    @GetMapping("/official-routes")
    public Result<List<com.guilin.tourism.domain.entity.route.UserRoute>> officialRoutes() {
        return Result.ok(service.officialRoutes());
    }

    @GetMapping("/heat")
    public Result<List<HeatCellRow>> heat(@RequestParam Long spotId) {
        return Result.ok(service.heat(spotId));
    }

    @GetMapping("/offline-package")
    public Result<Map<String, Object>> offlinePackage(@RequestParam(required = false) Long userId,
                                                      @RequestParam(required = false) Long spotId) {
        return Result.ok(service.offlinePackage(userId, spotId));
    }

    /** 提交反馈：请求体 {userId, fbType, content, contact, spotId} */
    @PostMapping("/feedback")
    public Result<VisitorFeedback> feedback(@RequestBody Map<String, Object> body) {
        Long userId = body.get("userId") == null ? null : Long.valueOf(String.valueOf(body.get("userId")));
        Long spotId = body.get("spotId") == null ? null : Long.valueOf(String.valueOf(body.get("spotId")));
        Integer fbType = body.get("fbType") == null ? 2 : Integer.valueOf(String.valueOf(body.get("fbType")));
        VisitorFeedback fb = service.submitFeedback(userId, fbType,
                body.get("content") == null ? null : String.valueOf(body.get("content")),
                body.get("contact") == null ? null : String.valueOf(body.get("contact")),
                spotId);
        return Result.ok("反馈已提交，平台管理员会尽快回复", fb);
    }

    @GetMapping("/feedback")
    public Result<List<VisitorFeedback>> myFeedback(@RequestParam(required = false) Long userId) {
        return Result.ok(service.myFeedback(userId));
    }

    @GetMapping("/favorites")
    public Result<List<UserFavorite>> favorites(@RequestParam Long userId,
                                                @RequestParam(required = false) Integer bizType) {
        return Result.ok(service.favorites(userId, bizType));
    }

    /** 添加收藏：请求体 {userId, bizType, bizId, bizNo, bizName} */
    @PostMapping("/favorites")
    public Result<UserFavorite> addFavorite(@RequestBody Map<String, Object> body) {
        UserFavorite fav = service.addFavorite(
                Long.valueOf(String.valueOf(body.get("userId"))),
                Integer.valueOf(String.valueOf(body.getOrDefault("bizType", 1))),
                body.get("bizId") == null ? null : Long.valueOf(String.valueOf(body.get("bizId"))),
                body.get("bizNo") == null ? null : String.valueOf(body.get("bizNo")),
                body.get("bizName") == null ? null : String.valueOf(body.get("bizName")));
        return Result.ok("已加入收藏", fav);
    }

    @PostMapping("/favorites/remove")
    public Result<Void> removeFavorite(@RequestBody Map<String, Object> body) {
        service.removeFavorite(
                Long.valueOf(String.valueOf(body.get("userId"))),
                Integer.valueOf(String.valueOf(body.getOrDefault("bizType", 1))),
                body.get("bizId") == null ? null : Long.valueOf(String.valueOf(body.get("bizId"))),
                body.get("bizNo") == null ? null : String.valueOf(body.get("bizNo")));
        return Result.ok("已取消收藏", null);
    }
}
