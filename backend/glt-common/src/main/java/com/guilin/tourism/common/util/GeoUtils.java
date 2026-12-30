package com.guilin.tourism.common.util;

/**
 * 地理计算工具。用于路线节点间的距离估算与就近推荐。
 */
public final class GeoUtils {

    /** 地球平均半径（公里） */
    private static final double EARTH_RADIUS_KM = 6371.0088;

    private GeoUtils() {
    }

    /**
     * 计算两个经纬度点之间的球面距离（公里），Haversine 公式。
     */
    public static double distanceKm(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return EARTH_RADIUS_KM * c;
    }

    /**
     * 按步行 4.5 公里/小时估算两点间步行时间（分钟），最短按 5 分钟计。
     */
    public static int walkMinutes(double distanceKm) {
        return Math.max(5, (int) Math.round(distanceKm / 4.5 * 60));
    }
}
