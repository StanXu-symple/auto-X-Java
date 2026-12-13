package com.autox.poller.mapper;

import com.autox.poller.entity.AppSettingEntity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 全局系统键值设置 Mapper 接口（SQL 定义位于 resources/mapper/system/AppSettingMapper.xml）
 */
@Mapper
public interface AppSettingMapper extends BaseMapper<AppSettingEntity> {

    /**
     * PostgreSQL JSONB 幂等 Upsert 配置键值
     */
    int upsertSetting(AppSettingEntity entity);

    /**
     * 仅在键不存在时插入（用于一次性种子标记）
     */
    int insertIfAbsent(AppSettingEntity entity);
}
