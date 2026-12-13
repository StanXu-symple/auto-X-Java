package com.autox.auth.controller;

import com.autox.auth.dto.ChangePasswordRequestDTO;
import com.autox.auth.dto.LoginRequestDTO;
import com.autox.auth.service.AuthService;
import com.autox.auth.vo.AuthUserVO;
import com.autox.auth.vo.LoginResponseVO;
import com.autox.common.components.AdminContextComponent;
import com.autox.common.constant.ApiPathConstants;
import com.autox.common.dto.AdminPrincipal;
import com.autox.common.vo.MessageVO;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理员登录认证与会话安全控制器
 */
@RestController
@RequestMapping(ApiPathConstants.API_V1_PREFIX + "/auth")
public class AuthController {

    private final AuthService authService;
    private final AdminContextComponent adminContextComponent;

    public AuthController(AuthService authService,
                          AdminContextComponent adminContextComponent) {
        this.authService = authService;
        this.adminContextComponent = adminContextComponent;
    }

    @PostMapping("/login")
    public LoginResponseVO login(@Valid @RequestBody LoginRequestDTO request,
                                 HttpServletRequest servletRequest) {
        return authService.login(request, servletRequest.getRemoteAddr());
    }

    @GetMapping("/me")
    public AuthUserVO currentUser() {
        AdminPrincipal principal = adminContextComponent.getRequiredAdmin();
        return authService.getCurrentUser(principal);
    }

    @PatchMapping("/password")
    public MessageVO changePassword(@Valid @RequestBody ChangePasswordRequestDTO request,
                                    HttpServletRequest servletRequest) {
        AdminPrincipal principal = adminContextComponent.getRequiredAdmin();
        authService.changePassword(principal, request, servletRequest.getRemoteAddr());
        return MessageVO.of("密码已更新，请使用新密码重新登录");
    }

    @PostMapping("/logout")
    public MessageVO logout(HttpServletRequest servletRequest) {
        AdminPrincipal principal = adminContextComponent.getRequiredAdmin();
        authService.logout(principal, servletRequest.getRemoteAddr());
        return MessageVO.of("已安全退出登录");
    }
}
