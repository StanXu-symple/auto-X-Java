package com.autox.server;

import com.alibaba.cloud.nacos.NacosDiscoveryProperties;
import com.alibaba.cloud.nacos.NacosServiceManager;
import com.alibaba.nacos.api.exception.NacosException;
import com.alibaba.nacos.api.naming.NamingService;
import com.alibaba.nacos.api.naming.pojo.Instance;
import com.alibaba.nacos.api.naming.pojo.ListView;
import com.autox.common.config.JacksonGlobalConfig;
import com.autox.common.constant.CommonConstants;
import com.autox.common.exception.BusinessException;
import com.autox.common.exception.GlobalExceptionHandler;
import com.autox.server.controller.RegistryController;
import com.autox.server.service.impl.RegistryQueryServiceImpl;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 验证注册中心查询范围、数据脱敏与只读边界。 */
class RegistryQueryTest {
    private final NamingService client = mock(NamingService.class);
    private final NacosServiceManager manager = mock(NacosServiceManager.class);
    private final NacosDiscoveryProperties properties = new NacosDiscoveryProperties();
    private final RegistryQueryServiceImpl service = new RegistryQueryServiceImpl(Optional.of(properties), Optional.of(manager));

    @Test
    void readsOnlyConfiguredGroupWithoutSubscriptions() throws Exception {
        properties.setGroup("test-group");
        properties.setNamespace("test-space");
        when(manager.getNamingService()).thenReturn(client);
        ListView<String> names = new ListView<>();
        names.setData(List.of("one", "empty", "failed"));
        names.setCount(3);
        when(client.getServicesOfServer(1, CommonConstants.DEFAULT_PAGE_SIZE, "test-group")).thenReturn(names);
        Instance instance = new Instance();
        instance.setHealthy(false);
        instance.setEnabled(false);
        instance.setIp("127.0.0.1");
        instance.addMetadata("token", "private-value");
        when(client.getAllInstances("one", "test-group", false)).thenReturn(List.of(instance));
        when(client.getAllInstances("empty", "test-group", false)).thenReturn(List.of());
        when(client.getAllInstances("failed", "test-group", false)).thenThrow(new NacosException(403, "private-value"));
        var result = service.snapshot(1);
        assertEquals("test-space", result.namespace());
        assertFalse(result.services().get(0).instances().get(0).healthy());
        assertFalse(result.services().get(0).instances().get(0).enabled());
        assertFalse(result.services().get(1).queryFailed());
        assertTrue(result.services().get(2).queryFailed());
        String json = JacksonGlobalConfig.createSnakeCaseUtcMapper().writeValueAsString(result);
        assertFalse(json.contains("private-value"));
        assertTrue(json.contains("query_failed"));
        verify(client).getServicesOfServer(1, CommonConstants.DEFAULT_PAGE_SIZE, "test-group");
        verify(client, times(3)).getAllInstances(anyString(), eq("test-group"), eq(false));
        verifyNoMoreInteractions(client);
    }

    @Test
    void rejectsWritesWithoutContactingNacos() throws Exception {
        var mvc = MockMvcBuilders.standaloneSetup(new RegistryController(service))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
        String url = "/api/v1/registry/services";
        for (var request : List.of(post(url), put(url), patch(url), delete(url))) {
            mvc.perform(request).andExpect(status().isMethodNotAllowed());
        }
        verifyNoInteractions(manager);
    }

    @Test
    void disabledAndFailedDiscoveryDoNotMasqueradeAsEmptyResults() {
        var disabled = new RegistryQueryServiceImpl(Optional.empty(), Optional.empty());
        assertThrows(BusinessException.class, () -> disabled.snapshot(1));
        assertThrows(BusinessException.class, () -> service.snapshot(0));
        when(manager.getNamingService()).thenThrow(new IllegalStateException("private-value"));
        assertFalse(assertThrows(BusinessException.class, () -> service.snapshot(1)).getMessage().contains("private-value"));
    }
}
