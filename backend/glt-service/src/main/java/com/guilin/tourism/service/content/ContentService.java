package com.guilin.tourism.service.content;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.guilin.tourism.common.api.PageResult;
import com.guilin.tourism.common.api.ResultCode;
import com.guilin.tourism.common.exception.BizException;
import com.guilin.tourism.common.util.BizNoGenerator;
import com.guilin.tourism.domain.entity.content.ContentArticle;
import com.guilin.tourism.domain.entity.content.RuralResource;
import com.guilin.tourism.domain.mapper.content.ContentArticleMapper;
import com.guilin.tourism.domain.mapper.content.RuralResourceMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 内容资源服务（景区与内容域）：旅游资讯与乡村旅游资源。
 *
 * <p>管理端在这里维护内容，小程序端只读已发布的数据，两边共用同一套 MySQL 表。</p>
 */
@Service
public class ContentService {

    private final ContentArticleMapper articleMapper;
    private final RuralResourceMapper ruralResourceMapper;

    public ContentService(ContentArticleMapper articleMapper, RuralResourceMapper ruralResourceMapper) {
        this.articleMapper = articleMapper;
        this.ruralResourceMapper = ruralResourceMapper;
    }

    /** 资讯列表；publishStatus 为空时返回全部（后台用），小程序只查已发布 */
    public PageResult<ContentArticle> pageArticles(Integer category, Integer publishStatus,
                                                   long current, long size) {
        Page<ContentArticle> page = articleMapper.selectPage(new Page<>(current, size),
                Wrappers.<ContentArticle>lambdaQuery()
                        .eq(category != null, ContentArticle::getCategory, category)
                        .eq(publishStatus != null, ContentArticle::getPublishStatus, publishStatus)
                        .orderByDesc(ContentArticle::getIsTop)
                        .orderByDesc(ContentArticle::getId));
        return PageResult.of(page.getTotal(), page.getCurrent(), page.getSize(), page.getRecords());
    }

    public ContentArticle getArticle(Long articleId) {
        ContentArticle article = articleMapper.selectById(articleId);
        if (article == null) {
            throw new BizException(ResultCode.NOT_FOUND, "资讯不存在");
        }
        return article;
    }

    /**
     * 新增 / 编辑资讯。管理端发布后小程序首页、景区公告弹窗即可读到。
     */
    @Transactional(rollbackFor = Exception.class)
    public ContentArticle saveArticle(ContentArticle article) {
        if (article.getTitle() == null || article.getTitle().isBlank()) {
            throw new BizException(ResultCode.PARAM_ERROR, "标题不能为空");
        }
        if (article.getId() == null) {
            article.setCategory(article.getCategory() == null ? 4 : article.getCategory());
            article.setPublishStatus(article.getPublishStatus() == null ? 1 : article.getPublishStatus());
            article.setIsTop(article.getIsTop() == null ? 0 : article.getIsTop());
            article.setViewCount(0);
            article.setPublishedAt(article.getPublishStatus() == 1 ? LocalDateTime.now() : null);
            article.setCreatedAt(LocalDateTime.now());
            article.setUpdatedAt(LocalDateTime.now());
            articleMapper.insert(article);
        } else {
            getArticle(article.getId());
            if (article.getPublishStatus() != null && article.getPublishStatus() == 1
                    && article.getPublishedAt() == null) {
                article.setPublishedAt(LocalDateTime.now());
            }
            article.setUpdatedAt(LocalDateTime.now());
            articleMapper.updateById(article);
        }
        return articleMapper.selectById(article.getId());
    }

    /** 发布 / 下架资讯 */
    @Transactional(rollbackFor = Exception.class)
    public ContentArticle updatePublishStatus(Long articleId, int publishStatus) {
        getArticle(articleId);
        ContentArticle update = new ContentArticle();
        update.setId(articleId);
        update.setPublishStatus(publishStatus);
        update.setPublishedAt(publishStatus == 1 ? LocalDateTime.now() : null);
        update.setUpdatedAt(LocalDateTime.now());
        articleMapper.updateById(update);
        return articleMapper.selectById(articleId);
    }

    /** 置顶 / 取消置顶：置顶的景区公告会作为小程序首页弹窗 */
    @Transactional(rollbackFor = Exception.class)
    public ContentArticle markTop(Long articleId, boolean top) {
        getArticle(articleId);
        ContentArticle update = new ContentArticle();
        update.setId(articleId);
        update.setIsTop(top ? 1 : 0);
        update.setUpdatedAt(LocalDateTime.now());
        articleMapper.updateById(update);
        return articleMapper.selectById(articleId);
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteArticle(Long articleId) {
        getArticle(articleId);
        articleMapper.deleteById(articleId);
    }

    /** 乡村旅游资源点位列表 */
    public List<RuralResource> listRuralResources(Integer resourceType) {
        return ruralResourceMapper.selectList(Wrappers.<RuralResource>lambdaQuery()
                .eq(resourceType != null, RuralResource::getResourceType, resourceType)
                .orderByAsc(RuralResource::getId));
    }

    /** 新增 / 编辑乡村旅游资源点位（管理端维护，小程序乡村助农板块读取） */
    @Transactional(rollbackFor = Exception.class)
    public RuralResource saveRuralResource(RuralResource resource) {
        if (resource.getResourceName() == null || resource.getResourceName().isBlank()) {
            throw new BizException(ResultCode.PARAM_ERROR, "乡村点位名称不能为空");
        }
        if (resource.getId() == null) {
            resource.setResourceCode(resource.getResourceCode() == null
                    ? BizNoGenerator.next("RR") : resource.getResourceCode());
            resource.setResourceType(resource.getResourceType() == null ? 1 : resource.getResourceType());
            resource.setStatus(resource.getStatus() == null ? 1 : resource.getStatus());
            resource.setFarmerCount(resource.getFarmerCount() == null ? 0 : resource.getFarmerCount());
            resource.setCreatedAt(LocalDateTime.now());
            ruralResourceMapper.insert(resource);
        } else {
            if (ruralResourceMapper.selectById(resource.getId()) == null) {
                throw new BizException(ResultCode.NOT_FOUND, "乡村点位不存在");
            }
            ruralResourceMapper.updateById(resource);
        }
        return ruralResourceMapper.selectById(resource.getId());
    }
}