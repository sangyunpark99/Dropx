package com.sangyunpark99.dropx.order.domain;

import com.sangyunpark99.dropx.exception.BusinessException;
import com.sangyunpark99.dropx.order.exception.OrderErrorCode;
import com.sangyunpark99.dropx.product.domain.Product;
import com.sangyunpark99.dropx.user.domain.User;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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
    void 주문마다_서로_다른_UUID_결제_키를_가진다() {
        User user = new User("사람");
        Order order1 = new Order(user);
        Order order2 = new Order(user);

        assertThat(UUID.fromString(order1.getPaymentKey())).hasToString(order1.getPaymentKey());
        assertThat(order1.getPaymentKey()).isNotEqualTo(order2.getPaymentKey());
    }

    @Test
    void addOrderItem을_호출하면_Order와_OrderItem이_양쪽_모두_연결된다() {
        Order order = new Order(new User("사람"));
        Product product = new Product("굿즈", "설명", 10, 10_000);
        OrderItem orderItem = new OrderItem(product, 2, 10_000);

        order.addOrderItem(orderItem);

        assertThat(order.getOrderItems()).containsExactly(orderItem);
        assertThat(orderItem.getOrder()).isEqualTo(order);
        assertThat(orderItem.getProduct()).isEqualTo(product);
    }

    @Test
    void 하나의_주문에_여러_상품을_담을_수_있다() {
        Order order = new Order(new User("사람"));
        Product hoodie = new Product("후드티", "설명", 10, 50_000);
        Product cap = new Product("모자", "설명", 5, 20_000);

        order.addOrderItem(new OrderItem(hoodie, 1, 50_000));
        order.addOrderItem(new OrderItem(cap, 3, 20_000));

        assertThat(order.getOrderItems())
                .extracting(OrderItem::getProduct, OrderItem::getQuantity, OrderItem::getPrice)
                .containsExactly(
                        tuple(hoodie, 1L, 50_000L),
                        tuple(cap, 3L, 20_000L)
                );
        assertThat(order.getOrderItems())
                .allSatisfy(item -> assertThat(item.getOrder()).isEqualTo(order));
    }

    @Test
    void 같은_상품이_여러_주문에_담길_수_있다() {
        Product product = new Product("굿즈", "설명", 10, 10_000);
        Order order1 = new Order(new User("사람1"));
        Order order2 = new Order(new User("사람2"));

        OrderItem item1 = new OrderItem(product, 1, 10_000);
        OrderItem item2 = new OrderItem(product, 2, 10_000);
        order1.addOrderItem(item1);
        order2.addOrderItem(item2);

        assertThat(item1.getProduct()).isSameAs(item2.getProduct());
        assertThat(item1.getOrder()).isEqualTo(order1);
        assertThat(item2.getOrder()).isEqualTo(order2);
    }

    @Test
    void OrderItem은_생성_시각이_기록된다() {
        OrderItem orderItem = new OrderItem(new Product("굿즈", "설명", 10, 10_000), 1, 10_000);

        assertThat(orderItem.getCreatedAt()).isNotNull();
    }

    @Test
    void 다른_주문에_속한_항목을_assignOrder로_재할당하면_예외가_발생하고_기존_관계가_유지된다() {
        Order orderA = new Order(new User("사람A"));
        Order orderB = new Order(new User("사람B"));
        OrderItem item = new OrderItem(new Product("굿즈", "설명", 10, 10_000), 1, 10_000);
        orderA.addOrderItem(item);

        assertThatThrownBy(() -> item.assignOrder(orderB))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("이미 다른 주문에 속한 항목입니다.");

        assertThat(item.getOrder()).isSameAs(orderA);
        assertThat(orderA.getOrderItems()).containsExactly(item);
        assertThat(orderB.getOrderItems()).isEmpty();
    }

    @Test
    void 다른_주문에_속한_항목을_addOrderItem으로_추가하면_예외가_발생하고_기존_관계가_유지된다() {
        Order orderA = new Order(new User("사람A"));
        Order orderB = new Order(new User("사람B"));
        OrderItem item = new OrderItem(new Product("굿즈", "설명", 10, 10_000), 1, 10_000);
        orderA.addOrderItem(item);

        assertThatThrownBy(() -> orderB.addOrderItem(item))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("이미 다른 주문에 속한 항목입니다.");

        assertThat(item.getOrder()).isSameAs(orderA);
        assertThat(orderA.getOrderItems()).containsExactly(item);
        assertThat(orderB.getOrderItems()).isEmpty();
    }

    @Test
    void 같은_주문에_같은_항목을_두_번_추가해도_한_번만_담긴다() {
        Order order = new Order(new User("사람"));
        OrderItem item = new OrderItem(new Product("굿즈", "설명", 10, 10_000), 1, 10_000);

        order.addOrderItem(item);
        order.addOrderItem(item);

        assertThat(order.getOrderItems()).containsExactly(item);
        assertThat(item.getOrder()).isSameAs(order);
    }

    @Test
    void 같은_주문으로_assignOrder를_다시_호출해도_예외가_발생하지_않는다() {
        Order order = new Order(new User("사람"));
        OrderItem item = new OrderItem(new Product("굿즈", "설명", 10, 10_000), 1, 10_000);
        order.addOrderItem(item);

        item.assignOrder(order);

        assertThat(item.getOrder()).isSameAs(order);
        assertThat(order.getOrderItems()).containsExactly(item);
    }

    @Test
    void 항목을_추가하면_총_금액이_가격_곱하기_수량만큼_누적된다() {
        Order order = new Order(new User("사람"));

        order.addOrderItem(new OrderItem(new Product("후드티", "설명", 10, 50_000), 1, 50_000));
        order.addOrderItem(new OrderItem(new Product("모자", "설명", 5, 20_000), 3, 20_000));

        assertThat(order.getTotalPrice()).isEqualTo(110_000);
    }

    @Test
    void 결제를_시작하면_PAYMENT_PENDING이_된다() {
        Order order = new Order(new User("사람"));

        order.startPayment();

        assertThat(order.getOrderStatus()).isEqualTo(OrderStatus.PAYMENT_PENDING);
    }

    @Test
    void READY가_아닌_주문은_결제를_시작할_수_없다() {
        Order order = new Order(new User("사람"));
        order.startPayment();

        assertThatThrownBy(order::startPayment)
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(OrderErrorCode.INVALID_ORDER_STATUS);
        assertThat(order.getOrderStatus()).isEqualTo(OrderStatus.PAYMENT_PENDING);
    }

    @Test
    void 결제_중인_주문을_결제_완료하면_PAID가_된다() {
        Order order = new Order(new User("사람"));
        order.startPayment();

        order.pay();

        assertThat(order.getOrderStatus()).isEqualTo(OrderStatus.PAID);
    }

    @Test
    void 결제를_시작하지_않은_주문은_결제_완료할_수_없다() {
        Order order = new Order(new User("사람"));

        assertThatThrownBy(order::pay)
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(OrderErrorCode.INVALID_ORDER_STATUS);
        assertThat(order.getOrderStatus()).isEqualTo(OrderStatus.READY);
    }

    @Test
    void 결제_중인_주문을_결제_실패_처리하면_PAYMENT_FAILED가_된다() {
        Order order = new Order(new User("사람"));
        order.startPayment();

        order.failPayment();

        assertThat(order.getOrderStatus()).isEqualTo(OrderStatus.PAYMENT_FAILED);
    }

    @Test
    void 결제를_시작하지_않은_주문은_결제_실패_처리할_수_없다() {
        Order order = new Order(new User("사람"));

        assertThatThrownBy(order::failPayment)
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(OrderErrorCode.INVALID_ORDER_STATUS);
        assertThat(order.getOrderStatus()).isEqualTo(OrderStatus.READY);
    }

    @Test
    void 이미_결제된_주문은_다시_결제하거나_실패_처리할_수_없다() {
        Order order = new Order(new User("사람"));
        order.startPayment();
        order.pay();

        assertThatThrownBy(order::pay).isInstanceOf(BusinessException.class);
        assertThatThrownBy(order::failPayment).isInstanceOf(BusinessException.class);
        assertThat(order.getOrderStatus()).isEqualTo(OrderStatus.PAID);
    }

    @Test
    void 주문한_사용자면_소유자_검증을_통과한다() {
        User user = new User("사람");
        ReflectionTestUtils.setField(user, "id", 1L);
        Order order = new Order(user);

        order.validateOwner(1L);
    }

    @Test
    void 다른_사용자거나_사용자_id가_없으면_ORDER_ACCESS_DENIED_예외가_발생한다() {
        User user = new User("사람");
        ReflectionTestUtils.setField(user, "id", 1L);
        Order order = new Order(user);

        assertThatThrownBy(() -> order.validateOwner(2L))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(OrderErrorCode.ORDER_ACCESS_DENIED);
        assertThatThrownBy(() -> order.validateOwner(null))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(OrderErrorCode.ORDER_ACCESS_DENIED);
    }

    @Test
    void 총_금액이_long_최대값에_딱_맞으면_추가된다() {
        Order order = new Order(new User("사람"));

        order.addOrderItem(new OrderItem(new Product("굿즈", "설명", 10, 10_000), 1, Long.MAX_VALUE));

        assertThat(order.getTotalPrice()).isEqualTo(Long.MAX_VALUE);
        assertThat(order.getOrderItems()).hasSize(1);
    }

    @Test
    void 큰_가격과_수량의_곱이_long_범위_안이면_정확히_계산된다() {
        Order order = new Order(new User("사람"));
        long price = Long.MAX_VALUE / 2;

        order.addOrderItem(new OrderItem(new Product("굿즈", "설명", 10, 10_000), 2, price));

        assertThat(order.getTotalPrice()).isEqualTo(Long.MAX_VALUE - 1);
    }

    @Test
    void 가격과_수량의_곱이_long_범위를_넘으면_예외가_발생하고_주문_상태는_그대로다() {
        Order order = new Order(new User("사람"));
        OrderItem item = new OrderItem(new Product("굿즈", "설명", 10, 10_000), 2, Long.MAX_VALUE);

        assertThatThrownBy(() -> order.addOrderItem(item))
                .isInstanceOf(ArithmeticException.class);

        assertThat(order.getTotalPrice()).isZero();
        assertThat(order.getOrderItems()).isEmpty();
        assertThat(item.getOrder()).isNull();
    }

    @Test
    void 합계가_long_범위를_넘으면_예외가_발생하고_기존_항목과_총_금액은_그대로다() {
        Order order = new Order(new User("사람"));
        OrderItem first = new OrderItem(new Product("굿즈", "설명", 10, 10_000), 1, Long.MAX_VALUE);
        OrderItem second = new OrderItem(new Product("모자", "설명", 10, 10_000), 1, 1);
        order.addOrderItem(first);

        assertThatThrownBy(() -> order.addOrderItem(second))
                .isInstanceOf(ArithmeticException.class);

        assertThat(order.getTotalPrice()).isEqualTo(Long.MAX_VALUE);
        assertThat(order.getOrderItems()).containsExactly(first);
        assertThat(second.getOrder()).isNull();
    }

    @Test
    void 범위_초과로_실패한_뒤에도_정상_항목은_추가할_수_있다() {
        Order order = new Order(new User("사람"));
        OrderItem overflow = new OrderItem(new Product("굿즈", "설명", 10, 10_000), 2, Long.MAX_VALUE);
        OrderItem normal = new OrderItem(new Product("모자", "설명", 10, 10_000), 3, 20_000);

        assertThatThrownBy(() -> order.addOrderItem(overflow))
                .isInstanceOf(ArithmeticException.class);
        order.addOrderItem(normal);

        assertThat(order.getTotalPrice()).isEqualTo(60_000);
        assertThat(order.getOrderItems()).containsExactly(normal);
    }
}
