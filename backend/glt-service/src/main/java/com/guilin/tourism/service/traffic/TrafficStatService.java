package com.guilin.tourism.service.traffic;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.guilin.tourism.common.api.ResultCode;
import com.guilin.tourism.common.exception.BizException;
import com.guilin.tourism.domain.entity.content.ScenicSpot;
import com.guilin.tourism.domain.entity.content.SpotZone;
import com.guilin.tourism.domain.entity.traffic.Device;
import com.guilin.tourism.domain.entity.traffic.TrafficAlert;
import com.guilin.tourism.domain.entity.traffic.TrafficFlowStat;
import com.guilin.tourism.domain.entity.traffic.TrafficHeatStat;
import com.guilin.tourism.domain.mapper.content.SpotZoneMapper;
import com.guilin.tourism.domain.mapper.traffic.DeviceMapper;
import com.guilin.tourism.domain.mapper.traffic.TrafficAlertMapper;
import com.guilin.tourism.domain.mapper.traffic.TrafficFlowStatMapper;
import com.guilin.tourism.domain.mapper.traffic.TrafficHeatStatMapper;
import com.guilin.tourism.domain.mapper.traffic.TrafficRawRecordMapper;
import com.guilin.tourism.domain.row.HeatCellRow;
import com.guilin.tourism.domain.row.HourAggRow;
import com.guilin.tourism.domain.row.ZoneAggRow;
import com.guilin.tourism.service.content.ScenicSpotService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.TreeMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 客流统计服务（硬件感知与客流域）—— 核心链路之二。
 *
 * <p>职责：把原始采集数据聚合成管理端直接可用的三张结果表，
 * 并在承载率超阈值时生成预警，供景区管理员决策。</p>
 *
 * <ul>
 *   <li>traffic_raw_record → traffic_flow_stat（小时客流曲线）</li>
 *   <li>traffic_raw_record → traffic_heat_stat（分区热力分布）</li>
 *   <li>承载率超阈值 → traffic_alert（预警与分流建议）</li>
 * </ul>
 */
@Service
public class TrafficStatService {

    /** 承载率预警阈值（%），与景区配置的 warn_capacity 取较小值 */
    private static final double DEFAULT_WARN_RATE = 85.0;

    private final TrafficRawRecordMapper rawRecordMapper;
    private final TrafficFlowStatMapper flowStatMapper;
    private final TrafficHeatStatMapper heatStatMapper;
    private final TrafficAlertMapper alertMapper;
    private final SpotZoneMapper spotZoneMapper;
    private final DeviceMapper deviceMapper;
    private final ScenicSpotService scenicSpotService;

    public TrafficStatService(TrafficRawRecordMapper rawRecordMapper,
                              TrafficFlowStatMapper flowStatMapper,
                              TrafficHeatStatMapper heatStatMapper,
                              TrafficAlertMapper alertMapper,
                              SpotZoneMapper spotZoneMapper,
                              DeviceMapper deviceMapper,
                              ScenicSpotService scenicSpotService) {
        this.rawRecordMapper = rawRecordMapper;
        this.flowStatMapper = flowStatMapper;
        this.heatStatMapper = heatStatMapper;
        this.alertMapper = alertMapper;
        this.spotZoneMapper = spotZoneMapper;
        this.deviceMapper = deviceMapper;
        this.scenicSpotService = scenicSpotService;
    }

    public record RebuildResult(Long spotId, LocalDate statDate, int hourRows, int zoneRows,
                                double peakCapacityRate, boolean alertRaised) {
    }

    public record Realtime(Long spotId, String spotName, int currentCount, int todayTotal,
                           double capacityRate, String warnLevel, int maxCapacity,
                           int deviceTotal, int deviceOnline, int pendingSync,
                           LocalDateTime updateTime) {
    }

    public record Trend(LocalDate statDate, List<TrafficFlowStat> today,
                        LocalDate compareDate, List<TrafficFlowStat> compare) {
    }

