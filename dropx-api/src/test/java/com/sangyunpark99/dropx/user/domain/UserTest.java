package com.sangyunpark99.dropx.user.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class UserTest {

    @Test
    void 정상적인_이름이면_User객체가_생성된다() {
        String username = "정상적인 이름";
        User user = new User(username);
        assertThat(user.getUsername()).isEqualTo(username);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " ", "     "})
    void 빈_이름이면_예외가_발생한다(String username) {
        assertThatThrownBy(() -> new User(username))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("올바르지 않은 사용자 이름입니다.");
    }
}
