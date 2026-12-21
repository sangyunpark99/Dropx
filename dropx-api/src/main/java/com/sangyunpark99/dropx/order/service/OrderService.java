package com.sangyunpark99.dropx.order.service;

import com.sangyunpark99.dropx.exception.BusinessException;
import com.sangyunpark99.dropx.order.domain.Order;
import com.sangyunpark99.dropx.order.domain.OrderItem;
import com.sangyunpark99.dropx.order.repository.OrderJpaRepository;
import com.sangyunpark99.dropx.product.domain.Product;
import com.sangyunpark99.dropx.product.exception.ProductErrorCode;
import com.sangyunpark99.dropx.product.repository.ProductJpaRepository;
import com.sangyunpark99.dropx.user.domain.User;
import com.sangyunpark99.dropx.user.exception.UserErrorCode;
import com.sangyunpark99.dropx.user.repository.UserJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import static com.sangyunpark99.dropx.order.controller.dto.OrderCreateRequest.*;

@Service
@RequiredArgsConstructor
public class OrderService {

    private final OrderJpaRepository orderJpaRepository;
    private final UserJpaRepository userJpaRepository;
    private final ProductJpaRepository productJpaRepository;

    @Transactional
    public long createOrder(long userId, List<Item> items) {

        User user = userJpaRepository.findById(userId).orElseThrow(() -> new BusinessException(UserErrorCode.USER_NOT_FOUND));

        Order order = new Order(user);

        List<Item> sortedItems = items.stream()
                .sorted(Comparator.comparingLong(Item::productId))
                .toList();

        for(Item item: sortedItems) {
            long productId = item.productId();
            int quantity = item.quantity();

            Product product = productJpaRepository.findByIdForUpdate(productId).orElseThrow(() -> new BusinessException(ProductErrorCode.PRODUCT_NOT_FOUND));
            int price = product.getPrice();

            product.reserve(quantity);

            OrderItem orderItem = new OrderItem(product, quantity, price);
            order.addOrderItem(orderItem);
        }

        Order savedOrder = orderJpaRepository.save(order);

        return savedOrder.getId();
    }
}