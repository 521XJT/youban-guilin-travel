package com.guilin.tourism.algorithm.core;

/**
 * 景点之间的交通时间模型。
 *
 * <p>桂林景点分布跨度大：市区到龙脊梯田约 100 公里，到猫儿山约 80 公里。
 * 如果统一按步行速度计算，跨区景点永远排不进一天行程，因此按距离分段估算：</p>
 *
 * <ul>
 *   <li>1.5 公里以内：步行，4.5 公里/小时</li>
 *   <li>1.5 - 15 公里：接驳车 / 骑行，按 15 公里/小时</li>
 *   <li>15 公里以上：旅游大巴 / 自驾，按 40 公里/小时</li>
 * </ul>
 */
public final class TravelModel {

    public static final double WALK_MAX_KM = 1.5;
    public static final double SHUTTLE_MAX_KM = 15.0;

    private TravelModel() {
    }

    /** 点到点交通耗时（分钟） */
    public static int minutes(double km) {
        if (km <= 0.3) {
            return 0;
        }
        if (km <= WALK_MAX_KM) {
            return Math.max(5, (int) Math.round(km / 4.5 * 60));
        }
        if (km <= SHUTTLE_MAX_KM) {
            return Math.max(8, (int) Math.round(km / 15.0 * 60));
        }
        return (int) Math.round(km / 40.0 * 60);
    }

    /** 这段路程中真正需要步行的那部分（公里），长途部分不计入步行量 */
    public static double walkKm(double km) {
        return km <= WALK_MAX_KM ? km : 0;
    }

    /** 交通方式 1步行 2接驳车 4骑行 5自驾 */
    public static int mode(double km) {
        if (km <= 0.3) {
            return 1;
        }
        if (km <= WALK_MAX_KM) {
            return 1;
        }
        if (km <= SHUTTLE_MAX_KM) {
            return 2;
        }
        return 5;
    }
}
