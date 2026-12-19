package com.autox.skill.enums;

import com.autox.common.enums.ErrorCodeEnum;
import com.autox.common.exception.BusinessException;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** 全局推理强度。跟随模型默认时不发送参数，关闭则显式请求不推理。 */
@Getter
@RequiredArgsConstructor
public enum ReasoningEffortEnum {
    DEFAULT("default", "模型默认"), NONE("none", "关闭"), MINIMAL("minimal", "最低"),
    LOW("low", "低"), MEDIUM("medium", "中"), HIGH("high", "高"),
    XHIGH("xhigh", "超高"), MAX("max", "最大");

    private final String code;
    private final String description;

    public static ReasoningEffortEnum fromCode(String code) {
        for (var effort : values()) {
            if (effort.code.equalsIgnoreCase(code)) return effort;
        }
        throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, "推理强度无效");
    }
}
