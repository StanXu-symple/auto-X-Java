package com.autox.auth.mapper;

import com.autox.auth.entity.ServiceAuthSessionEntity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

/**
 * 认证会话数据访问接口（SQL 定义位于 resources/mapper/auth/ServiceAuthSessionMapper.xml）
 */
@Mapper
public interface ServiceAuthSessionMapper extends BaseMapper<ServiceAuthSessionEntity> {

    /**
     * 查询指定管理员当前尚未吊销的所有会话
     */
    List<ServiceAuthSessionEntity> selectActiveByAdminId(@Param("adminId") Integer adminId,
                                                         @Param("now") Instant now);

    /**
     * 批量吊销指定管理员的所有活跃会话
     */
    int revokeAllByAdminId(@Param("adminId") Integer adminId,
                           @Param("revokedAt") Instant revokedAt,
                           @Param("reason") String reason);
}
