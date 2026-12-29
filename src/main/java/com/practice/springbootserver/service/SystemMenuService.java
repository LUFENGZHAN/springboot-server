package com.practice.springbootserver.service;

import cn.dev33.satoken.stp.StpUtil;
import com.practice.springbootserver.common.BusinessException;
import com.practice.springbootserver.dto.MenuSaveRequest;
import com.practice.springbootserver.dto.MenuVO;
import com.practice.springbootserver.entity.SysMenu;
import com.practice.springbootserver.repository.SysMenuRepository;
import com.practice.springbootserver.repository.SysRoleMenuRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 菜单管理（需 system:menu 权限）；角色分配权限时也需要读取菜单树（system:role）
 */
@Service
@RequiredArgsConstructor
public class SystemMenuService {

    private final SysMenuRepository menuRepository;
    private final SysRoleMenuRepository roleMenuRepository;

    @Transactional(readOnly = true)
    public List<MenuVO> tree() {
        StpUtil.checkPermissionOr("system:menu", "system:role");
        List<SysMenu> all = menuRepository.findAllByOrderBySortAscIdAsc();
        Map<Long, List<SysMenu>> byParent = all.stream()
                .filter(menu -> menu.getParentId() != null)
                .collect(Collectors.groupingBy(SysMenu::getParentId));
        return all.stream()
                .filter(menu -> menu.getParentId() == null)
                .map(menu -> build(menu, byParent))
                .toList();
    }

    @Transactional
    public MenuVO create(MenuSaveRequest request) {
        StpUtil.checkPermission("system:menu");
        SysMenu menu = new SysMenu();
        apply(menu, request, true);
        menuRepository.save(menu);
        return MenuVO.from(menu, List.of());
    }

    @Transactional
    public MenuVO update(Long id, MenuSaveRequest request) {
        StpUtil.checkPermission("system:menu");
        SysMenu menu = menuRepository.findById(id).orElseThrow(() -> new BusinessException("菜单不存在"));
        apply(menu, request, false);
        menuRepository.save(menu);
        return MenuVO.from(menu, List.of());
    }

    @Transactional
    public void delete(Long id) {
        StpUtil.checkPermission("system:menu");
        SysMenu menu = menuRepository.findById(id).orElseThrow(() -> new BusinessException("菜单不存在"));
        if (menuRepository.existsByParentId(id)) {
            throw new BusinessException("请先删除该菜单下的子菜单");
        }
        roleMenuRepository.deleteByMenuId(id);
        roleMenuRepository.flush();
        menuRepository.delete(menu);
    }

    private void apply(SysMenu menu, MenuSaveRequest request, boolean creating) {
        if (request == null) {
            throw new BusinessException("参数不能为空");
        }
        String title = request.title() == null ? "" : request.title().trim();
        if (title.isEmpty() || title.length() > 64) {
            throw new BusinessException("菜单名称不能为空且不超过 64 个字符");
        }
        String name = request.name() == null ? "" : request.name().trim();
        if (!name.matches("^[a-zA-Z][a-zA-Z0-9_-]{1,63}$")) {
            throw new BusinessException("路由名称需为 2-64 位字母开头，可包含字母、数字、下划线、横线");
        }
        menuRepository.findByName(name)
                .filter(existing -> creating || !existing.getId().equals(menu.getId()))
                .ifPresent(existing -> {
                    throw new BusinessException("路由名称已存在");
                });

        String path = request.path() == null ? "" : request.path().trim();
        if (!path.isEmpty() && !path.startsWith("/")) {
            throw new BusinessException("访问路径需以 / 开头");
        }

        Long parentId = request.parentId();
        if (parentId != null) {
            if (!creating && parentId.equals(menu.getId())) {
                throw new BusinessException("上级菜单不能选择自身");
            }
            SysMenu parent = menuRepository.findById(parentId)
                    .orElseThrow(() -> new BusinessException("上级菜单不存在"));
            // 防止把父级移到自己的子孙菜单下形成环
            int depth = 0;
            while (parent != null && depth++ < 64) {
                if (!creating && parent.getId().equals(menu.getId())) {
                    throw new BusinessException("上级菜单不能选择自己的子菜单");
                }
                parent = parent.getParentId() == null ? null : menuRepository.findById(parent.getParentId()).orElse(null);
            }
        }

        menu.setParentId(parentId);
        menu.setTitle(title);
        menu.setName(name);
        menu.setPath(path.isEmpty() ? null : path);
        menu.setIcon(trimToNull(request.icon()));
        menu.setPermission(trimToNull(request.permission()));
        menu.setSort(request.sort() == null ? 0 : request.sort());
        menu.setStatus(request.status() != null && Integer.valueOf(0).equals(request.status()) ? 0 : 1);
    }

    private MenuVO build(SysMenu menu, Map<Long, List<SysMenu>> byParent) {
        List<MenuVO> children = byParent.getOrDefault(menu.getId(), List.of()).stream()
                .map(child -> build(child, byParent))
                .toList();
        return MenuVO.from(menu, children);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
