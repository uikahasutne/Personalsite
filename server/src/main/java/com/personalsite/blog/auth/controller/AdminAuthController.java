package com.personalsite.blog.auth.controller;

import com.personalsite.blog.auth.domain.AdminPrincipal;
import com.personalsite.blog.auth.dto.LoginRequest;
import com.personalsite.blog.auth.dto.LoginResponse;
import com.personalsite.blog.auth.dto.MeResponse;
import com.personalsite.blog.auth.service.AdminAuthService;
import com.personalsite.blog.common.error.ApiException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/auth")
@Tag(name = "管理员认证", description = "管理员登录、会话查询与注销")
public class AdminAuthController {

    private final AdminAuthService authService;

    public AdminAuthController(AdminAuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    @Operation(summary = "管理员登录", description = "校验用户名与密码，返回 15 分钟有效的 HS256 Bearer 令牌")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    @GetMapping("/me")
    @Operation(summary = "当前管理员信息", description = "需要 Authorization: Bearer 令牌")
    @SecurityRequirement(name = "bearerAuth")
    public MeResponse me(@AuthenticationPrincipal AdminPrincipal principal) {
        if (principal == null) {
            throw ApiException.unauthorized();
        }
        return new MeResponse(principal.username(), principal.role());
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "注销", description = "递增账号令牌版本，立即撤销该账号全部会话")
    @SecurityRequirement(name = "bearerAuth")
    public void logout(@AuthenticationPrincipal AdminPrincipal principal) {
        authService.logout(principal);
    }
}
