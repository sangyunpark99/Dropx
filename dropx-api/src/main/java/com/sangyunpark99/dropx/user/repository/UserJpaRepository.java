package com.sangyunpark99.dropx.user.repository;

import com.sangyunpark99.dropx.user.domain.User;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserJpaRepository extends JpaRepository<User, Long> {
}
