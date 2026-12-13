package com.autox.auth.mapper;

import com.autox.auth.entity.AdminEntity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 管理员数据访问接口（SQL 定义位于 resources/mapper/auth/AdminMapper.xml）
 */
@Mapper
public interface AdminMapper extends BaseMapper<AdminEntity> {

    /**
     * 按用户名精确查询管理员
     */
    AdminEntity selectByUsername(@Param("username") String username);
}