    /**
     * 重算某景区某天的统计结果：小时客流 + 分区热力 + 承载率预警。
     * 定时任务与「立即刷新」按钮都调用该方法。
     */
    @Transactional(rollbackFor = Exception.class)
    public RebuildResult rebuild(Long spotId, LocalDate statDate) {
        ScenicSpot spot = scenicSpotService.getRequired(spotId);
        LocalDate date = statDate == null ? LocalDate.now() : statDate;
        LocalDateTime start = date.atStartOfDay();
        LocalDateTime end = date.plusDays(1).atStartOfDay();

        // 重算前先清理当天的历史统计，保证幂等
        flowStatMapper.delete(Wrappers.<TrafficFlowStat>lambdaQuery()
                .eq(TrafficFlowStat::getSpotId, spotId)
                .eq(TrafficFlowStat::getStatDate, date)
                .isNull(TrafficFlowStat::getZoneId));
        heatStatMapper.delete(Wrappers.<TrafficHeatStat>lambdaQuery()
                .eq(TrafficHeatStat::getSpotId, spotId)
                .eq(TrafficHeatStat::getStatDate, date));

        int maxCapacity = spot.getMaxCapacity() == null ? 0 : spot.getMaxCapacity();
        List<HourAggRow> hours = rawRecordMapper.aggregateByHour(spotId, start, end);

        int cumulativeIn = 0;
        int cumulativeOut = 0;
        int peak = 0;
        int latestHour = 0;
        double peakRate = 0;

        for (HourAggRow row : hours) {
            cumulativeIn += nz(row.getInCount());
            cumulativeOut += nz(row.getOutCount());
            int current = Math.max(0, cumulativeIn - cumulativeOut);
            peak = Math.max(peak, current);
            latestHour = Math.max(latestHour, row.getStatHour() == null ? 0 : row.getStatHour());
            double rate = maxCapacity > 0 ? current * 100.0 / maxCapacity : 0;
            peakRate = Math.max(peakRate, rate);

            TrafficFlowStat stat = new TrafficFlowStat();
            stat.setSpotId(spotId);
            stat.setZoneId(null);
            stat.setStatDate(date);
            stat.setStatHour(row.getStatHour());
            stat.setInCount(cumulativeIn);
            stat.setOutCount(cumulativeOut);
            stat.setCurrentCount(current);
            stat.setPeakCount(peak);
            stat.setCapacityRate(round2(rate));
            stat.setDataSource(1);
            flowStatMapper.insert(stat);
        }

        // 分区热力分布，归属到当天最新小时的桶
        Map<Long, Integer> zoneCapacity = loadZoneCapacity(spotId);
        List<ZoneAggRow> zoneRows = rawRecordMapper.aggregateByZone(spotId, start, end);
        int heatHour = hours.isEmpty() ? 23 : latestHour;
        for (ZoneAggRow zoneRow : zoneRows) {
            int capacity = zoneCapacity.getOrDefault(zoneRow.getZoneId(), 3600);
            int people = nz(zoneRow.getPeopleCount());
            double score = capacity > 0 ? Math.min(100.0, people * 100.0 / capacity) : 0;
            TrafficHeatStat heat = new TrafficHeatStat();
            heat.setSpotId(spotId);
            heat.setZoneId(zoneRow.getZoneId());
            heat.setStatDate(date);
            heat.setStatHour(heatHour);
            heat.setPeopleCount(people);
            heat.setHeatScore(round2(score));
            heat.setDensityLevel(densityLevel(score));
            heatStatMapper.insert(heat);
        }

        boolean alertRaised = raiseAlertIfNeeded(spot, date, peak, peakRate, maxCapacity);
        return new RebuildResult(spotId, date, hours.size(), zoneRows.size(), round2d(peakRate), alertRaised);
    }

    /** 实时客流看板数据：在园人数、承载率、设备在线情况 */
    public Realtime realtime(Long spotId) {
        ScenicSpot spot = scenicSpotService.getRequired(spotId);
        LocalDate today = LocalDate.now();
        List<TrafficFlowStat> curve = flowStatMapper.selectDailyCurve(spotId, today);
        TrafficFlowStat latest = flowStatMapper.selectLatest(spotId, today);

        int current = latest == null || latest.getCurrentCount() == null ? 0 : latest.getCurrentCount();
        int todayTotal = curve.stream()
                .mapToInt(s -> nz(s.getInCount()))
                .max().orElse(0);
        int maxCapacity = spot.getMaxCapacity() == null ? 0 : spot.getMaxCapacity();
        double rate = maxCapacity > 0 ? current * 100.0 / maxCapacity : 0;

        List<Device> devices = deviceMapper.selectList(Wrappers.<Device>lambdaQuery()
                .eq(Device::getSpotId, spotId)
                .eq(Device::getStatus, 1));
        int online = (int) devices.stream()
                .filter(d -> d.getOnlineStatus() != null && d.getOnlineStatus() != 0)
                .count();

        return new Realtime(spotId, spot.getSpotName(), current, todayTotal, round2d(rate),
                warnLevel(rate), maxCapacity, devices.size(), online,
                rawRecordMapper.countPendingSync(), LocalDateTime.now());
    }

