package com.sangyunpark99.dropx.order.controller;

import com.sangyunpark99.dropx.auth.LoginUser;
import com.sangyunpark99.dropx.order.controller.dto.OrderCreateRequest;
import com.sangyunpark99.dropx.order.service.OrderService;
import com.sangyunpark99.dropx.payment.facade.PaymentFacade;
import com.sangyunpark99.dropx.payment.service.PaymentResult;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;
    private final PaymentFacade paymentFacade;

    @PostMapping
    public ResponseEntity<Long> createOrder(@Valid @RequestBody OrderCreateRequest request) {
        return ResponseEntity.ok(orderService.createOrder(request.userId(), request.items()));
    }

    @PostMapping("/{orderId}/payments")
    public ResponseEntity<PaymentResult> confirm(@PathVariable Long orderId, @LoginUser Long userId) {
        return ResponseEntity.ok(paymentFacade.pay(orderId, userId));
    }
}