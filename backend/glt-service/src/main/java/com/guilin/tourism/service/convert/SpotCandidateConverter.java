package com.guilin.tourism.service.convert;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.guilin.tourism.algorithm.model.SpotCandidate;
import com.guilin.tourism.domain.row.AttractionCandidateRow;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 数据行 → 算法候选景点 的转换。
 *
 * <p>这里把「数据库里的静态属性」与「实时客流密度」拼装成算法输入：
 * 拥挤度取自该景点所属分区的最新热力统计，取不到时给默认值 0.5。</p>
 */
public final class SpotCandidateConverter {

    private SpotCandidateConverter() {
    }

    /**
     * @param crowdByZone 分区 -> 拥挤度(0-1)，可为空
     */
    public static SpotCandidate convert(AttractionCandidateRow row,
                                        Map<Long, Double> crowdByZone,
                                        ObjectMapper objectMapper) {
        SpotCandidate candidate = new SpotCandidate();
        candidate.setId(row.getId());
        candidate.setName(row.getAttrName());
        candidate.setType(row.getAttrType());
        candidate.setRegion(row.getRegionName());
        candidate.setLongitude(row.getLongitude() == null ? null : row.getLongitude().doubleValue());
        candidate.setLatitude(row.getLatitude() == null ? null : row.getLatitude().doubleValue());
        candidate.setTicketPrice(row.getTicketPrice() == null ? 0 : row.getTicketPrice().intValue());
        candidate.setSuggestMinutes(row.getSuggestMinutes() == null ? 60 : row.getSuggestMinutes());
        candidate.setClimbHeight(row.getClimbHeight() == null ? 0 : row.getClimbHeight());
        candidate.setWalkKm(row.getWalkDistance() == null ? 0.0 : row.getWalkDistance().doubleValue());
        candidate.setDifficulty(row.getDifficulty() == null ? 1 : row.getDifficulty());
        candidate.setHasRamp(row.getHasRamp() != null && row.getHasRamp() == 1);
        candidate.setElderFriendly(row.getElderFriendly() == null || row.getElderFriendly() == 1);
        candidate.setChildFriendly(row.getChildFriendly() == null || row.getChildFriendly() == 1);
        candidate.setSignalLevel(row.getSignalLevel() == null ? 2 : row.getSignalLevel());
        candidate.setCrowdLevel(resolveCrowd(row, crowdByZone));
        candidate.setRating(4.5);
        candidate.setTags(parseTags(row.getTags(), objectMapper));
        candidate.setMustVisit(false);
        return candidate;
    }

    private static Double resolveCrowd(AttractionCandidateRow row, Map<Long, Double> crowdByZone) {
        if (crowdByZone == null || row.getZoneId() == null) {
            return 0.5;
        }
        Double crowd = crowdByZone.get(row.getZoneId());
        return crowd == null ? 0.5 : crowd;
    }

    /** tags 在库中是 JSON 字符串，解析失败时降级为空列表，不影响主流程 */
    private static List<String> parseTags(String tags, ObjectMapper objectMapper) {
        if (tags == null || tags.isBlank()) {
            return Collections.emptyList();
        }
        try {
            return objectMapper.readValue(tags, new TypeReference<List<String>>() {
            });
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }
}
