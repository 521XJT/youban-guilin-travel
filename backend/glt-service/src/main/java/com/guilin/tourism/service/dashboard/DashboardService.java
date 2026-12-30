package com.guilin.tourism.service.dashboard;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.guilin.tourism.domain.entity.merchant.Farmer;
import com.guilin.tourism.domain.entity.merchant.Merchant;
import com.guilin.tourism.domain.entity.merchant.MerchantApply;
import com.guilin.tourism.domain.entity.merchant.Product;
import com.guilin.tourism.domain.entity.profile.VisitorPortrait;
import com.guilin.tourism.domain.entity.security.BlockchainRecord;
import com.guilin.tourism.domain.entity.system.SysUser;
import com.guilin.tourism.domain.entity.traffic.TrafficAlert;
import com.guilin.tourism.domain.mapper.merchant.FarmerMapper;
import com.guilin.tourism.domain.mapper.merchant.MerchantApplyMapper;
import com.guilin.tourism.domain.mapper.merchant.MerchantMapper;
import com.guilin.tourism.domain.mapper.merchant.ProductMapper;
import com.guilin.tourism.domain.mapper.profile.VisitorPortraitMapper;
import com.guilin.tourism.domain.mapper.route.UserRouteMapper;
import com.guilin.tourism.domain.mapper.security.BlockchainRecordMapper;
import com.guilin.tourism.domain.mapper.system.SysUserMapper;
import com.guilin.tourism.domain.mapper.traffic.TrafficAlertMapper;
import com.guilin.tourism.domain.mapper.traffic.TrafficFlowStatMapper;
import com.guilin.tourism.domain.mapper.trade.BizOrderMapper;
import com.guilin.tourism.domain.row.DistributionRow;
import com.guilin.tourism.service.traffic.DeviceService;
import com.guilin.tourism.service.traffic.TrafficStatService;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 仪表盘聚合服务：一次请求返回运营总览需要的全部指标。
 * 数据来自预聚合表与计数查询，不扫原始采集大表。
 */
@Service
public class DashboardService {

    private final TrafficFlowStatMapper flowStatMapper;
    private final BizOrderMapper bizOrderMapper;
    private final TrafficAlertMapper alertMapper;
    private final BlockchainRecordMapper chainMapper;
    private final DeviceService deviceService;
    private final TrafficStatService trafficStatService;
    private final SysUserMapper sysUserMapper;
    private final MerchantMapper merchantMapper;
    private final FarmerMapper farmerMapper;
    private final MerchantApplyMapper applyMapper;
    private final ProductMapper productMapper;
    private final VisitorPortraitMapper portraitMapper;
    private final UserRouteMapper routeMapper;

    public DashboardService(TrafficFlowStatMapper flowStatMapper, BizOrderMapper bizOrderMapper,
                            TrafficAlertMapper alertMapper, BlockchainRecordMapper chainMapper,
                            DeviceService deviceService, TrafficStatService trafficStatService,
                            SysUserMapper sysUserMapper, MerchantMapper merchantMapper,
                            FarmerMapper farmerMapper, MerchantApplyMapper applyMapper,
                            ProductMapper productMapper, VisitorPortraitMapper portraitMapper,
                            UserRouteMapper routeMapper) {
        this.flowStatMapper = flowStatMapper;
        this.bizOrderMapper = bizOrderMapper;
        this.alertMapper = alertMapper;
        this.chainMapper = chainMapper;
        this.deviceService = deviceService;
        this.trafficStatService = trafficStatService;
        this.sysUserMapper = sysUserMapper;
        this.merchantMapper = merchantMapper;
        this.farmerMapper = farmerMapper;
        this.applyMapper = applyMapper;
        this.productMapper = productMapper;
        this.portraitMapper = portraitMapper;
        this.routeMapper = routeMapper;
    }

    public record SpotTraffic(String spotName, int peakCount) {
    }

    public record DashboardOverview(LocalDate statDate,
                                    int todayVisits, long todayOrders, BigDecimal todayAmount,
                                    BigDecimal todayCommission, long farmerOrders, BigDecimal farmerAmount,
                                    long visitorCount, long onlineUsers, long merchantCount, long farmerCount,
                                    int deviceTotal, int deviceOnline, double deviceOnlineRate,
                                    int pendingAlerts, long chainRecords,
                                    long pendingApply, long pendingMerchants, long pendingFarmers, long pendingProducts,
                                    long refundingOrders,
                                    List<SpotTraffic> spotTraffic, List<TrafficAlert> alerts,
                                    List<DistributionRow> topSpots, List<DistributionRow> topProducts,
                                    List<DistributionRow> topRoutes,
                                    List<TrafficStatService.DailyTraffic> trafficTrend) {
    }

