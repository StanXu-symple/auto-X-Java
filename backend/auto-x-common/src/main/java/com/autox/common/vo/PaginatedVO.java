package com.autox.common.vo;

import com.autox.common.constant.CommonConstants;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Collections;
import java.util.List;

/**
 * 标准分页响应视图对象
 * 字段与 Vue 前端 PaginatedResponse<T> 严格一致：items, total, page, page_size, pages
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PaginatedVO<T> {

    private List<T> items;

    private long total;

    private int page;

    @JsonProperty("page_size")
    private int pageSize;

    private int pages;

    /**
     * 构造标准分页结果
     *
     * @param items    当前页数据列表
     * @param total    总记录数
     * @param page     当前页码（1 起始）
     * @param pageSize 每页大小
     */
    public static <T> PaginatedVO<T> of(List<T> items, long total, int page, int pageSize) {
        int safePage = Math.max(page, CommonConstants.DEFAULT_PAGE);
        int safeSize = Math.max(pageSize, 1);
        int totalPages = total <= 0 ? 0 : (int) ((total + safeSize - 1) / safeSize);
        List<T> safeItems = items != null ? items : Collections.emptyList();
        return new PaginatedVO<>(safeItems, total, safePage, safeSize, totalPages);
    }
}
