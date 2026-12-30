package com.guilin.tourism.service.profile;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.guilin.tourism.domain.entity.profile.VisitorTag;
import com.guilin.tourism.domain.mapper.profile.VisitorPortraitMapper;
import com.guilin.tourism.domain.mapper.profile.VisitorTagMapper;
import com.guilin.tourism.domain.row.DistributionRow;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * 游客画像服务（游客与画像域）。
 *
 * <p>只输出聚合结果，不下发个人身份信息；数据来源是 visitor_portrait 与订单表。</p>
 */
@Service
public class VisitorProfileService {

    private final VisitorPortraitMapper portraitMapper;
    private final VisitorTagMapper tagMapper;

    public VisitorProfileService(VisitorPortraitMapper portraitMapper, VisitorTagMapper tagMapper) {
        this.portraitMapper = portraitMapper;
        this.tagMapper = tagMapper;
    }

    /** 分布项：标签 + 占比 % */
    public record Distribution(String label, int count, double percent) {
    }

    /**
     * 单个游客的画像摘要：供「个性化推荐」直接使用。
     * 只暴露用于推荐的偏好信息，不含手机号等身份字段。
     */
    public record PortraitBrief(Long userId, int personaType, String ageRange, String sourceProvince,
                                int visitCount, double avgAmount, double ruralAmount,
                                double crowdSensitive, java.util.List<String> tags) {
    }

    /** 取某个游客的画像摘要；没有画像记录时返回 null，由调用方退化为默认人群 */
    public PortraitBrief portraitBrief(Long userId) {
        if (userId == null) {
            return null;
        }
        com.guilin.tourism.domain.entity.profile.VisitorPortrait p = portraitMapper.selectOne(
                Wrappers.<com.guilin.tourism.domain.entity.profile.VisitorPortrait>lambdaQuery()
                        .eq(com.guilin.tourism.domain.entity.profile.VisitorPortrait::getUserId, userId)
                        .orderByDesc(com.guilin.tourism.domain.entity.profile.VisitorPortrait::getId)
                        .last("LIMIT 1"));
        if (p == null) {
            return null;
        }
        java.util.List<String> tags = new java.util.ArrayList<>();
        String raw = p.getTagCodes();
        if (raw != null && !raw.isBlank()) {
            for (String piece : raw.replace("[", "").replace("]", "").replace("\"", "").split(",")) {
                String t = piece.trim();
                if (!t.isEmpty()) {
                    tags.add(t);
                }
            }
        }
        return new PortraitBrief(userId,
                p.getPersonaType() == null ? 1 : p.getPersonaType(),
                p.getAgeRange() == null ? "未知" : p.getAgeRange(),
                p.getSourceProvince() == null ? "未知" : p.getSourceProvince(),
                p.getVisitCount() == null ? 0 : p.getVisitCount(),
                p.getAvgAmount() == null ? 0 : p.getAvgAmount().doubleValue(),
                p.getRuralAmount() == null ? 0 : p.getRuralAmount().doubleValue(),
                p.getCrowdSensitive() == null ? 0 : p.getCrowdSensitive().doubleValue(),
                tags);
    }

    public record ProfileOverview(int visitorCount, double avgStayDays, double avgAmount,
                                  double ruralAmount, List<Distribution> sources,
                                  List<Distribution> ages, List<Distribution> personas,
                                  List<String> tags) {
    }

    public ProfileOverview overview() {
        Long total = portraitMapper.countVisitors();
        int visitorCount = total == null ? 0 : total.intValue();
        return new ProfileOverview(
                visitorCount,
                round(portraitMapper.avgStayDays()),
                round(portraitMapper.avgAmount()),
                round(portraitMapper.sumRuralAmount()),
                toDistribution(portraitMapper.selectSourceDistribution(), visitorCount),
                toDistribution(portraitMapper.selectAgeDistribution(), visitorCount),
                toDistribution(portraitMapper.selectPersonaDistribution(), visitorCount),
                tagNames());
    }

    private List<String> tagNames() {
        return tagMapper.selectList(Wrappers.<VisitorTag>lambdaQuery()
                        .eq(VisitorTag::getStatus, 1)
                        .orderByDesc(VisitorTag::getTagWeight))
                .stream().map(VisitorTag::getTagName).toList();
    }

    private List<Distribution> toDistribution(List<DistributionRow> rows, int total) {
        return rows.stream().map(row -> {
            int count = row.getValue() == null ? 0 : row.getValue();
            double percent = total == 0 ? 0 : Math.round(count * 1000.0 / total) / 10.0;
            return new Distribution(personaLabel(row.getLabel()), count, percent);
        }).toList();
    }

    /** persona_type 是数字编码，转成前端可读文案 */
    private String personaLabel(String raw) {
        if (raw == null) {
            return "未知";
        }
        return switch (raw) {
            case "1" -> "普通游客";
            case "2" -> "摄影爱好者";
            case "3" -> "亲子家庭";
            case "4" -> "老年游客";
            case "5" -> "徒步爱好者";
            default -> raw;
        };
    }

    private double round(BigDecimal value) {
        if (value == null) {
            return 0;
        }
        return value.setScale(1, RoundingMode.HALF_UP).doubleValue();
    }
}