    /** 今日与对比日的客流曲线，对应管理端「今日 vs 昨日」趋势图 */
    public Trend trend(Long spotId, LocalDate statDate, LocalDate compareDate) {
        scenicSpotService.getRequired(spotId);
        LocalDate date = statDate == null ? LocalDate.now() : statDate;
        LocalDate compare = compareDate == null ? date.minusDays(1) : compareDate;
        List<TrafficFlowStat> compareRows = flowStatMapper.selectDailyCurve(spotId, compare);
        if (compareRows.isEmpty() && compareDate == null) {
            // 昨天没有统计数据时（例如库里只有当天数据），向前找最近一个有数据的日期，
            // 避免整条对比曲线全是 0；返回的 compareDate 就是实际用于对比的日期。
            for (int back = 2; back <= 7; back++) {
                LocalDate candidate = date.minusDays(back);
                List<TrafficFlowStat> rows = flowStatMapper.selectDailyCurve(spotId, candidate);
                if (!rows.isEmpty()) {
                    compare = candidate;
                    compareRows = rows;
                    break;
                }
            }
        }
        return new Trend(date, flowStatMapper.selectDailyCurve(spotId, date), compare, compareRows);
    }

    /** 最新一小时的热力分布 */
    public List<HeatCellRow> heat(Long spotId, LocalDate statDate) {
        scenicSpotService.getRequired(spotId);
        LocalDate date = statDate == null ? LocalDate.now() : statDate;
        Integer hour = heatStatMapper.selectLatestHour(spotId, date);
        if (hour == null) {
            return List.of();
        }
        return heatStatMapper.selectHeatCells(spotId, date, hour);
    }

    /**
     * 分区拥挤度映射，供路线规划使用：分区 ID → 拥挤度 0-1。
     */
    public Map<Long, Double> crowdByZone(Long spotId) {
        if (spotId == null) {
            return Map.of();
        }
        LocalDate today = LocalDate.now();
        Integer hour = heatStatMapper.selectLatestHour(spotId, today);
        if (hour == null) {
            return Map.of();
        }
        return heatStatMapper.selectHeatCells(spotId, today, hour).stream()
                .collect(Collectors.toMap(HeatCellRow::getZoneId,
                        row -> Math.min(1.0, row.getHeatScore() == null ? 0.5
                                : row.getHeatScore().doubleValue() / 100.0),
                        (a, b) -> a));
    }

    /** 单日客流汇总（历史查询用） */
    public record DailyTraffic(LocalDate statDate, int peakCount, int lastCurrentCount,
                               int totalIn, double peakCapacityRate) {
    }

    /**
     * 历史客流查询：按日期区间聚合出每天的峰值、闭园前在园人数与当日累计入园。
     * 数据取自小时统计表 traffic_flow_stat，不直接扫原始采集大表。
     */
    public List<DailyTraffic> history(Long spotId, LocalDate startDate, LocalDate endDate) {
        scenicSpotService.getRequired(spotId);
        LocalDate end = endDate == null ? LocalDate.now() : endDate;
        LocalDate start = startDate == null ? end.minusDays(6) : startDate;
        Map<LocalDate, List<TrafficFlowStat>> grouped = rawHistory(spotId, start, end);
        List<DailyTraffic> list = new ArrayList<>();
        grouped.forEach((date, rows) -> {
            int peak = 0;
            int last = 0;
            int totalIn = 0;
            double peakRate = 0;
            for (TrafficFlowStat row : rows) {
                peak = Math.max(peak, nz(row.getPeakCount()));
                last = nz(row.getCurrentCount());
                totalIn = Math.max(totalIn, nz(row.getInCount()));
                peakRate = Math.max(peakRate, row.getCapacityRate() == null ? 0 : row.getCapacityRate().doubleValue());
            }
            list.add(new DailyTraffic(date, peak, last, totalIn, round2d(peakRate)));
        });
        list.sort(Comparator.comparing(DailyTraffic::statDate));
        return list;
    }

