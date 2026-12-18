package com.sangyunpark99.dropx.user.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Getter
@Entity
@NoArgsConstructor
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String username;

    private LocalDateTime createdAt;

    public User(String username) {
        checkUsername(username);

        this.username = username;
        this.createdAt = LocalDateTime.now();
    }

    private void checkUsername(String username) {
        if(username == null || username.isBlank()) {
            throw new IllegalArgumentException("올바르지 않은 사용자 이름입니다.");
        }
    }
}
