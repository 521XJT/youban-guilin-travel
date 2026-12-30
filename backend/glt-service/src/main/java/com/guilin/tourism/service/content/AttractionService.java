package com.guilin.tourism.service.content;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.guilin.tourism.domain.entity.content.Attraction;
import com.guilin.tourism.domain.mapper.content.AttractionMapper;
import com.guilin.tourism.domain.row.AttractionCandidateRow;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 景点服务（景区与内容域）。
 */
@Service
public class AttractionService {

    private final AttractionMapper attractionMapper;

    public AttractionService(AttractionMapper attractionMapper) {
        this.attractionMapper = attractionMapper;
    }

    /** 景点列表，可按景区过滤 */
    public List<Attraction> listBySpot(Long spotId) {
        return attractionMapper.selectList(Wrappers.<Attraction>lambdaQuery()
                .eq(spotId != null, Attraction::getSpotId, spotId)
                .eq(Attraction::getStatus, 1)
                .orderByAsc(Attraction::getId));
    }

    /**
     * 路线规划候选景点：景点基础信息 + 地形属性。
     * spotId 为空表示在全域范围内规划。
     */
    public List<AttractionCandidateRow> candidates(Long spotId) {
        return spotId == null
                ? attractionMapper.selectAllCandidates()
                : attractionMapper.selectCandidatesBySpot(spotId);
    }

    /** 按 ID 集合查询景点，用于给路线节点补全名称 */
    public List<Attraction> listByIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return attractionMapper.selectBatchIds(ids);
    }
}
