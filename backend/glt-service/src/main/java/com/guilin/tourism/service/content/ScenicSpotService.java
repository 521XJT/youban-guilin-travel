package com.guilin.tourism.service.content;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.guilin.tourism.common.api.ResultCode;
import com.guilin.tourism.common.exception.BizException;
import com.guilin.tourism.domain.entity.content.ScenicSpot;
import com.guilin.tourism.domain.mapper.content.ScenicSpotMapper;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 景区基础信息服务（景区与内容域）。
 */
@Service
public class ScenicSpotService {

    private final ScenicSpotMapper scenicSpotMapper;

    public ScenicSpotService(ScenicSpotMapper scenicSpotMapper) {
        this.scenicSpotMapper = scenicSpotMapper;
    }

    /** 查询运营中的景区列表，试点景区排前面 */
    public List<ScenicSpot> listActive() {
        return scenicSpotMapper.selectList(Wrappers.<ScenicSpot>lambdaQuery()
                .eq(ScenicSpot::getStatus, 1)
                .orderByDesc(ScenicSpot::getIsPilot)
                .orderByAsc(ScenicSpot::getId));
    }

    /** 按主键查询景区，不存在或已停用时抛出业务异常 */
    public ScenicSpot getRequired(Long spotId) {
        ScenicSpot spot = spotId == null ? null : scenicSpotMapper.selectById(spotId);
        if (spot == null || (spot.getStatus() != null && spot.getStatus() == 0)) {
            throw new BizException(ResultCode.SPOT_NOT_FOUND);
        }
        return spot;
    }
}
