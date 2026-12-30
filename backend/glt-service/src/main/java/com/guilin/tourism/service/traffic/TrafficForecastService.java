package com.guilin.tourism.service.traffic;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.guilin.tourism.domain.entity.content.ScenicSpot;
import com.guilin.tourism.domain.entity.content.SpotZone;
import com.guilin.tourism.domain.entity.traffic.TrafficFlowStat;
import com.guilin.tourism.domain.mapper.content.ScenicSpotMapper;
import com.guilin.tourism.domain.mapper.content.SpotZoneMapper;
import com.guilin.tourism.domain.mapper.traffic.TrafficFlowStatMapper;
import org.springframework.stereotype.Service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 客流预测服务（可解释的周内模式法）。
 *
 * <p>预测思路刻意保持「白盒」，因为答辩时必须能解释每一个数字是怎么来的：</p>
 * <ol>
 *   <li><b>同星期几优先</b>：取目标日期前 1～4 周的同一星期几作为样本（最多 3 个），
 *       逐小时求均值，得到小时客流曲线；</li>
 *   <li><b>样本不足时退化</b>：没有同星期几数据，就用最近 7 天的小时均值；</li>
 *   <li><b>明确边界</b>：不使用天气与节假日修正（数据未接入），这一点会写进预测结果里，
 *       避免把估算说成精确值。</li>
 * </ol>
 *
 * <p>最关键的用途是<b>反哺路线算法</b>：游客规划明天的行程时，寻优用的是明天的预测人流，
 * 而不是「此刻」的实时人流——这才是预测真正产生价值的地方。</p>
 */
@Service
public class TrafficForecastService {

    /** 小时预测点 */
    public record HourPoint(int hour, int predictedCount, double capacityRate) {
    }

    /** 预测结果：曲线 + 峰值 + 错峰建议 + 完整依据说明 */
    public record Forecast(Long spotId, String spotName, LocalDate date, String basisText,
                           String algorithm, boolean sameWeekday, int predictedPeak, int peakHour,
                           double peakCapacityRate, List<HourPoint> hours, List<Integer> offPeakHours,
                           String advice, List<String> caveats) {
    }

    /** 用于路线算法：把预测水平折算成 0~1 的拥挤度 */
    private static final double MIN_LEVEL = 0.05;
    private static final double MAX_LEVEL = 1.0;
    /** 低于峰值 60% 的时段视为错峰时段 */
    private static final double OFF_PEAK_RATIO = 0.6;
    /** 同星期几样本的回溯周数上限（历史样本 120 天时可用 17 周，这里取 8 周避免过旧数据干扰） */
    private static final int MAX_SAMPLE_WEEKS = 8;
    /** 同星期几最多取几个样本 */
    private static final int MAX_SAME_WEEKDAY_SAMPLES = 8;

    /**
     * 景区典型日间客流分布（相对峰值）。历史小时数据不足时，用它把「日峰值」展开成小时曲线，
     * 这是行业通用的做法，且在答辩时可以明确说明：峰值来自历史数据，形态来自典型分布。
     */
    private static final Map<Integer, Double> DIURNAL_PROFILE = new java.util.LinkedHashMap<>() {{
        put(8, 0.18);
        put(9, 0.35);
        put(10, 0.62);
        put(11, 0.85);
        put(12, 0.72);
        put(13, 0.78);
        put(14, 0.93);
        put(15, 1.00);
        put(16, 0.88);
        put(17, 0.58);
        put(18, 0.28);
    }};

    private final TrafficFlowStatMapper flowStatMapper;
    private final ScenicSpotMapper spotMapper;
    private final SpotZoneMapper zoneMapper;
    private final TrafficStatService trafficStatService;

    public TrafficForecastService(TrafficFlowStatMapper flowStatMapper, ScenicSpotMapper spotMapper,
                                  SpotZoneMapper zoneMapper, TrafficStatService trafficStatService) {
        this.flowStatMapper = flowStatMapper;
        this.spotMapper = spotMapper;
        this.zoneMapper = zoneMapper;
        this.trafficStatService = trafficStatService;
    }

    /* ================== 对外：预测 ================== */

