package com.practice.springbootserver.repository;

import com.practice.springbootserver.entity.SysRoleMenu;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SysRoleMenuRepository extends JpaRepository<SysRoleMenu, Long> {

    List<SysRoleMenu> findByRoleId(Long roleId);

    void deleteByRoleId(Long roleId);

    void deleteByMenuId(Long menuId);

    boolean existsByMenuId(Long menuId);

    boolean existsByRoleId(Long roleId);
}
