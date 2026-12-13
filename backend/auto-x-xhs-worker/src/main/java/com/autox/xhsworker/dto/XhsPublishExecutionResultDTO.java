package com.autox.xhsworker.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 小红书创作者中心图文发布底层执行结果 DTO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class XhsPublishExecutionResultDTO {

    /**
     * 是否确认发布成功
     */
    private boolean success;

    /**
     * 提取到的小红书 24 位十六进制笔记 ID（若页面已暴露）
     */
    private String noteId;

    /**
     * 校验合法的公开笔记访问 URL（若可构造或已跳转）
     */
    private String publishedUrl;

    /**
     * 执行结果中文摘要消息
     */
    private String message;
}