    public Forecast forecast(Long spotId, LocalDate date) {
        ScenicSpot spot = spotMapper.selectById(spotId);
        if (spot == null) {
            throw new IllegalArgumentException("景区不存在：" + spotId);
        }
        LocalDate target = date == null ? LocalDate.now().plusDays(1) : date;

        // 1) 同星期几样本：演示数据已有 120 天历史，取近 8 周的同一星期几（最多 8 个样本），
        //    样本越多，周内模式法的均值越稳，也便于在答辩时说明样本量。
        List<LocalDate> sameWeekday = new ArrayList<>();
        for (int i = 1; i <= MAX_SAMPLE_WEEKS && sameWeekday.size() < MAX_SAME_WEEKDAY_SAMPLES; i++) {
            LocalDate candidate = target.minusWeeks(i);
            if (hasHourlyData(spotId, candidate)) {
                sameWeekday.add(candidate);
            }
        }

        // 2) 远期日期（>7 天）用目标日期回溯会取不到样本，改为以「今天」为锚点找同星期几
        if (sameWeekday.isEmpty() && target.isAfter(LocalDate.now().plusDays(7))) {
            for (int i = 1; i <= MAX_SAMPLE_WEEKS && sameWeekday.size() < MAX_SAME_WEEKDAY_SAMPLES; i++) {
                LocalDate candidate = LocalDate.now().minusWeeks(i);
                if (hasHourlyData(spotId, candidate)) {
                    sameWeekday.add(candidate);
                }
            }
        }

        // 3) 再退化：以今天为锚点的最近 7 天
        List<LocalDate> fallback = new ArrayList<>();
        if (sameWeekday.isEmpty()) {
            for (int i = 1; i <= 7; i++) {
                LocalDate candidate = LocalDate.now().minusDays(i);
                if (hasHourlyData(spotId, candidate)) {
                    fallback.add(candidate);
                }
            }
        }

        List<LocalDate> samples = sameWeekday.isEmpty() ? fallback : sameWeekday;
        String basisText;
        boolean sameWeekdayBased = !sameWeekday.isEmpty();
        if (samples.isEmpty()) {
            basisText = "暂无历史样本";
        } else if (sameWeekdayBased) {
            basisText = "同星期几样本 " + samples.size() + " 个（覆盖近 " + samples.size()
                    + " 周，日期：" + joinDates(samples) + "）";
        } else {
            basisText = "近 7 天样本 " + samples.size() + " 个（" + joinDates(samples) + "）";
        }

        Map<Integer, List<Integer>> byHour = collectHourly(spotId, samples);
        List<HourPoint> hours = new ArrayList<>();
        int maxCapacity = spot.getMaxCapacity() == null ? 0 : spot.getMaxCapacity();
        boolean expanded = false;

        if (byHour.size() >= 3) {
            // 历史里有多小时数据：直接按小时求均值
            for (Map.Entry<Integer, List<Integer>> e : byHour.entrySet()) {
                int avg = (int) Math.round(e.getValue().stream().mapToInt(Integer::intValue).average().orElse(0));
                double rate = maxCapacity > 0 ? avg * 100.0 / maxCapacity : 0;
                hours.add(new HourPoint(e.getKey(), avg, round1(rate)));
            }
        } else {
            // 小时数据稀疏：用历史日峰值 × 景区典型日间曲线展开
            int dayPeak = averagePeak(spotId, samples);
            if (dayPeak > 0) {
                expanded = true;
                for (Map.Entry<Integer, Double> e : DIURNAL_PROFILE.entrySet()) {
                    int predicted = (int) Math.round(dayPeak * e.getValue());
                    double rate = maxCapacity > 0 ? predicted * 100.0 / maxCapacity : 0;
                    hours.add(new HourPoint(e.getKey(), predicted, round1(rate)));
                }
                basisText = basisText + "；小时曲线按景区典型日间分布展开";
            }
        }
        hours.sort((a, b) -> Integer.compare(a.hour(), b.hour()));
        final boolean curveExpanded = expanded;

        int peak = 0;
        int peakHour = 0;
        for (HourPoint p : hours) {
            if (p.predictedCount() > peak) {
                peak = p.predictedCount();
                peakHour = p.hour();
            }
        }
        double peakRate = maxCapacity > 0 ? round1(peak * 100.0 / maxCapacity) : 0;

        List<Integer> offPeak = new ArrayList<>();
        for (HourPoint p : hours) {
            if (peak > 0 && p.predictedCount() <= peak * OFF_PEAK_RATIO) {
                offPeak.add(p.hour());
            }
        }

        List<String> caveats = new ArrayList<>();
        if (!sameWeekdayBased && !samples.isEmpty()) {
            caveats.add("样本中缺少同星期几数据，已退化为近 7 天均值，可信度略低");
        }
        caveats.add("未接入天气与节假日因子，极端天气或法定假日会有偏差");

        return new Forecast(spotId, spot.getSpotName(), target, basisText,
                sameWeekdayBased ? "周内模式法（同星期几均值）" : "周内模式法（近 7 天均值）",
                sameWeekdayBased, peak, peakHour, peakRate, hours, offPeak,
                advice(peakRate, offPeak, peakHour), caveats);
    }

