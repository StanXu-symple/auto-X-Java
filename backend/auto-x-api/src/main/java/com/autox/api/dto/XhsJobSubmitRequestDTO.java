package com.autox.api.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 提交给小红书独立执行器（xhs-worker）的任务请求 DTO
 * 支持三类操作：login（登录态保存）、post（小红书图文发布）、x_screenshot（X 原帖截图）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class XhsJobSubmitRequestDTO {

    /**
     * 业务幂等任务 ID（32 位十六进制字符串）
     */
    private String jobId;

    /**
     * 归属管理员 ID（公共原帖截图使用 XhsConstants.PUBLIC_BROWSER_ADMIN_ID）
     */
    private Integer adminId;

    /**
     * 操作类型编码（login / post / x_screenshot）
     */
    private String operation;

    /**
     * 是否同步阻塞等待任务执行完成（手动发布与登录设为 true，后台自动分发设为 false）
     */
    private boolean syncWait;

    /**
     * 小红书笔记标题（post 操作必填）
     */
    private String title;

    /**
     * 小红书笔记正文（post 操作必填）
     */
    private String content;

    /**
     * 跨节点传输的图片文件列表（post 操作使用，无需共享磁盘卷）
     */
    private List<EncodedImageFileDTO> images;

    /**
     * X 原帖状态 ID（x_screenshot 操作必填）
     */
    private String tweetId;

    /**
     * X 原帖作者账号名（x_screenshot 操作必填）
     */
    private String username;

    /**
     * 期望匹配的推文正文（用于 DOM 防串帖校验）
     */
    private String expectedText;

    /**
     * 期望包含的媒体附件数量
     */
    private Integer expectedMediaCount;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class EncodedImageFileDTO {
        private String fileName;
        private String contentType;
        private String base64Content;
    }
}
