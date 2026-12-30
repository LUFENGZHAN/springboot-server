package com.practice.springbootserver.controller.admin;

import com.practice.springbootserver.common.R;
import com.practice.springbootserver.dto.MenuExportVO;
import com.practice.springbootserver.dto.MenuImportRequest;
import com.practice.springbootserver.dto.MenuImportResultVO;
import com.practice.springbootserver.dto.MenuRowVO;
import com.practice.springbootserver.dto.MenuSaveRequest;
import com.practice.springbootserver.dto.MenuVO;
import com.practice.springbootserver.dto.PageVO;
import com.practice.springbootserver.service.SystemMenuService;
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

/** 后台菜单管理接口（权限校验在 Service 内完成）：对外路径 /api/admin/system/menus */
@RestController
@RequestMapping("/admin/system/menus")
@RequiredArgsConstructor
public class SystemMenuController {

    private final SystemMenuService menuService;

    /** 完整菜单树：角色授权、菜单表单上级选择与导出使用 */
    @GetMapping
    public R<List<MenuVO>> tree() {
        return R.ok(menuService.tree());
    }

    /** 菜单管理分页列表（flat 行，支持关键词搜索，paged=false 返回全部匹配项） */
    @GetMapping("/list")
    public R<PageVO<MenuRowVO>> list(@RequestParam(required = false) String keyword,
                                     @RequestParam(defaultValue = "1") int page,
                                     @RequestParam(defaultValue = "10") int size,
                                     @RequestParam(defaultValue = "true") boolean paged) {
        return R.ok(menuService.list(keyword, page, size, paged));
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