    private String advice(double peakRate, List<Integer> offPeak, int peakHour) {
        StringBuilder sb = new StringBuilder();
        if (peakRate >= 85) {
            sb.append("预计承载率将达到 ").append(peakRate).append("%，接近上限，建议提前发布限流公告并把团队行程改到错峰时段。");
        } else if (peakRate >= 60) {
            sb.append("预计承载率 ").append(peakRate).append("%（峰值约 ").append(peakHour).append(" 时），建议错峰出行。");
        } else {
            sb.append("预计承载率 ").append(peakRate).append("%（峰值约 ").append(peakHour).append(" 时），全天较为宽松。");
        }
        if (!offPeak.isEmpty()) {
            sb.append("推荐时段：").append(formatHours(offPeak)).append("。");
        }
        return sb.toString();
    }

    /* ================== 对外：给路线算法用 ================== */

    /**
     * 预测拥挤度（分区）。整体水平用预测值，分区之间的相对差异沿用当前实时分布，
     * 这样既反映了「明天会更挤」的趋势，又保留了「哪个分区更挤」的空间信息。
     */
    public Map<Long, Double> forecastCrowdByZone(Long spotId, LocalDate date) {
        List<ScenicSpot> spots = new ArrayList<>();
        if (spotId != null) {
            ScenicSpot spot = spotMapper.selectById(spotId);
            if (spot != null) {
                spots.add(spot);
            }
        } else {
            spots.addAll(spotMapper.selectList(Wrappers.<ScenicSpot>lambdaQuery()
                    .eq(ScenicSpot::getStatus, 1)));
        }

        Map<Long, Double> result = new HashMap<>();
        for (ScenicSpot spot : spots) {
            List<SpotZone> zones = zoneMapper.selectList(Wrappers.<SpotZone>lambdaQuery()
                    .eq(SpotZone::getSpotId, spot.getId()));
            if (zones.isEmpty()) {
                continue;
            }
            double level = forecastCrowdLevel(spot.getId(), date);
            // 用独立的取数方法拿到最终变量，便于在 lambda 中引用
            final Map<Long, Double> realtime = loadRealtime(spot.getId());
            double avg = zones.stream()
                    .map(z -> realtime.getOrDefault(z.getId(), 0.5))
                    .mapToDouble(Double::doubleValue).average().orElse(0.5);
            for (SpotZone zone : zones) {
                double rt = realtime.getOrDefault(zone.getId(), avg);
                double relative = avg > 0.01 ? rt / avg : 1.0;
                result.put(zone.getId(), clamp(level * relative, MIN_LEVEL, MAX_LEVEL));
            }
        }
        return result;
    }

    /** 找出第一个有客流数据的景区，用于用户没说景区名时的兜底 */
    public Long firstSpotWithData(LocalDate date) {
        for (ScenicSpot spot : spotMapper.selectList(Wrappers.<ScenicSpot>lambdaQuery()
                .eq(ScenicSpot::getStatus, 1).orderByAsc(ScenicSpot::getId))) {
            try {
                if (!forecast(spot.getId(), date).hours().isEmpty()) {
                    return spot.getId();
                }
            } catch (Exception ignored) {
                // 跳过无数据景区
            }
        }
        return null;
    }

    /** 预测拥挤度（景区级，0~1）：取预测峰值承载率 */
    public double forecastCrowdLevel(Long spotId, LocalDate date) {
        Forecast forecast = forecast(spotId, date);
        return clamp(forecast.peakCapacityRate() / 100.0, MIN_LEVEL, MAX_LEVEL);
    }

