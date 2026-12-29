package com.practice.springbootserver.controller;

import com.practice.springbootserver.common.R;
import com.practice.springbootserver.dto.KickRequest;
import com.practice.springbootserver.dto.MenuVO;
import com.practice.springbootserver.dto.LoginRequest;
import com.practice.springbootserver.dto.LoginResponse;
import com.practice.springbootserver.dto.QrConfirmRequest;
import com.practice.springbootserver.dto.QrCreateVO;
import com.practice.springbootserver.dto.QrStatusVO;
import com.practice.springbootserver.dto.RefreshRequest;
import com.practice.springbootserver.dto.RegisterRequest;
import com.practice.springbootserver.dto.SessionVO;
import com.practice.springbootserver.dto.UserInfoVO;
import com.practice.springbootserver.service.AuthService;
import com.practice.springbootserver.service.OnlineSessionService;
import com.practice.springbootserver.service.QrLoginService;
import com.practice.springbootserver.service.SystemMenuService;
import cn.dev33.satoken.stp.StpUtil;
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

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final OnlineSessionService onlineSessionService;
    private final QrLoginService qrLoginService;
    private final SystemMenuService menuService;

    @PostMapping("/login")
    public R<LoginResponse> login(@RequestBody LoginRequest request, HttpServletRequest httpRequest) {
        return R.ok(authService.login(request, httpRequest));
    }

    /** 无感刷新登录态（无需登录）：用 refreshToken 换取新的登录凭证，App 发现 401 时静默调用 */
    @PostMapping("/refresh")
    public R<LoginResponse> refresh(@RequestBody RefreshRequest request, HttpServletRequest httpRequest) {
        return R.ok(authService.refresh(request == null ? null : request.refreshToken(), httpRequest));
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

    /** App 端扫码上报（需已登录）：Web 端状态变为 SCANNED，提示已扫描待确认 */
    @PostMapping("/qr/scan")
    public R<Void> qrScan(@RequestBody QrConfirmRequest request) {
        qrLoginService.scan(request == null ? null : request.ticket(), StpUtil.getLoginIdAsLong());
        return R.ok();
    }

    /** App 端确认登录（需已登录）：携带当前登录账号的 token 调用 */
    @PostMapping("/qr/confirm")
    public R<Void> qrConfirm(@RequestBody QrConfirmRequest request) {
        qrLoginService.confirm(request == null ? null : request.ticket(), StpUtil.getLoginIdAsLong());
        return R.ok();
    }

    /** App 端取消登录（需已登录）：本次扫码登录作废，Web 端提示已取消 */
    @PostMapping("/qr/cancel")
    public R<Void> qrCancel(@RequestBody QrConfirmRequest request) {
        qrLoginService.cancel(request == null ? null : request.ticket(), StpUtil.getLoginIdAsLong());
        return R.ok();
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
     * 心跳检测：Web 端 / App 定时轮询登录态。被其他设备踢下线、账号被禁用/冻结/删除、
     * 登录过期且刷新失败时，全局拦截器会在这里返回 401，调用方据此实时退出到登录页
     */
    @GetMapping("/heartbeat")
    public R<Void> heartbeat() {
        return R.ok();
    }

    /**
     * 当前账号的在线会话列表
     */
    @GetMapping("/sessions")
    public R<List<SessionVO>> sessions() {
        return R.ok(onlineSessionService.listCurrentUserSessions());
    }

    /**
     * 踢指定会话下线
     */
    @PostMapping("/sessions/kick")
    public R<Void> kick(@RequestBody KickRequest request) {
        onlineSessionService.kickout(request == null ? null : request.tokenValue());
        return R.ok();
    }
}
