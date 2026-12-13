package com.autox.qq.mapper;

import com.autox.qq.entity.QqMessageTemplateEntity;
import com.autox.qq.entity.QqPlaceholderEntity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * QQ 占位符 Mapper 接口（SQL 定义位于 resources/mapper/qq/QqPlaceholderMapper.xml）
 */
@Mapper
public interface QqPlaceholderMapper extends BaseMapper<QqPlaceholderEntity> {

    int insertIgnoreConflict(QqPlaceholderEntity entity);
}
