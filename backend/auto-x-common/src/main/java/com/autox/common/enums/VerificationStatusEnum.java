package com.autox.common.enums;

import lombok.Getter;

/**
 * 外部凭据连通性校验状态枚举
 */
@Getter
public enum VerificationStatusEnum {

    UNVERIFIED("unverified", "未验证"),
    VALID("valid", "验证通过"),
    INVALID("invalid", "凭据无效"),
    ERROR("error", "验证异常");

    private final String code;
    private final String description;

    VerificationStatusEnum(String code, String description) {
        this.code = code;
        this.description = description;
    }

    public static VerificationStatusEnum fromCode(String code) {
        for (VerificationStatusEnum item : values()) {
            if (item.code.equalsIgnoreCase(code)) {
                return item;
            }
        }
        return UNVERIFIED;
    }
}
