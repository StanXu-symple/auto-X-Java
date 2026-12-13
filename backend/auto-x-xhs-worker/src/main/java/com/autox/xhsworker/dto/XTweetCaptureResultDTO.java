package com.autox.xhsworker.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * X（Twitter）公开原帖 `<article>` 校验与截图采集结果 DTO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class XTweetCaptureResultDTO {

    /**
     * 截取到的目标推文 `<article>` 原始 PNG 二进制字节
     */
    private byte[] pngBytes;

    /**
     * PNG 内容 SHA-256 十六进制摘要
     */
    private String sha256;

    /**
     * 从 PNG IHDR 头解析校验后的图片宽度（像素）
     */
    private int width;

    /**
     * 从 PNG IHDR 头解析校验后的图片高度（像素）
     */
    private int height;

    /**
     * 推文状态 ID
     */
    private String tweetId;

    /**
     * 经 DOM 校验确认的作者用户名
     */
    private String authorUsername;

    /**
     * 原帖规范 HTTPS 地址
     */
    private String canonicalUrl;

    /**
     * 截图完成 UTC 时间戳
     */
    private Instant capturedAt;
}
