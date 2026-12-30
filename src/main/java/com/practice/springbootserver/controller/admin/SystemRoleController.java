package com.practice.springbootserver.controller.admin;

import com.practice.springbootserver.common.R;
import com.practice.springbootserver.dto.PageVO;
import com.practice.springbootserver.dto.RoleOptionVO;
import com.practice.springbootserver.dto.RoleSaveRequest;
import com.practice.springbootserver.dto.RoleVO;
import com.practice.springbootserver.service.SystemRoleService;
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

import java.util.List;

/** 后台角色管理接口（权限校验在 Service 内完成）：对外路径 /api/admin/system/roles */
@RestController
@RequestMapping("/admin/system/roles")
@RequiredArgsConstructor
public class SystemRoleController {

    private final SystemRoleService roleService;

    @GetMapping
    public R<PageVO<RoleVO>> list(@RequestParam(required = false) String keyword,
                                  @RequestParam(defaultValue = "1") int page,
                                  @RequestParam(defaultValue = "10") int size,
                                  @RequestParam(defaultValue = "true") boolean paged) {
        return R.ok(roleService.list(keyword, page, size, paged));
    }

    @GetMapping("/options")
    public R<List<RoleOptionVO>> options() {
        return R.ok(roleService.options());
    }

    @PostMapping
    public R<RoleVO> create(@RequestBody RoleSaveRequest request) {
        return R.ok(roleService.create(request));
    }

    @PutMapping("/{id}")
    public R<RoleVO> update(@PathVariable String id, @RequestBody RoleSaveRequest request) {
        return R.ok(roleService.update(id, request));
    }

    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable String id) {
        roleService.delete(id);
        return R.ok();
    }
}
