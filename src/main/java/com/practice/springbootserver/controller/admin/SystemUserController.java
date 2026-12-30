package com.practice.springbootserver.controller.admin;

import com.practice.springbootserver.common.R;
import com.practice.springbootserver.dto.PageVO;
import com.practice.springbootserver.dto.PasswordResetRequest;
import com.practice.springbootserver.dto.UserRowVO;
import com.practice.springbootserver.dto.UserSaveRequest;
import com.practice.springbootserver.service.SystemUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 后台用户管理接口（权限校验在 Service 内完成）：对外路径 /api/admin/system/users */
@RestController
@RequestMapping("/admin/system/users")
@RequiredArgsConstructor
public class SystemUserController {

    private final SystemUserService userService;

    @GetMapping
    public R<PageVO<UserRowVO>> list(@RequestParam(required = false) String keyword,
                                     @RequestParam(defaultValue = "1") int page,
                                     @RequestParam(defaultValue = "10") int size,
                                     @RequestParam(defaultValue = "true") boolean paged) {
        return R.ok(userService.list(keyword, page, size, paged));
    }

    @PostMapping
    public R<UserRowVO> create(@RequestBody UserSaveRequest request) {
        return R.ok(userService.create(request));
    }

    @PutMapping("/{id}")
    public R<UserRowVO> update(@PathVariable String id, @RequestBody UserSaveRequest request) {
        return R.ok(userService.update(id, request));
    }

    @PutMapping("/{id}/password")
    public R<Void> resetPassword(@PathVariable String id, @RequestBody PasswordResetRequest request) {
        userService.resetPassword(id, request);
        return R.ok();
    }

    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable String id) {
        userService.delete(id);
        return R.ok();
    }
}
