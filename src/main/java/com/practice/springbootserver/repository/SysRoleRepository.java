package com.practice.springbootserver.repository;

import com.practice.springbootserver.entity.SysRole;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface SysRoleRepository extends JpaRepository<SysRole, String> {

    Optional<SysRole> findByCode(String code);

    boolean existsByCode(String code);

    Page<SysRole> findByCodeContainingIgnoreCaseOrNameContainingIgnoreCaseOrDescriptionContainingIgnoreCase(
            String code, String name, String description, Pageable pageable);
}
