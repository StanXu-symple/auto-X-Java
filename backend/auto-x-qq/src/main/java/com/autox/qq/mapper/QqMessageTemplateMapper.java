package com.autox.qq.mapper;

import com.autox.qq.entity.QqMessageTemplateEntity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * QQ 消息模板 Mapper 接口（SQL 定义位于 resources/mapper/qq/QqMessageTemplateMapper.xml）
 */
@Mapper
public interface QqMessageTemplateMapper extends BaseMapper<QqMessageTemplateEntity> {

    int insertTemplateWithJson(QqMessageTemplateEntity entity);

    int updateTemplateWithJson(QqMessageTemplateEntity entity);
}
