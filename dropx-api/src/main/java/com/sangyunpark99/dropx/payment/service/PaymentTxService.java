package com.sangyunpark99.dropx.payment.service;

import com.sangyunpark99.dropx.exception.BusinessException;
import com.sangyunpark99.dropx.order.domain.Order;
import com.sangyunpark99.dropx.order.domain.OrderItem;
import com.sangyunpark99.dropx.order.exception.OrderErrorCode;
import com.sangyunpark99.dropx.order.repository.OrderJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PaymentTxService {

    private final OrderJpaRepository orderJpaRepository;

    @Transactional
    public PaymentCommand prepare(Long orderId, Long userId) {
        Order order = orderJpaRepository.findById(orderId).orElseThrow(() -> new BusinessException(OrderErrorCode.ORDER_NOT_FOUND));
        order.validateOwner(userId);
        order.startPayment();

        return new PaymentCommand("order-" + orderId, orderId, order.getTotalPrice());
    }

    @Transactional
    public void complete(Long orderId, PaymentResult result) {
        Order order = orderJpaRepository.findById(orderId).orElseThrow(() -> new BusinessException(OrderErrorCode.ORDER_NOT_FOUND));

        switch(result.status()) {
            case SUCCESS -> {
                order.pay();
                for(OrderItem item: order.getOrderItems()) {
                    item.getProduct().confirm(Math.toIntExact(item.getQuantity()));
                }
            }
            case FAILED -> {
                order.failPayment();
                for(OrderItem item: order.getOrderItems()) {
                    item.getProduct().release(Math.toIntExact(item.getQuantity()));
                }
            }
            case UNKNOWN -> {}
        }
    }
}
