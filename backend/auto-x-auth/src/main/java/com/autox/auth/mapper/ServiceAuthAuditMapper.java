package com.autox.auth.mapper;

import com.autox.auth.entity.ServiceAuthAuditEntity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 认证审计日志数据访问接口（SQL 定义位于 resources/mapper/auth/ServiceAuthAuditMapper.xml）
 */
@Mapper
public interface ServiceAuthAuditMapper extends BaseMapper<ServiceAuthAuditEntity> {

    /**
     * 写入带有 PostgreSQL JSONB 详情的认证审计日志
     */
    int insertAuditRecord(ServiceAuthAuditEntity entity);
}
