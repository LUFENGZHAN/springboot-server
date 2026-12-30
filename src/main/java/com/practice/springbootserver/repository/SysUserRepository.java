package com.practice.springbootserver.repository;

import com.practice.springbootserver.entity.SysUser;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SysUserRepository extends JpaRepository<SysUser, String> {

    Optional<SysUser> findByUsername(String username);

    boolean existsByUsername(String username);

    boolean existsByRoleId(String roleId);

    Page<SysUser> findByUsernameContainingIgnoreCaseOrNicknameContainingIgnoreCase(
            String username, String nickname, Pageable pageable);

    List<SysUser> findByUsernameContainingIgnoreCaseOrNicknameContainingIgnoreCaseOrderByCreatedAtAsc(
            String username, String nickname);
}
