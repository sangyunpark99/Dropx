package com.sangyunpark99.dropx.user.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Getter
@Entity
@NoArgsConstructor
@Table(name = "users")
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
