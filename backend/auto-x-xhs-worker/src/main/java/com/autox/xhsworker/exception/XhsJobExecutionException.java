package com.autox.xhsworker.exception;

import com.autox.xhsworker.enums.XhsFailureStageEnum;
import lombok.Getter;

/**
 * 浏览器自动化执行阶段化异常类
 * <p>
 * 显式携带 {@link XhsFailureStageEnum}，使上层任务服务能够精确判定本次异常属于
 * “点击发布前明确失败（failed + failureConfirmed=true）”还是“点击发布后结果待核对（uncertain）”，
 * 彻底杜绝依靠异常文本猜测是否已发出请求的不安全做法。
 */
@Getter
public class XhsJobExecutionException extends RuntimeException {

    /**
     * 发生异常时的执行阶段分类
     */
    private final XhsFailureStageEnum failureStage;

    /**
     * 是否需要销毁并重建当前持久化浏览器会话（例如浏览器进程崩溃或上下文损坏）
     */
    private final boolean discardContext;

    public XhsJobExecutionException(XhsFailureStageEnum failureStage, String message) {
        this(failureStage, message, null, false);
    }

    public XhsJobExecutionException(XhsFailureStageEnum failureStage, String message, Throwable cause) {
        this(failureStage, message, cause, false);
    }

    public XhsJobExecutionException(XhsFailureStageEnum failureStage,
                                    String message,
                                    Throwable cause,
                                    boolean discardContext) {
        super(message, cause);
        this.failureStage = failureStage != null ? failureStage : XhsFailureStageEnum.POST_SUBMIT_AMBIGUOUS;
        this.discardContext = discardContext;
    }
}
