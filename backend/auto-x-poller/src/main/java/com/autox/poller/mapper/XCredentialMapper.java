package com.autox.poller.mapper;

import com.autox.poller.entity.XCredentialEntity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * X 数据源凭据 Mapper 接口（SQL 定义位于 resources/mapper/monitor/XCredentialMapper.xml）
 */
@Mapper
public interface XCredentialMapper extends BaseMapper<XCredentialEntity> {

    /**
     * 幂等保存或更新指定主键的凭据并递增版本号
     */
    int upsertCredential(XCredentialEntity entity);
}
