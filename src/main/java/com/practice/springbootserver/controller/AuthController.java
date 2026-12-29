package com.practice.springbootserver.controller;

import com.practice.springbootserver.common.R;
import com.practice.springbootserver.dto.KickRequest;
import com.practice.springbootserver.dto.LoginRequest;
import com.practice.springbootserver.dto.LoginResponse;
import com.practice.springbootserver.dto.SessionVO;
import com.practice.springbootserver.dto.UserInfoVO;
import com.practice.springbootserver.service.AuthService;
import com.practice.springbootserver.service.OnlineSessionService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final OnlineSessionService onlineSessionService;

    @PostMapping("/login")
    public R<LoginResponse> login(@RequestBody LoginRequest request, HttpServletRequest httpRequest) {
        return R.ok(authService.login(request, httpRequest));
    }

    @GetMapping("/profile")
    public R<UserInfoVO> profile() {
        return R.ok(authService.profile());
    }

    @PostMapping("/logout")
    public R<Void> logout() {
        authService.logout();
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