    /** 一句话说明，用于写进路线算法的 explain（支持全域规划） */
    public String explainText(Long spotId, LocalDate date) {
        LocalDate target = date == null ? LocalDate.now().plusDays(1) : date;
        try {
            if (spotId != null) {
                Forecast f = forecast(spotId, target);
                return "路线按 " + f.date() + " 的预测人流寻优（预计峰值 " + f.predictedPeak()
                        + " 人，承载率 " + f.peakCapacityRate() + "%，峰值时段 " + f.peakHour() + " 时）";
            }
            // 全域规划：取预测承载率最高的景区作为代表，避免给出一堆无意义的平均值
            Forecast best = null;
            for (ScenicSpot spot : spotMapper.selectList(Wrappers.<ScenicSpot>lambdaQuery()
                    .eq(ScenicSpot::getStatus, 1))) {
                try {
                    Forecast f = forecast(spot.getId(), target);
                    if (best == null || f.peakCapacityRate() > best.peakCapacityRate()) {
                        best = f;
                    }
                } catch (Exception ignored) {
                    // 单景区无数据跳过
                }
            }
            return best == null ? null
                    : "路线按 " + target + " 的预测人流寻优（全域规划，客流最高为 " + best.spotName()
                    + "，预计承载率 " + best.peakCapacityRate() + "%，峰值时段 " + best.peakHour() + " 时）";
        } catch (Exception e) {
            return null;
        }
    }

    /* ================== 内部 ================== */

    private Map<Long, Double> loadRealtime(Long spotId) {
        try {
            return trafficStatService.crowdByZone(spotId);
        } catch (Exception e) {
            return Map.of();
        }
    }

    /** 样本日期的平均峰值（用 peak_count，比 current_count 更能代表当日高峰） */
    private int averagePeak(Long spotId, List<LocalDate> dates) {
        List<Integer> peaks = new ArrayList<>();
        for (LocalDate date : dates) {
            List<TrafficFlowStat> rows = flowStatMapper.selectList(Wrappers.<TrafficFlowStat>lambdaQuery()
                    .eq(TrafficFlowStat::getSpotId, spotId)
                    .eq(TrafficFlowStat::getStatDate, date));
            int dayMax = 0;
            for (TrafficFlowStat row : rows) {
                int value = row.getPeakCount() != null ? row.getPeakCount()
                        : (row.getCurrentCount() == null ? 0 : row.getCurrentCount());
                dayMax = Math.max(dayMax, value);
            }
            if (dayMax > 0) {
                peaks.add(dayMax);
            }
        }
        return peaks.isEmpty() ? 0
                : (int) Math.round(peaks.stream().mapToInt(Integer::intValue).average().orElse(0));
    }

    private boolean hasHourlyData(Long spotId, LocalDate date) {
        Long count = flowStatMapper.selectCount(Wrappers.<TrafficFlowStat>lambdaQuery()
                .eq(TrafficFlowStat::getSpotId, spotId)
                .eq(TrafficFlowStat::getStatDate, date)
                .isNotNull(TrafficFlowStat::getCurrentCount));
        return count != null && count > 0;
    }

    /** 按小时汇总样本的在园人数 */
    private Map<Integer, List<Integer>> collectHourly(Long spotId, List<LocalDate> dates) {
        Map<Integer, List<Integer>> byHour = new LinkedHashMap<>();
        for (LocalDate date : dates) {
            List<TrafficFlowStat> rows = flowStatMapper.selectList(Wrappers.<TrafficFlowStat>lambdaQuery()
                    .eq(TrafficFlowStat::getSpotId, spotId)
                    .eq(TrafficFlowStat::getStatDate, date)
                    .orderByAsc(TrafficFlowStat::getStatHour));
            for (TrafficFlowStat row : rows) {
                if (row.getStatHour() == null || row.getCurrentCount() == null) {
                    continue;
                }
                byHour.computeIfAbsent(row.getStatHour(), k -> new ArrayList<>()).add(row.getCurrentCount());
            }
        }
        return byHour;
    }

    private String joinDates(List<LocalDate> dates) {
        List<String> parts = new ArrayList<>();
        for (LocalDate d : dates) {
            parts.add(d.toString().substring(5));
        }
        return String.join("、", parts);
    }

    private String formatHours(List<Integer> hours) {
        List<String> parts = new ArrayList<>();
        for (Integer h : hours) {
            parts.add(String.format("%02d:00", h));
        }
        return String.join("、", parts);
    }

    public static String weekdayName(DayOfWeek dow) {
        return switch (dow) {
            case MONDAY -> "周一";
            case TUESDAY -> "周二";
            case WEDNESDAY -> "周三";
            case THURSDAY -> "周四";
            case FRIDAY -> "周五";
            case SATURDAY -> "周六";
            case SUNDAY -> "周日";
        };
    }

    private static double clamp(double v, double min, double max) {
        return Math.min(Math.max(v, min), max);
    }

    private static double round1(double v) {
        return Math.round(v * 10.0) / 10.0;
    }
}
