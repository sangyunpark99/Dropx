package com.sangyunpark99.dropx.order.service;

import com.sangyunpark99.dropx.exception.BusinessException;
import com.sangyunpark99.dropx.order.domain.Order;
import com.sangyunpark99.dropx.order.domain.OrderItem;
import com.sangyunpark99.dropx.order.domain.OrderStatus;
import com.sangyunpark99.dropx.product.domain.Product;
import com.sangyunpark99.dropx.product.exception.ProductErrorCode;
import com.sangyunpark99.dropx.user.domain.User;
import com.sangyunpark99.dropx.user.exception.UserErrorCode;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import java.util.List;

import static com.sangyunpark99.dropx.order.controller.dto.OrderCreateRequest.Item;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

@DataJpaTest
@Import(OrderService.class)
class OrderServiceTest {

    @Autowired
    private OrderService orderService;

    @Autowired
    private EntityManager em;

    private User user;
    private Product hoodie;
    private Product cap;

    @BeforeEach
    void setUp() {
        user = new User("사람");
        hoodie = new Product("후드티", "설명", 10, 50_000);
        cap = new Product("모자", "설명", 5, 20_000);
        em.persist(user);
        em.persist(hoodie);
        em.persist(cap);
        em.flush();
        em.clear();
    }

    @Test
    void 주문을_생성하면_주문과_주문항목이_저장된다() {
        long orderId = orderService.createOrder(user.getId(), List.of(
                new Item(hoodie.getId(), 2),
                new Item(cap.getId(), 1)
        ));
        em.flush();
        em.clear();

        Order order = em.find(Order.class, orderId);
        assertThat(order).isNotNull();
        assertThat(order.getUser().getId()).isEqualTo(user.getId());
        assertThat(order.getOrderStatus()).isEqualTo(OrderStatus.READY);
        assertThat(order.getOrderItems())
                .extracting(item -> item.getProduct().getId(), OrderItem::getQuantity, OrderItem::getPrice)
                .containsExactlyInAnyOrder(
                        tuple(hoodie.getId(), 2L, 50_000L),
                        tuple(cap.getId(), 1L, 20_000L)
                );
    }

    @Test
    void 주문항목의_가격은_서버의_상품_가격으로_저장된다() {
        long orderId = orderService.createOrder(user.getId(), List.of(new Item(hoodie.getId(), 3)));
        em.flush();
        em.clear();

        OrderItem orderItem = em.find(Order.class, orderId).getOrderItems().getFirst();
        assertThat(orderItem.getPrice()).isEqualTo(50_000);
    }

    @Test
    void 주문하면_상품의_예약_재고가_늘고_가용_재고가_줄어든다() {
        orderService.createOrder(user.getId(), List.of(
                new Item(hoodie.getId(), 3),
                new Item(cap.getId(), 5)
        ));
        em.flush();
        em.clear();

        Product foundHoodie = em.find(Product.class, hoodie.getId());
        assertThat(foundHoodie.getStock()).isEqualTo(10);
        assertThat(foundHoodie.getReservedStock()).isEqualTo(3);
        assertThat(foundHoodie.getAvailableStock()).isEqualTo(7);

        Product foundCap = em.find(Product.class, cap.getId());
        assertThat(foundCap.getReservedStock()).isEqualTo(5);
        assertThat(foundCap.getAvailableStock()).isZero();
    }

    @Test
    void 존재하지_않는_사용자면_USER_NOT_FOUND_예외가_발생한다() {
        assertThatThrownBy(() -> orderService.createOrder(-1L, List.of(new Item(hoodie.getId(), 1))))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(UserErrorCode.USER_NOT_FOUND);
    }

    @Test
    void 존재하지_않는_상품이면_PRODUCT_NOT_FOUND_예외가_발생한다() {
        assertThatThrownBy(() -> orderService.createOrder(user.getId(), List.of(new Item(-1L, 1))))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(ProductErrorCode.PRODUCT_NOT_FOUND);
    }

    @Test
    void 가용_재고보다_많이_주문하면_OUT_OF_STOCK_예외가_발생한다() {
        assertThatThrownBy(() -> orderService.createOrder(user.getId(), List.of(new Item(cap.getId(), 6))))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(ProductErrorCode.OUT_OF_STOCK);
    }

    @Test
    void 가용_재고와_같은_수량은_주문할_수_있다() {
        long orderId = orderService.createOrder(user.getId(), List.of(new Item(cap.getId(), 5)));

        assertThat(orderId).isPositive();
    }

    @Test
    void 주문_수량이_0이하면_예외가_발생한다() {
        assertThatThrownBy(() -> orderService.createOrder(user.getId(), List.of(new Item(hoodie.getId(), 0))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("수량은 1이상이어야 합니다.");
    }
}
