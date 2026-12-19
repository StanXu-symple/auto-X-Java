package com.autox.poller.exception;

import com.autox.common.enums.ErrorCodeEnum;
import com.autox.common.exception.BusinessException;
import lombok.Getter;

import java.time.Instant;

/** 保留上游状态与限流窗口，避免将响应正文或请求凭据写入轮询日志。 */
@Getter
public class XQueryException extends BusinessException {
    private final int httpStatus;
    private final Instant resetAt;

    public XQueryException(ErrorCodeEnum code, String message, int httpStatus, Instant resetAt) {
        super(code, message);
        this.httpStatus = httpStatus;
        this.resetAt = resetAt;
    }
}
