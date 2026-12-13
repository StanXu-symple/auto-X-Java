package com.autox.xhsworker.enums;

import lombok.Getter;

/**
 * 小红书图文发布异常阶段分类枚举
 * <p>
 * 设计意图：严格区分“点击发布按钮前的明确失败（平台绝对不可能已生成笔记，允许安全重试）”与
 * “点击发布按钮后的不确定异常（请求可能已到达小红书服务端，严禁自动重发以防重复发帖）”。
 */
@Getter
public enum XhsFailureStageEnum {

    /**
     * 点击发布按钮前失败（如凭据失效、登录重定向、上传失败、编辑器未就绪），平台未收到发布请求，可安全重试
     */
    PRE_SUBMIT("pre_submit", "点击发布前明确失败", true),

    /**
     * 点击发布后平台页面明确弹出表单/规则校验拒绝（未成功入库），属于明确失败
     */
    PLATFORM_REJECTED("platform_rejected", "平台明确校验拒绝", true),

    /**
     * 已触发点击发布动作后出现超时、网络中断或浏览器崩溃，平台最终状态无法断定，需进入结果待核对态
     */
    POST_SUBMIT_AMBIGUOUS("post_submit_ambiguous", "点击发布后结果不确定", false);

    /**
     * 阶段编码
     */
    private final String code;

    /**
     * 中文阶段说明
     */
    private final String description;

    /**
     * 是否确认平台未发布成功（true 表示可安全归类为 failed 且 failureConfirmed=true；false 表示必须归类为 uncertain）
     */
    private final boolean failureConfirmed;

    XhsFailureStageEnum(String code, String description, boolean failureConfirmed) {
        this.code = code;
        this.description = description;
        this.failureConfirmed = failureConfirmed;
    }

    /**
     * 根据编码解析失败阶段枚举，未知编码默认按不确定态处理以保障防重安全
     *
     * @param code 阶段编码
     * @return 匹配的枚举实例
     */
    public static XhsFailureStageEnum fromCode(String code) {
        if (code == null || code.isBlank()) {
            return POST_SUBMIT_AMBIGUOUS;
        }
        for (XhsFailureStageEnum item : values()) {
            if (item.code.equalsIgnoreCase(code)) {
                return item;
            }
        }
        return POST_SUBMIT_AMBIGUOUS;
    }
}
