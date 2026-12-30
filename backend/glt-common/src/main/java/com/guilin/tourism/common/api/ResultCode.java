package com.guilin.tourism.common.api;

/**
 * 统一响应码。
 * 200 段为通用状态，1000 段为业务状态，便于前端与日志统一识别。
 */
public enum ResultCode {

    SUCCESS(200, "操作成功"),

    PARAM_ERROR(400, "请求参数不合法"),
    UNAUTHORIZED(401, "未登录或登录已过期"),
    FORBIDDEN(403, "无权访问该数据"),
    NOT_FOUND(404, "请求的资源不存在"),
    METHOD_NOT_ALLOWED(405, "请求方法不支持"),
    SYSTEM_ERROR(500, "系统开小差了，请稍后重试"),

    DEVICE_NOT_FOUND(1001, "采集设备不存在或已停用"),
    TRAFFIC_DATA_DUPLICATED(1002, "采集数据重复上报，已自动忽略"),
    TRAFFIC_DATA_INVALID(1003, "采集数据格式不合法"),
    SPOT_NOT_FOUND(1004, "景区不存在"),
    NO_CANDIDATE_SPOT(1005, "当前条件下没有可用景点，请放宽时间或体力限制"),
    ROUTE_SOLVE_FAILED(1006, "路线求解失败，请稍后重试"),
    ROUTE_NOT_FOUND(1007, "路线不存在或已过期"),
    OPERATION_CONFLICT(1008, "数据已被其他操作修改，请刷新后重试");

    private final int code;
    private final String message;

    ResultCode(int code, String message) {
        this.code = code;
        this.message = message;
    }

    public int getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }
}