    private Map<LocalDate, List<TrafficFlowStat>> rawHistory(Long spotId, LocalDate start, LocalDate end) {
        Map<LocalDate, List<TrafficFlowStat>> grouped = new TreeMap<>();
        for (TrafficFlowStat row : flowStatMapper.selectRange(spotId, start, end)) {
            grouped.computeIfAbsent(row.getStatDate(), k -> new ArrayList<>()).add(row);
        }
        return grouped;
    }

    /** 导出历史客流报表（CSV，带 BOM 便于 Excel 打开） */
    public String exportHistoryCsv(Long spotId, LocalDate startDate, LocalDate endDate) {
        StringBuilder sb = new StringBuilder("\uFEFF");
        sb.append("日期,当日累计入园(人次),峰值在园(人),闭园前在园(人),峰值承载率(%)\n");
        for (DailyTraffic d : history(spotId, startDate, endDate)) {
            sb.append(d.statDate()).append(',')
              .append(d.totalIn()).append(',')
              .append(d.peakCount()).append(',')
              .append(d.lastCurrentCount()).append(',')
              .append(d.peakCapacityRate()).append('\n');
        }
        return sb.toString();
    }

    /** 承载率超阈值时生成预警与分流建议 */
    private boolean raiseAlertIfNeeded(ScenicSpot spot, LocalDate date, int peak, double peakRate, int maxCapacity) {
        if (maxCapacity <= 0) {
            return false;
        }
        double warnRate = DEFAULT_WARN_RATE;
        if (spot.getWarnCapacity() != null && spot.getWarnCapacity() > 0) {
            warnRate = Math.min(warnRate, spot.getWarnCapacity() * 100.0 / maxCapacity);
        }
        if (peakRate < warnRate) {
            return false;
        }
        Long exists = alertMapper.selectCount(Wrappers.<TrafficAlert>lambdaQuery()
                .eq(TrafficAlert::getSpotId, spot.getId())
                .eq(TrafficAlert::getAlertType, 1)
                .eq(TrafficAlert::getHandleStatus, 0));
        if (exists != null && exists > 0) {
            return false;
        }
        TrafficAlert alert = new TrafficAlert();
        alert.setSpotId(spot.getId());
        alert.setAlertType(1);
        alert.setAlertLevel(peakRate >= 100 ? 4 : peakRate >= 90 ? 3 : 2);
        alert.setAlertTitle(spot.getSpotName() + "客流预警");
        alert.setAlertContent(String.format("%s 当日峰值在园 %d 人，承载率 %.1f%%，已超过预警阈值 %.1f%%。",
                date, peak, peakRate, warnRate));
        alert.setThresholdValue(round2(warnRate));
        alert.setActualValue(round2(peakRate));
        alert.setSuggestAction("提前开放备用入园通道，并向在途游客推送错峰提示");
        alert.setHandleStatus(0);
        alert.setCreatedAt(LocalDateTime.now());
        alertMapper.insert(alert);
        return true;
    }

    private Map<Long, Integer> loadZoneCapacity(Long spotId) {
        Map<Long, Integer> map = new HashMap<>();
        for (SpotZone zone : spotZoneMapper.selectList(Wrappers.<SpotZone>lambdaQuery()
                .eq(SpotZone::getSpotId, spotId))) {
            map.put(zone.getId(), zone.getCapacity() == null ? 3600 : zone.getCapacity());
        }
        return map;
    }

    static int densityLevel(double score) {
        if (score >= 90) {
            return 4;
        }
        if (score >= 70) {
            return 3;
        }
        if (score >= 45) {
            return 2;
        }
        return 1;
    }

    static String warnLevel(double rate) {
        if (rate >= 100) {
            return "红色预警";
        }
        if (rate >= DEFAULT_WARN_RATE) {
            return "橙色预警";
        }
        if (rate >= 60) {
            return "黄色关注";
        }
        return "蓝色正常";
    }

    static int nz(Integer value) {
        return value == null ? 0 : value;
    }

    static BigDecimal round2(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
    }

    /** 记录类字段为 double 时使用的取整 */
    static double round2d(double value) {
        return Math.round(value * 100) / 100.0;
    }
}
