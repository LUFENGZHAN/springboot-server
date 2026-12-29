package com.practice.springbootserver.repository;

import com.practice.springbootserver.entity.SysMenu;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SysMenuRepository extends JpaRepository<SysMenu, Long> {

    Optional<SysMenu> findByName(String name);

    boolean existsByName(String name);

    boolean existsByParentId(Long parentId);

    List<SysMenu> findByParentIdOrderBySortAscIdAsc(Long parentId);

    List<SysMenu> findAllByOrderBySortAscIdAsc();
}
