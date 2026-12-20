package com.sangyunpark99.dropx.order.domain;

import com.sangyunpark99.dropx.product.domain.Product;
import com.sangyunpark99.dropx.user.domain.User;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

public class OrderTest {

    @Test
    void 주문을_생성하면_READY_상태로_시작한다() {
        Order order = new Order(new User("사람"));

        assertThat(order.getOrderStatus()).isEqualTo(OrderStatus.READY);
        assertThat(order.getCreatedAt()).isNotNull();
        assertThat(order.getOrderItems()).isEmpty();
    }

    @Test
    void addOrderItem을_호출하면_Order와_OrderItem이_양쪽_모두_연결된다() {
        Order order = new Order(new User("사람"));
        Product product = new Product("굿즈", "설명", 10);
        OrderItem orderItem = new OrderItem(null, product, 2, 10_000);

        order.addOrderItem(orderItem);

        assertThat(order.getOrderItems()).containsExactly(orderItem);
        assertThat(orderItem.getOrder()).isEqualTo(order);
        assertThat(orderItem.getProduct()).isEqualTo(product);
    }

    @Test
    void 하나의_주문에_여러_상품을_담을_수_있다() {
        Order order = new Order(new User("사람"));
        Product hoodie = new Product("후드티", "설명", 10);
        Product cap = new Product("모자", "설명", 5);

        order.addOrderItem(new OrderItem(order, hoodie, 1, 50_000));
        order.addOrderItem(new OrderItem(order, cap, 3, 20_000));

        assertThat(order.getOrderItems())
                .extracting(OrderItem::getProduct, OrderItem::getQuantity, OrderItem::getOrderPrice)
                .containsExactly(
                        tuple(hoodie, 1, 50_000),
                        tuple(cap, 3, 20_000)
                );
        assertThat(order.getOrderItems())
                .allSatisfy(item -> assertThat(item.getOrder()).isEqualTo(order));
    }

    @Test
    void 같은_상품이_여러_주문에_담길_수_있다() {
        Product product = new Product("굿즈", "설명", 10);
        Order order1 = new Order(new User("사람1"));
        Order order2 = new Order(new User("사람2"));

        OrderItem item1 = new OrderItem(order1, product, 1, 10_000);
        OrderItem item2 = new OrderItem(order2, product, 2, 10_000);
        order1.addOrderItem(item1);
        order2.addOrderItem(item2);

        assertThat(item1.getProduct()).isSameAs(item2.getProduct());
        assertThat(item1.getOrder()).isEqualTo(order1);
        assertThat(item2.getOrder()).isEqualTo(order2);
    }

    @Test
    void OrderItem은_생성_시각이_기록된다() {
        Order order = new Order(new User("사람"));
        OrderItem orderItem = new OrderItem(order, new Product("굿즈", "설명", 10), 1, 10_000);

        assertThat(orderItem.getCreatedAt()).isNotNull();
    }
}
