package com.guilin.tourism.service.security;

import com.guilin.tourism.common.util.HashUtils;
import com.guilin.tourism.domain.entity.merchant.MerchantApply;
import com.guilin.tourism.domain.entity.route.UserRoute;
import com.guilin.tourism.domain.entity.security.AuditLog;
import com.guilin.tourism.domain.entity.trade.BizOrder;
import com.guilin.tourism.domain.entity.trade.SettlementBatch;

import java.math.BigDecimal;

/**
 * 存证哈希的规范化载荷。
 *
 * <p>这是「区块链校验」功能能成立的关键：上链哈希必须能<b>用当前数据库里的数据重新算出来</b>，
 * 才能比对出数据有没有被改动。所以载荷不能用 Map 这种顺序不固定的结构，
 * 统一改成拼接固定顺序的字符串，并且只取最能代表这条业务的核心字段。</p>
 *
 * <p>哈希算法：sha256(bizType + "|" + bizNo + "|" + payload)。</p>
 */
public final class ChainPayloads {

    private ChainPayloads() {
    }

    /** 订单：订单号 + 实付金额 + 经营者实收 + 是否助农 */
    public static String order(BizOrder o) {
        return join("orderNo", o.getOrderNo(), "payAmount", nz(o.getPayAmount()),
                "ownerAmount", nz(o.getOwnerAmount()), "farmerItem", o.getHasFarmerItem());
    }

    /** 农户 / 商户资质：申请单号 + 主体名称 + 类型 + 所在县 */
    public static String apply(MerchantApply a) {
        return join("applyNo", a.getApplyNo(), "subject", a.getSubjectName(),
                "type", a.getApplyType(), "county", a.getCounty());
    }

    /** 结算批次：批次号 + 结算主体 + 结算金额 + 周期 */
    public static String settlement(SettlementBatch b) {
        return join("batchNo", b.getBatchNo(), "owner", b.getOwnerName(),
                "settleAmount", nz(b.getSettleAmount()),
                "period", b.getPeriodStart() + "~" + b.getPeriodEnd());
    }

    /** 路线版权：路线编号 + 名称 + 总花费 */
    public static String route(UserRoute r) {
        return join("routeNo", r.getRouteNo(), "name", r.getRouteName(), "cost", nz(r.getTotalCost()));
    }

    /** 管理端操作审计 */
    public static String audit(AuditLog l) {
        return join("operator", l.getUserName(), "module", l.getModule(),
                "action", l.getAction(), "bizType", l.getBizType());
    }

    /** 游客身份确权：只拼用户ID与身份哈希，不含手机号明文 */
    public static String visitor(Long userId, String idCardHash) {
        return join("userId", userId, "idCardHash", idCardHash);
    }

    public static String hashOf(int bizType, String bizNo, String payload) {
        return HashUtils.sha256(bizType + "|" + bizNo + "|" + payload);
    }

    public static String txHashOf(String recordNo, String dataHash) {
        return HashUtils.sha256(recordNo + dataHash);
    }

    private static String join(Object... kv) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            if (sb.length() > 0) {
                sb.append('&');
            }
            sb.append(kv[i]).append('=').append(kv[i + 1] == null ? "" : kv[i + 1]);
        }
        return sb.toString();
    }

    private static String nz(BigDecimal v) {
        return v == null ? "0" : v.stripTrailingZeros().toPlainString();
    }
}