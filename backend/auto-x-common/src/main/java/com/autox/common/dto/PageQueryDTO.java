package com.autox.common.dto;

import com.autox.common.constant.CommonConstants;
import lombok.Data;

/**
 * 通用分页查询参数基类
 */
@Data
public class PageQueryDTO {

    private Integer page = CommonConstants.DEFAULT_PAGE;

    private Integer pageSize = CommonConstants.DEFAULT_PAGE_SIZE;

    /**
     * 获取规范化页码（最小为 1）
     */
    public int normalizedPage() {
        return page == null || page < 1 ? CommonConstants.DEFAULT_PAGE : page;
    }

    /**
     * 获取规范化每页大小（限制在 1..MAX_PAGE_SIZE 之间）
     */
    public int normalizedPageSize() {
        if (pageSize == null || pageSize < 1) {
            return CommonConstants.DEFAULT_PAGE_SIZE;
        }
        return Math.min(pageSize, CommonConstants.MAX_PAGE_SIZE);
    }
}
