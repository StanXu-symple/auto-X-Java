package com.autox.server.service;

import com.autox.server.vo.RegistrySnapshotVO;

/** 注册中心只读查询服务。 */
public interface RegistryQueryService {

    /** 分页查询当前命名空间和服务分组内的服务及实例。 */
    RegistrySnapshotVO snapshot(int page);
}
