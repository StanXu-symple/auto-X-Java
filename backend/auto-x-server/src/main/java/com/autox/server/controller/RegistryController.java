package com.autox.server.controller;

import com.autox.common.constant.ApiPathConstants;
import com.autox.common.constant.CommonConstants;
import com.autox.server.service.RegistryQueryService;
import com.autox.server.vo.RegistrySnapshotVO;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 管理员只读注册中心，不提供通用代理或写入接口。 */
@RestController
@RequiredArgsConstructor
public class RegistryController {

    private final RegistryQueryService registryQueryService;

    @GetMapping(ApiPathConstants.API_V1_PREFIX + "/registry/services")
    public ResponseEntity<RegistrySnapshotVO> services(@RequestParam(defaultValue = "" + CommonConstants.DEFAULT_PAGE) int page) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(registryQueryService.snapshot(page));
    }
}
