package com.autox.qq.mapper;

import com.autox.qq.entity.QqBotAccountEntity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * QQ 机器人账号 Mapper 接口（SQL 定义位于 resources/mapper/qq/QqBotAccountMapper.xml）
 */
@Mapper
public interface QqBotAccountMapper extends BaseMapper<QqBotAccountEntity> {

    QqBotAccountEntity selectByAppId(@Param("appId") String appId);
}
