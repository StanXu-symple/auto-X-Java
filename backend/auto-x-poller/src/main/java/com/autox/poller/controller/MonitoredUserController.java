package com.autox.poller.controller;

import com.autox.common.constant.ApiPathConstants;
import com.autox.common.vo.MessageVO;
import com.autox.common.vo.PaginatedVO;
import com.autox.poller.dto.MonitoredUserCreateDTO;
import com.autox.poller.dto.MonitoredUserUpdateDTO;
import com.autox.poller.service.MonitoredUserService;
import com.autox.poller.vo.MonitoredUserVO;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Auto-X 监听账号生命周期管理控制器
 */
@RestController
@RequestMapping({
        ApiPathConstants.API_V1_PREFIX + "/monitored-users",
        ApiPathConstants.API_V1_PREFIX + "/accounts"
})
public class MonitoredUserController {

    private final MonitoredUserService monitoredUserService;

    public MonitoredUserController(MonitoredUserService monitoredUserService) {
        this.monitoredUserService = monitoredUserService;
    }

    @GetMapping
    public PaginatedVO<MonitoredUserVO> queryPage(
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "15") int pageSize,
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "is_active", required = false) Boolean isActive,
            @RequestParam(name = "archived", required = false) Boolean archived) {
        return monitoredUserService.listUsers(page, pageSize, search, isActive, archived);
    }

    @GetMapping("/{id}")
    public MonitoredUserVO queryDetail(@PathVariable("id") Integer id) {
        return monitoredUserService.getUserById(id);
    }

    @PostMapping
    public MonitoredUserVO registerAccount(@Valid @RequestBody MonitoredUserCreateDTO body) {
        return monitoredUserService.createUser(body);
    }

    @PatchMapping("/{id}")
    public MonitoredUserVO modifyAccount(@PathVariable("id") Integer id,
                                         @RequestBody MonitoredUserUpdateDTO body) {
        return monitoredUserService.updateUser(id, body);
    }

    @PostMapping("/{id}/pause")
    public MonitoredUserVO pauseAccount(@PathVariable("id") Integer id) {
        return monitoredUserService.pauseUser(id);
    }

    @PostMapping("/{id}/resume")
    public MonitoredUserVO resumeAccount(@PathVariable("id") Integer id) {
        return monitoredUserService.resumeUser(id);
    }

    @PostMapping("/{id}/poll")
    public Map<String, Object> triggerNow(@PathVariable("id") Integer id) {
        return monitoredUserService.triggerImmediatePoll(id);
    }

    @DeleteMapping("/{id}")
    public MessageVO removeOrArchive(@PathVariable("id") Integer id) {
        return MessageVO.of(monitoredUserService.deleteOrArchiveUser(id));
    }
}
