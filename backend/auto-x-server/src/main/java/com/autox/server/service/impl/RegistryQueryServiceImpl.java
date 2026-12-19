package com.autox.server.service.impl;

import com.alibaba.cloud.nacos.NacosDiscoveryProperties;
import com.alibaba.cloud.nacos.NacosServiceManager;
import com.alibaba.nacos.api.exception.NacosException;
import com.alibaba.nacos.api.naming.NamingService;
import com.alibaba.nacos.api.naming.pojo.Instance;
import com.alibaba.nacos.api.naming.pojo.ListView;
import com.autox.common.constant.CommonConstants;
import com.autox.common.constant.NacosConstants;
import com.autox.common.enums.ErrorCodeEnum;
import com.autox.common.exception.BusinessException;
import com.autox.server.service.RegistryQueryService;
import com.autox.server.vo.RegistrySnapshotVO;
import com.autox.server.vo.RegistrySnapshotVO.InstanceInfo;
import com.autox.server.vo.RegistrySnapshotVO.ServiceInfo;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** 复用主服务的发现客户端，查询范围不接受浏览器指定。 */
@Service
@RequiredArgsConstructor
public class RegistryQueryServiceImpl implements RegistryQueryService {

    private final Optional<NacosDiscoveryProperties> discovery;
    private final Optional<NacosServiceManager> manager;

    @Override
    public RegistrySnapshotVO snapshot(int page) {
        if (discovery.isEmpty() || manager.isEmpty()) {
            throw new BusinessException(ErrorCodeEnum.SERVICE_UNAVAILABLE, "主服务未启用 Nacos 服务发现");
        }
        int size = CommonConstants.DEFAULT_PAGE_SIZE;
        if (page < CommonConstants.DEFAULT_PAGE || page > Integer.MAX_VALUE / size) {
            throw new BusinessException(ErrorCodeEnum.BAD_REQUEST, "服务列表页码无效");
        }
        String group = discovery.get().getGroup();
        try {
            NamingService client = manager.get().getNamingService();
            // 固定每页服务数，避免大分组一次刷新触发无限制的实例查询。
            ListView<String> names = client.getServicesOfServer(page, size, group);
            List<ServiceInfo> services = new ArrayList<>();
            for (String name : names.getData()) {
                services.add(readService(client, group, name));
            }
            return new RegistrySnapshotVO(discovery.get().getNamespace(), group, Instant.now(),
                    NacosConstants.XHS_WORKER_SERVICE_NAME, page, size, names.getCount(), services);
        } catch (NacosException | RuntimeException ex) {
            // 上游异常可能包含连接参数，禁止将原始信息返回浏览器。
            throw new BusinessException(ErrorCodeEnum.UPSTREAM_ERROR, "无法读取 Nacos 服务列表，请检查连接和查询权限");
        }
    }

    private ServiceInfo readService(NamingService client, String group, String name) {
        try {
            // 不订阅服务，也不使用仅返回健康实例的负载均衡视图。
            List<Instance> instances = client.getAllInstances(name, group, false);
            return new ServiceInfo(name, false, instances.stream().map(this::toInstance).toList());
        } catch (NacosException ex) {
            return new ServiceInfo(name, true, List.of());
        }
    }

    private InstanceInfo toInstance(Instance instance) {
        return new InstanceInfo(instance.getIp(), instance.getPort(), instance.getClusterName(),
                instance.isHealthy(), instance.isEnabled(), instance.isEphemeral(), instance.getWeight());
    }
}
