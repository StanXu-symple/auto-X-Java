package com.autox.server.vo;

import java.time.Instant;
import java.util.List;

/** 当前应用发现范围内的一页注册信息，不透传注册中心配置和实例元数据。 */
public record RegistrySnapshotVO(String namespace, String group, Instant queriedAt, String workerName,
                                 int page, int pageSize, int total, List<ServiceInfo> services) {

    /** 查询失败与确实未发现实例需要分别展示。 */
    public record ServiceInfo(String name, boolean queryFailed, List<InstanceInfo> instances) {
    }

    /** 仅展示定位实例和判断健康状态所需的字段。 */
    public record InstanceInfo(String ip, int port, String cluster, boolean healthy, boolean enabled,
                               boolean ephemeral, double weight) {
    }
}
