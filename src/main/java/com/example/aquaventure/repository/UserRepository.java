package com.example.aquaventure.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import com.example.aquaventure.entity.Role;
import com.example.aquaventure.entity.User;

public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    long countByRole(Role role);

    long countByRoleAndDeletedAtIsNull(Role role);

    long countByRoleAndCreatedAtAfterAndDeletedAtIsNull(Role role, java.time.Instant after);

    long countByDeletedAtIsNull();

    long countByCreatedAtBeforeAndDeletedAtIsNull(java.time.Instant before);
}
