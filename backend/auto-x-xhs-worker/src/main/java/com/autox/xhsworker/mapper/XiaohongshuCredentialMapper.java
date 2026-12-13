package com.autox.xhsworker.mapper;

import com.autox.xhsworker.entity.XiaohongshuCredentialEntity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;

/**
 * 小红书管理员登录凭据数据访问接口（对应表：xiaohongshu_credentials）
 */
public interface XiaohongshuCredentialMapper extends BaseMapper<XiaohongshuCredentialEntity> {

    /**
     * 按管理员主键 ID 查询加密的小红书 Cookie 凭据
     *
     * @param adminId 管理员 ID
     * @return 小红书凭据实体（未配置时返回 null）
     */
    XiaohongshuCredentialEntity selectByAdminId(@Param("adminId") Integer adminId);

    /**
     * 幂等新增或更新指定管理员的小红书加密凭据并维护版本号
     *
     * @param entity 凭据实体
     * @return 受影响行数
     */
    int upsertCredential(XiaohongshuCredentialEntity entity);

    /**
     * PostgreSQL 数据库连通性探针查询
     *
     * @return 固定整数 1
     */
    Integer pingDatabase();
}
