package com.autox.common.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 统一 API 错误响应对象
 * 同时兼容前端 Axios getErrorMessage、fetch SSE 错误解析及特定错误码（如 qq_placeholder_in_use）判定
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ApiErrorVO {

    /**
     * 兼容 FastAPI 风格错误描述字段
     */
    private String detail;

    /**
     * 标准中文错误消息字段
     */
    private String message;

    /**
     * 结构化错误详情对象
     */
    private ErrorDetail error;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ErrorDetail {
        private String code;
        private String message;
        private Object details;
    }

    public static ApiErrorVO of(String code, String message, Object details) {
        return new ApiErrorVO(message, message, new ErrorDetail(code, message, details));
    }
}
