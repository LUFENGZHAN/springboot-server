package com.practice.springbootserver.repository;

import com.practice.springbootserver.entity.SysRoleMenu;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SysRoleMenuRepository extends JpaRepository<SysRoleMenu, String> {

    List<SysRoleMenu> findByRoleId(String roleId);

    void deleteByRoleId(String roleId);

    void deleteByMenuId(String menuId);

    boolean existsByMenuId(String menuId);

    boolean existsByRoleId(String roleId);
}