    public DashboardOverview overview() {
        LocalDate today = LocalDate.now();
        LocalDateTime from = today.atStartOfDay();
        LocalDateTime to = today.plusDays(1).atStartOfDay();

        Integer visits = flowStatMapper.sumDailyInCount(today);
        int todayVisits = visits == null ? 0 : visits;

        List<SpotTraffic> spotTraffic = new ArrayList<>();
        for (DistributionRow row : flowStatMapper.selectSpotOverview(today)) {
            spotTraffic.add(new SpotTraffic(row.getLabel(), row.getValue() == null ? 0 : row.getValue()));
        }

        Long orders = bizOrderMapper.countOrders(from, to);
        Long farmerOrders = bizOrderMapper.countFarmerOrders(from, to);
        BigDecimal amount = bizOrderMapper.sumPaidAmount(from, to);
        BigDecimal commission = bizOrderMapper.sumCommission(from, to);
        BigDecimal farmerAmount = bizOrderMapper.sumFarmerAmount();

        int deviceTotal = 0;
        int deviceOnline = 0;
        for (var device : deviceService.listBySpot(null)) {
            deviceTotal++;
            if (device.getOnlineStatus() != null && device.getOnlineStatus() != 0) {
                deviceOnline++;
            }
        }

        Long pending = alertMapper.selectCount(Wrappers.<TrafficAlert>lambdaQuery()
                .eq(TrafficAlert::getHandleStatus, 0));
        List<TrafficAlert> alerts = alertMapper.selectList(Wrappers.<TrafficAlert>lambdaQuery()
                .orderByDesc(TrafficAlert::getId).last("LIMIT 5"));
        Long chainCount = chainMapper.selectCount(Wrappers.<BlockchainRecord>lambdaQuery()
                .eq(BlockchainRecord::getChainStatus, 1));

        long visitorCount = nz(sysUserMapper.selectCount(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getUserType, 1)));
        long onlineUsers = nz(portraitMapper.selectCount(Wrappers.<VisitorPortrait>lambdaQuery()
                .ge(VisitorPortrait::getLastActiveAt, today.atStartOfDay())));
        long merchantCount = nz(merchantMapper.selectCount(Wrappers.<Merchant>lambdaQuery()
                .eq(Merchant::getStatus, 1)));
        long farmerCount = nz(farmerMapper.selectCount(Wrappers.<Farmer>lambdaQuery()
                .eq(Farmer::getStatus, 1)));

        long pendingApply = nz(applyMapper.selectCount(Wrappers.<MerchantApply>lambdaQuery()
                .eq(MerchantApply::getStatus, 0)));
        long pendingMerchants = nz(applyMapper.selectCount(Wrappers.<MerchantApply>lambdaQuery()
                .eq(MerchantApply::getStatus, 0).eq(MerchantApply::getApplyType, 1)));
        long pendingFarmers = nz(applyMapper.selectCount(Wrappers.<MerchantApply>lambdaQuery()
                .eq(MerchantApply::getStatus, 0).eq(MerchantApply::getApplyType, 2)));
        long pendingProducts = nz(productMapper.selectCount(Wrappers.<Product>lambdaQuery()
                .eq(Product::getAuditStatus, 0)));
        long refundingOrders = nz(bizOrderMapper.selectCount(Wrappers.<com.guilin.tourism.domain.entity.trade.BizOrder>lambdaQuery()
                .eq(com.guilin.tourism.domain.entity.trade.BizOrder::getRefundStatus, 1)));

        double onlineRate = deviceTotal == 0 ? 0 : Math.round(deviceOnline * 1000.0 / deviceTotal) / 10.0;
        List<TrafficStatService.DailyTraffic> trend = todayVisits == 0 ? List.of()
                : trafficStatService.history(4L, today.minusDays(6), today);

        return new DashboardOverview(today, todayVisits, nz(orders), scale(amount), scale(commission),
                nz(farmerOrders), scale(farmerAmount), visitorCount, onlineUsers, merchantCount, farmerCount,
                deviceTotal, deviceOnline, onlineRate, pending == null ? 0 : pending.intValue(), nz(chainCount),
                pendingApply, pendingMerchants, pendingFarmers, pendingProducts, refundingOrders,
                spotTraffic, alerts, bizOrderMapper.topSpots(), bizOrderMapper.topProducts(),
                routeMapper.topRoutes(), trend);
    }

    private long nz(Long v) {
        return v == null ? 0 : v;
    }

    private BigDecimal scale(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value.setScale(2, RoundingMode.HALF_UP);
    }
}