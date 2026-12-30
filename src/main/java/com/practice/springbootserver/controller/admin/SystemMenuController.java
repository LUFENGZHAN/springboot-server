package com.practice.springbootserver.controller.admin;

import com.practice.springbootserver.common.R;
import com.practice.springbootserver.dto.MenuExportVO;
import com.practice.springbootserver.dto.MenuImportRequest;
import com.practice.springbootserver.dto.MenuImportResultVO;
import com.practice.springbootserver.dto.MenuSaveRequest;
import com.practice.springbootserver.dto.MenuVO;
import com.practice.springbootserver.service.SystemMenuService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 后台菜单管理接口（权限校验在 Service 内完成）：对外路径 /api/admin/system/menus */
@RestController
@RequestMapping("/admin/system/menus")
@RequiredArgsConstructor
public class SystemMenuController {

    private final SystemMenuService menuService;

    @GetMapping
    public R<List<MenuVO>> tree() {
        return R.ok(menuService.tree());
    }

    @PostMapping
    public R<MenuVO> create(@RequestBody MenuSaveRequest request) {
        return R.ok(menuService.create(request));
    }

    @GetMapping("/export")
    public R<MenuExportVO> exportMenus() {
        return R.ok(menuService.exportMenus());
    }

    @PostMapping("/import")
    public R<MenuImportResultVO> importMenus(@RequestBody MenuImportRequest request) {
        return R.ok(menuService.importMenus(request));
    }

    @PutMapping("/{id}")
    public R<MenuVO> update(@PathVariable String id, @RequestBody MenuSaveRequest request) {
        return R.ok(menuService.update(id, request));
    }

    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable String id) {
        menuService.delete(id);
        return R.ok();
    }
}
