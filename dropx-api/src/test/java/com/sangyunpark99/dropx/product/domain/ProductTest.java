package com.sangyunpark99.dropx.product.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.*;

class ProductTest {

    private static final String NAME = "한정판 굿즈";
    private static final String DESC = "설명";
    private static final int PRICE = 10_000;

    @Test
    void 정상_입력이면_생성된다() {
        Product product = new Product(NAME, DESC, 10, PRICE);

        assertThat(product.getName()).isEqualTo(NAME);
        assertThat(product.getStock()).isEqualTo(10);
        assertThat(product.getPrice()).isEqualTo(PRICE);
        assertThat(product.getCreatedAt()).isNotNull();
    }

    @Test
    void 재고가_1이상이면_생성된다() {
        assertThatCode(() -> new Product(NAME, DESC, 1, PRICE))
                .doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(ints = {0,-1, -100, Integer.MIN_VALUE})
    void 재고가_음수_혹은_0이면_예외(int stock) {
        assertThatThrownBy(() -> new Product(NAME, DESC, stock, PRICE))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("올바른 재고를 입력해주세요.");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "   "})
    void 이름이_비어있으면_예외(String name) {
        assertThatThrownBy(() -> new Product(name, DESC, 10, PRICE))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("올바른 이름을 입력해주세요.");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "   "})
    void 설명이_비어있으면_예외(String description) {
        assertThatThrownBy(() -> new Product(NAME, description, 10, PRICE))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("올바른 설명란을 입력해주세요.");
    }

    @Test
    void 설명이_100자면_생성된다() {
        assertThatCode(() -> new Product(NAME, "a".repeat(100), 10, PRICE))
                .doesNotThrowAnyException();
    }

    @Test
    void 설명이_101자면_예외() {
        assertThatThrownBy(() -> new Product(NAME, "a".repeat(101), 10, PRICE))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("설명란은 100글자 이하여야 합니다.");
    }

    @Test
    void 가격이_1이상이면_생성된다() {
        assertThatCode(() -> new Product(NAME, DESC, 10, 1))
                .doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, -100, Integer.MIN_VALUE})
    void 가격이_음수_혹은_0이면_예외(int price) {
        assertThatThrownBy(() -> new Product(NAME, DESC, 10, price))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("올바른 가격을 입력해주세요.");
    }
}
