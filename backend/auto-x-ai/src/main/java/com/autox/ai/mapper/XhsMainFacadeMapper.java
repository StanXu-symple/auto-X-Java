package com.autox.ai.mapper;

import com.autox.ai.entity.XhsMainEntities;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;

/**
 * 主服务侧小红书凭据与浏览器权威任务结果读取 Mapper 接口（SQL 定义位于 resources/mapper/article/XhsMainFacadeMapper.xml）
 */
@Mapper
public interface XhsMainFacadeMapper extends BaseMapper<XhsMainEntities.CredentialEntity> {

    int upsertXhsCredential(XhsMainEntities.CredentialEntity entity);

    XhsMainEntities.BrowserJobReadEntity selectBrowserJobResult(@Param("namespace") String namespace,
                                                                @Param("jobId") String jobId);

    int markCallbackDelivered(@Param("namespace") String namespace,
                              @Param("jobId") String jobId,
                              @Param("now") Instant now);
}
