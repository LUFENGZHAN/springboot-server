package com.practice.springbootserver.controller.admin;

import com.practice.springbootserver.common.R;
import com.practice.springbootserver.dto.KickRequest;
import com.practice.springbootserver.dto.LoginRequest;
import com.practice.springbootserver.dto.LoginResponse;
import com.practice.springbootserver.dto.MenuVO;
import com.practice.springbootserver.dto.QrCreateVO;
import com.practice.springbootserver.dto.QrStatusVO;
import com.practice.springbootserver.dto.RegisterRequest;
import com.practice.springbootserver.dto.SessionVO;
import com.practice.springbootserver.dto.UserInfoVO;
import com.practice.springbootserver.service.AuthService;
import com.practice.springbootserver.service.OnlineSessionService;
import com.practice.springbootserver.service.QrLoginService;
import com.practice.springbootserver.service.SystemMenuService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 后台管理端（practice-web）认证与会话接口。
 * 对外统一前缀 /api/admin/auth（经 Nginx 转发去掉 /api 后为 /admin/auth）
 */
@RestController
@RequestMapping("/admin/auth")
@RequiredArgsConstructor
public class AdminAuthController {

    private final AuthService authService;
    private final OnlineSessionService onlineSessionService;
    private final QrLoginService qrLoginService;
    private final SystemMenuService menuService;

    @PostMapping("/login")
    public R<LoginResponse> login(@RequestBody LoginRequest request, HttpServletRequest httpRequest) {
        return R.ok(authService.login(request, httpRequest));
    }

    /** 自助注册（无需登录） */
    @PostMapping("/register")
    public R<UserInfoVO> register(@RequestBody RegisterRequest request) {
        return R.ok(authService.register(request));
    }

    /** 生成扫码登录二维码（无需登录） */
    @PostMapping("/qr/create")
    public R<QrCreateVO> qrCreate() {
        return R.ok(qrLoginService.create());
    }

    /** Web 端轮询二维码状态（无需登录），确认后一次性返回登录 token */
    @GetMapping("/qr/status")
    public R<QrStatusVO> qrStatus(@RequestParam(required = false) String ticket, HttpServletRequest httpRequest) {
        return R.ok(qrLoginService.status(ticket, httpRequest));
    }

    @GetMapping("/profile")
    public R<UserInfoVO> profile() {
        return R.ok(authService.profile());
    }

    /** 当前登录用户可见的菜单树（按 sort 升序）：远程路由模式下前端据此对页面路由排序 */
    @GetMapping("/menus")
    public R<List<MenuVO>> menus() {
        return R.ok(menuService.currentUserTree());
    }

    /** 上传并更新当前登录用户头像（需登录）：multipart/form-data，字段名 file，仅支持图片且不超过 5MB */
    @PostMapping("/profile/avatar")
    public R<UserInfoVO> uploadAvatar(@RequestParam("file") MultipartFile file) {
        return R.ok(authService.updateAvatar(file));
    }

    @PostMapping("/logout")
    public R<Void> logout() {
        authService.logout();
        return R.ok();
    }

    /**
     * 心跳检测：Web 端定时轮询登录态。被其他设备踢下线、账号被禁用/冻结/删除、
     * 登录过期时，全局拦截器会在这里返回 401，调用方据此实时退出到登录页
     */
    @GetMapping("/heartbeat")
    public R<Void> heartbeat() {
        return R.ok();
    }

    /** 当前账号的在线会话列表 */
    @GetMapping("/sessions")
    public R<List<SessionVO>> sessions() {
        return R.ok(onlineSessionService.listCurrentUserSessions());
    }

    /** 踢指定会话下线 */
    @PostMapping("/sessions/kick")
    public R<Void> kick(@RequestBody KickRequest request) {
        onlineSessionService.kickout(request == null ? null : request.tokenValue());
        return R.ok();
    }
}
