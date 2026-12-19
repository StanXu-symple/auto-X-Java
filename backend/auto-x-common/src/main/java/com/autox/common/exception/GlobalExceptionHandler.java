package com.autox.common.exception;

import com.autox.common.enums.ErrorCodeEnum;
import com.autox.common.vo.ApiErrorVO;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.stream.Collectors;

/**
 * 全局异常统一处理器
 * 将业务异常、参数校验异常及未知运行时异常统一封装为前端可识别的标准结构
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ApiErrorVO> handleBusinessException(BusinessException ex) {
        ErrorCodeEnum codeEnum = ex.getErrorCode();
        ApiErrorVO body = ApiErrorVO.of(codeEnum.getCode(), ex.getMessage(), ex.getDetails());
        return ResponseEntity.status(codeEnum.getHttpStatus()).body(body);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorVO> handleValidationException(MethodArgumentNotValidException ex) {
        String joinedMessage = ex.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .collect(Collectors.joining("；"));
        if (joinedMessage.isBlank()) {
            joinedMessage = ErrorCodeEnum.UNPROCESSABLE_ENTITY.getDefaultMessage();
        }
        ApiErrorVO body = ApiErrorVO.of(ErrorCodeEnum.UNPROCESSABLE_ENTITY.getCode(), joinedMessage, null);
        return ResponseEntity.status(ErrorCodeEnum.UNPROCESSABLE_ENTITY.getHttpStatus()).body(body);
    }

    @ExceptionHandler({
            ConstraintViolationException.class,
            MissingServletRequestParameterException.class,
            MethodArgumentTypeMismatchException.class,
            HttpMessageNotReadableException.class,
            IllegalArgumentException.class
    })
    public ResponseEntity<ApiErrorVO> handleBadRequestException(Exception ex) {
        String message = ex.getMessage() != null && !ex.getMessage().isBlank()
                ? ex.getMessage()
                : ErrorCodeEnum.BAD_REQUEST.getDefaultMessage();
        ApiErrorVO body = ApiErrorVO.of(ErrorCodeEnum.BAD_REQUEST.getCode(), message, null);
        return ResponseEntity.status(ErrorCodeEnum.BAD_REQUEST.getHttpStatus()).body(body);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiErrorVO> handleUnsupportedMethod(HttpRequestMethodNotSupportedException ex) {
        ErrorCodeEnum code = ErrorCodeEnum.METHOD_NOT_ALLOWED;
        return ResponseEntity.status(code.getHttpStatus()).headers(ex.getHeaders())
                .body(ApiErrorVO.of(code.getCode(), code.getDefaultMessage(), null));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorVO> handleUnexpectedException(Exception ex) {
        log.error("未预期系统异常", ex);
        ApiErrorVO body = ApiErrorVO.of(
                ErrorCodeEnum.INTERNAL_ERROR.getCode(),
                ErrorCodeEnum.INTERNAL_ERROR.getDefaultMessage(),
                null
        );
        return ResponseEntity.status(ErrorCodeEnum.INTERNAL_ERROR.getHttpStatus()).body(body);
    }
}
