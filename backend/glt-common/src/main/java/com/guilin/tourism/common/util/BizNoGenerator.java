package com.guilin.tourism.common.util;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 业务单号生成器。
 * 格式：前缀 + yyyyMMdd + 6 位序列，例如 RT20260913000001。
 * 单机可用；分布式部署时替换为雪花 ID 或 Redis 自增序列。
 */
public final class BizNoGenerator {

    public static final String PREFIX_ROUTE = "RT";
    public static final String PREFIX_ORDER = "GL";
    public static final String PREFIX_TASK = "TASK";
    public static final String PREFIX_CHAIN = "BC";

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final AtomicInteger SEQ = new AtomicInteger(ThreadLocalRandom.current().nextInt(1000));

    private BizNoGenerator() {
    }

    public static String next(String prefix) {
        int seq = SEQ.updateAndGet(v -> v >= 999999 ? 1 : v + 1);
        return prefix + LocalDate.now().format(DAY) + String.format("%06d", seq);
    }

    public static String nextRouteNo() {
        return next(PREFIX_ROUTE);
    }

    public static String nextOrderNo() {
        return next(PREFIX_ORDER);
    }

    public static String nextTaskNo() {
        return next(PREFIX_TASK);
    }

    public static String nextChainNo() {
        return next(PREFIX_CHAIN);
    }
}
