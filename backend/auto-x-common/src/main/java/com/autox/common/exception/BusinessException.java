package com.autox.common.exception;

import com.autox.common.enums.ErrorCodeEnum;
import lombok.Getter;

/**
 * 统一业务异常类
 * 携带标准错误码枚举、可读中文提示以及可选的结构化附加详情（如占位符占用目标列表）
 */
@Getter
public class BusinessException extends RuntimeException {

    private final ErrorCodeEnum errorCode;
    private final Object details;

    public BusinessException(ErrorCodeEnum errorCode) {
        super(errorCode.getDefaultMessage());
        this.errorCode = errorCode;
        this.details = null;
    }

    public BusinessException(ErrorCodeEnum errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
        this.details = null;
    }

    public BusinessException(ErrorCodeEnum errorCode, String message, Object details) {
        super(message);
        this.errorCode = errorCode;
        this.details = details;
    }
}
