package com.guilin.tourism.api.controller;

import com.guilin.tourism.common.api.PageResult;
import com.guilin.tourism.common.api.Result;
import com.guilin.tourism.domain.entity.content.ContentArticle;
import com.guilin.tourism.domain.entity.content.RuralResource;
import com.guilin.tourism.service.content.ContentService;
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
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * 内容资源接口：旅游资讯与乡村旅游资源。
 *
 * <p>列表类接口同时对小程序开放（只读），写操作需要 content:edit 权限。</p>
 *
 * <pre>
 * GET    /api/v1/content/articles                  资讯列表（小程序传 publishStatus=1）
 * POST   /api/v1/content/articles                  新增资讯
 * PUT    /api/v1/content/articles                  编辑资讯
 * POST   /api/v1/content/articles/{id}/publish     发布 / 下架
 * POST   /api/v1/content/articles/{id}/top         置顶（小程序首页弹窗）
 * DELETE /api/v1/content/articles/{id}             删除资讯
 * GET    /api/v1/content/rural-resources           乡村旅游资源点位
 * POST   /api/v1/content/rural-resources           新增 / 编辑乡村点位
 * </pre>
 */
@RestController
@RequestMapping("/api/v1/content")
public class ContentController {

    private final ContentService contentService;

    public ContentController(ContentService contentService) {
        this.contentService = contentService;
    }

    @GetMapping("/articles")
    public Result<PageResult<ContentArticle>> articles(@RequestParam(required = false) Integer category,
                                                       @RequestParam(required = false) Integer publishStatus,
                                                       @RequestParam(defaultValue = "1") long page,
                                                       @RequestParam(defaultValue = "10") long size) {
        return Result.ok(contentService.pageArticles(category, publishStatus, page, size));
    }

    @GetMapping("/articles/{articleId}")
    public Result<ContentArticle> article(@PathVariable Long articleId) {
        return Result.ok(contentService.getArticle(articleId));
    }

    @PostMapping("/articles")
    @PreAuthorize("hasAuthority('content:edit')")
    public Result<ContentArticle> createArticle(@RequestBody ContentArticle article) {
        article.setId(null);
        return Result.ok("资讯已新增", contentService.saveArticle(article));
    }

    @PutMapping("/articles")
    @PreAuthorize("hasAuthority('content:edit')")
    public Result<ContentArticle> updateArticle(@RequestBody ContentArticle article) {
        return Result.ok("资讯已更新", contentService.saveArticle(article));
    }

    @PostMapping("/articles/{articleId}/publish")
    @PreAuthorize("hasAuthority('content:edit')")
    public Result<ContentArticle> publish(@PathVariable Long articleId,
                                          @RequestParam(defaultValue = "1") int publishStatus) {
        return Result.ok(publishStatus == 1 ? "资讯已发布" : "资讯已下架",
                contentService.updatePublishStatus(articleId, publishStatus));
    }

    @PostMapping("/articles/{articleId}/top")
    @PreAuthorize("hasAuthority('content:edit')")
    public Result<ContentArticle> top(@PathVariable Long articleId,
                                      @RequestParam(defaultValue = "true") boolean top) {
        return Result.ok(top ? "已置顶，将作为小程序首页弹窗" : "已取消置顶",
                contentService.markTop(articleId, top));
    }

    @DeleteMapping("/articles/{articleId}")
    @PreAuthorize("hasAuthority('content:edit')")
    public Result<Void> deleteArticle(@PathVariable Long articleId) {
        contentService.deleteArticle(articleId);
        return Result.ok("资讯已删除", null);
    }

    @GetMapping("/rural-resources")
    public Result<List<RuralResource>> ruralResources(@RequestParam(required = false) Integer resourceType) {
        return Result.ok(contentService.listRuralResources(resourceType));
    }

    @PostMapping("/rural-resources")
    @PreAuthorize("hasAuthority('content:edit')")
    public Result<RuralResource> saveRural(@RequestBody RuralResource resource) {
        return Result.ok("乡村点位已保存", contentService.saveRuralResource(resource));
    }
}