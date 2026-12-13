package com.autox.api.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 小红书发布过程安全验证二维码轮询响应对象
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class XhsVerificationVO {

    /**
     * 当前是否需要管理员扫码完成安全验证
     */
    private boolean required;

    /**
     * Base64 Data URI 图片内容（data:image/png;base64,...），版本未变化时可为空以节省带宽
     */
    private String image;

    /**
     * 二维码图片内容版本号（SHA-256 前缀）
     */
    private String version;
}
