package com.sangyunpark99.dropx.order.controller.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.util.List;

public record OrderCreateRequest(
        @NotNull
        Long userId,

        @NotEmpty
        List<@NotNull @Valid Item> items
) {

    public record Item(
            @NotNull
            Long productId,

            @Positive
            int quantity
    ){}
}