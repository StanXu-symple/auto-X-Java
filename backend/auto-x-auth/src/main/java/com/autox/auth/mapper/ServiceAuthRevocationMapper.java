package com.autox.auth.mapper;

import com.autox.auth.entity.ServiceAuthRevocationEntity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 令牌吊销记录数据访问接口（SQL 定义位于 resources/mapper/auth/ServiceAuthRevocationMapper.xml）
 */
@Mapper
public interface ServiceAuthRevocationMapper extends BaseMapper<ServiceAuthRevocationEntity> {

    /**
     * 幂等插入吊销记录
     */
    int insertIgnoreConflict(ServiceAuthRevocationEntity entity);

    /**
     * 判断指定 JTI 是否已被显式吊销
     */
    boolean existsByJti(@Param("jti") String jti);
}
