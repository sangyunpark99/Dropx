package com.sangyunpark99.dropx.payment.service;

import com.sangyunpark99.dropx.exception.BusinessException;
import com.sangyunpark99.dropx.order.domain.Order;
import com.sangyunpark99.dropx.order.domain.OrderItem;
import com.sangyunpark99.dropx.order.exception.OrderErrorCode;
import com.sangyunpark99.dropx.order.repository.OrderJpaRepository;
import com.sangyunpark99.dropx.product.domain.Product;
import com.sangyunpark99.dropx.product.exception.ProductErrorCode;
import com.sangyunpark99.dropx.product.repository.ProductJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;

@Service
@RequiredArgsConstructor
public class PaymentTxService {

    private final OrderJpaRepository orderJpaRepository;
    private final ProductJpaRepository productJpaRepository;

    @Transactional
    public PaymentCommand prepare(Long orderId, Long userId) {
        Order order = orderJpaRepository.findByIdForUpdate(orderId).orElseThrow(() -> new BusinessException(OrderErrorCode.ORDER_NOT_FOUND));
        order.validateOwner(userId);
        order.startPayment();

        return new PaymentCommand(order.getPaymentKey(), orderId, order.getTotalPrice());
    }

    @Transactional
    public void complete(Long orderId, PaymentResult result) {
        Order order = orderJpaRepository.findByIdForUpdate(orderId) .orElseThrow(() -> new BusinessException(OrderErrorCode.ORDER_NOT_FOUND));

        List<OrderItem> sortedItems = order.getOrderItems().stream()
                .sorted(Comparator.comparingLong(item -> item.getProduct().getId()))
                .toList();

        switch(result.status()) {
            case SUCCESS -> {
                order.pay();
                for(OrderItem item: sortedItems) {
                    long productId = item.getProduct().getId();
                    Product product = productJpaRepository.findByIdForUpdate(productId).orElseThrow(() -> new BusinessException(ProductErrorCode.PRODUCT_NOT_FOUND));
                    product.confirm(Math.toIntExact(item.getQuantity()));
                }
            }
            case FAILED -> {
                order.failPayment();
                for(OrderItem item: sortedItems) {
                    long productId = item.getProduct().getId();
                    Product product = productJpaRepository.findByIdForUpdate(productId).orElseThrow(() -> new BusinessException(ProductErrorCode.PRODUCT_NOT_FOUND));
                    product.release(Math.toIntExact(item.getQuantity()));
                }
            }
            case UNKNOWN -> {}
        }
    }
}
