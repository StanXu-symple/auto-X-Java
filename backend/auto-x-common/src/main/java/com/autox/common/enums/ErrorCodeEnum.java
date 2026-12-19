package com.autox.common.enums;

import lombok.Getter;

/**
 * 全局错误码与 HTTP 状态码枚举
 * 严格与前端错误解析逻辑（detail、message、error.code）保持对齐
 */
@Getter
public enum ErrorCodeEnum {

    BAD_REQUEST(400, "bad_request", "请求参数不合法"),
    UNAUTHORIZED(401, "unauthorized", "登录凭证无效或已过期，请重新登录"),
    FORBIDDEN(403, "forbidden", "当前操作权限不足"),
    NOT_FOUND(404, "not_found", "请求的资源不存在"),
    METHOD_NOT_ALLOWED(405, "method_not_allowed", "该接口不支持此请求方法"),
    CONFLICT(409, "conflict", "资源状态冲突，请刷新后重试"),
    QQ_PLACEHOLDER_IN_USE(409, "qq_placeholder_in_use", "该占位符正在被群推送目标使用，无法删除"),
    UNPROCESSABLE_ENTITY(422, "validation_error", "输入内容校验未通过"),
    QQ_TEMPLATE_COLLISION(422, "qq_template_collision", "自定义变量不能覆盖已配置占位符"),
    QQ_TEMPLATE_INVALID(422, "qq_template_invalid", "占位符格式不合法，仅支持简单小写字段名"),
    QQ_TEMPLATE_UNKNOWN(422, "qq_template_unknown", "消息模板中包含未配置的占位符"),
    RATE_LIMITED(429, "rate_limited", "请求过于频繁，请稍后重试"),
    UPSTREAM_ERROR(502, "upstream_error", "外部服务请求失败"),
    SERVICE_UNAVAILABLE(503, "service_unavailable", "依赖执行服务暂时不可用"),
    INTERNAL_ERROR(500, "internal_error", "服务器内部处理异常");

    /**
     * 对应的 HTTP 响应状态码
     */
    private final int httpStatus;

    /**
     * 结构化业务错误标识码
     */
    private final String code;

    /**
     * 默认中文错误提示
     */
    private final String defaultMessage;

    ErrorCodeEnum(int httpStatus, String code, String defaultMessage) {
        this.httpStatus = httpStatus;
        this.code = code;
        this.defaultMessage = defaultMessage;
    }
}
