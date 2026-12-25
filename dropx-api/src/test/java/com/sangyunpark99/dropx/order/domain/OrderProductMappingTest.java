package com.sangyunpark99.dropx.order.domain;

import com.sangyunpark99.dropx.product.domain.Product;
import com.sangyunpark99.dropx.user.domain.User;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
public class OrderProductMappingTest {

    @Autowired
    private EntityManager em;

    @Test
    void Order만_persist해도_OrderItem까지_저장된다() {
        User user = new User("사람");
        Product hoodie = new Product("후드티", "설명", 10, 50_000);
        Product cap = new Product("모자", "설명", 5, 20_000);
        em.persist(user);
        em.persist(hoodie);
        em.persist(cap);

        Order order = new Order(user);
        order.addOrderItem(new OrderItem(hoodie, 1, 50_000));
        order.addOrderItem(new OrderItem(cap, 3, 20_000));
        em.persist(order);
        em.flush();
        em.clear();

        Order found = em.find(Order.class, order.getId());
        assertThat(found.getOrderStatus()).isEqualTo(OrderStatus.READY);
        assertThat(found.getOrderItems()).hasSize(2);
        assertThat(found.getOrderItems())
                .extracting(item -> item.getProduct().getName())
                .containsExactlyInAnyOrder("후드티", "모자");
    }

    @Test
    void 결제_키는_저장한_뒤_다시_조회해도_같다() {
        User user = new User("사람");
        Order order = new Order(user);
        em.persist(user);
        em.persist(order);
        em.flush();
        em.clear();

        Order found = em.find(Order.class, order.getId());
        assertThat(found.getPaymentKey()).isEqualTo(order.getPaymentKey());
    }

    @Test
    void 영속_상태인_Order에_addOrderItem만_해도_flush_시점에_저장된다() {
        User user = new User("사람");
        Product product = new Product("굿즈", "설명", 10, 10_000);
        Order order = new Order(user);
        em.persist(user);
        em.persist(product);
        em.persist(order);

        OrderItem orderItem = new OrderItem(product, 1, 10_000);
        order.addOrderItem(orderItem);
        em.flush();
        em.clear();

        OrderItem found = em.find(OrderItem.class, orderItem.getId());
        assertThat(found.getOrder().getId()).isEqualTo(order.getId());
        assertThat(found.getProduct().getId()).isEqualTo(product.getId());
    }

    @Test
    void 주인이_아닌_쪽만_설정하면_OrderItem은_저장되지만_FK는_null이다() {
        User user = new User("사람");
        Product product = new Product("굿즈", "설명", 10, 10_000);
        Order order = new Order(user);
        em.persist(user);
        em.persist(product);
        em.persist(order);

        OrderItem orderItem = new OrderItem(product, 1, 10_000);
        order.getOrderItems().add(orderItem);
        em.flush();
        em.clear();

        OrderItem found = em.find(OrderItem.class, orderItem.getId());
        assertThat(found).isNotNull();
        assertThat(found.getOrder()).isNull();

        Order foundOrder = em.find(Order.class, order.getId());
        assertThat(foundOrder.getOrderItems()).isEmpty();
    }

    @Test
    void 컬렉션에서_제거한_OrderItem은_orphanRemoval로_삭제된다() {
        User user = new User("사람");
        Product hoodie = new Product("후드티", "설명", 10, 50_000);
        Product cap = new Product("모자", "설명", 5, 20_000);
        em.persist(user);
        em.persist(hoodie);
        em.persist(cap);

        Order order = new Order(user);
        OrderItem removed = new OrderItem(hoodie, 1, 50_000);
        OrderItem kept = new OrderItem(cap, 3, 20_000);
        order.addOrderItem(removed);
        order.addOrderItem(kept);
        em.persist(order);
        em.flush();
        em.clear();

        Order found = em.find(Order.class, order.getId());
        found.getOrderItems().removeIf(item -> item.getId().equals(removed.getId()));
        em.flush();
        em.clear();

        assertThat(em.find(OrderItem.class, removed.getId())).isNull();
        assertThat(em.find(OrderItem.class, kept.getId())).isNotNull();
        assertThat(em.find(Product.class, hoodie.getId())).isNotNull();
    }

    @Test
    void Order를_삭제하면_OrderItem도_삭제되고_Product는_남는다() {
        User user = new User("사람");
        Product product = new Product("굿즈", "설명", 10, 10_000);
        em.persist(user);
        em.persist(product);

        Order order = new Order(user);
        OrderItem orderItem = new OrderItem(product, 1, 10_000);
        order.addOrderItem(orderItem);
        em.persist(order);
        em.flush();
        em.clear();

        em.remove(em.find(Order.class, order.getId()));
        em.flush();
        em.clear();

        assertThat(em.find(Order.class, order.getId())).isNull();
        assertThat(em.find(OrderItem.class, orderItem.getId())).isNull();
        assertThat(em.find(Product.class, product.getId())).isNotNull();
        assertThat(em.find(User.class, user.getId())).isNotNull();
    }

    @Test
    void 같은_상품이_여러_주문에_담기면_OrderItem으로_N대M이_풀린다() {
        User user1 = new User("사람1");
        User user2 = new User("사람2");
        Product product = new Product("굿즈", "설명", 10, 10_000);
        em.persist(user1);
        em.persist(user2);
        em.persist(product);

        Order order1 = new Order(user1);
        Order order2 = new Order(user2);
        order1.addOrderItem(new OrderItem(product, 1, 10_000));
        order2.addOrderItem(new OrderItem(product, 2, 10_000));
        em.persist(order1);
        em.persist(order2);
        em.flush();
        em.clear();

        List<OrderItem> items = em.createQuery(
                        "select oi from OrderItem oi where oi.product.id = :productId", OrderItem.class)
                .setParameter("productId", product.getId())
                .getResultList();

        assertThat(items)
                .extracting(item -> item.getOrder().getId())
                .containsExactlyInAnyOrder(order1.getId(), order2.getId());
    }

    @Test
    void 같은_상품을_담은_주문_중_B를_삭제하면_B의_OrderItem만_삭제된다() {
        User user = new User("사람");
        Product product = new Product("상품A", "설명", 10, 10_000);
        em.persist(user);
        em.persist(product);

        Order orderA = new Order(user);
        Order orderB = new Order(user);
        OrderItem itemA = new OrderItem(product, 1, 10_000);
        OrderItem itemB = new OrderItem(product, 2, 10_000);
        orderA.addOrderItem(itemA);
        orderB.addOrderItem(itemB);
        em.persist(orderA);
        em.persist(orderB);
        em.flush();
        em.clear();

        em.remove(em.find(Order.class, orderB.getId()));
        em.flush();
        em.clear();

        assertThat(em.find(Order.class, orderB.getId())).isNull();
        assertThat(em.find(OrderItem.class, itemB.getId())).isNull();

        OrderItem foundItemA = em.find(OrderItem.class, itemA.getId());
        assertThat(foundItemA).isNotNull();
        assertThat(foundItemA.getOrder().getId()).isEqualTo(orderA.getId());
        assertThat(foundItemA.getProduct().getId()).isEqualTo(product.getId());

        assertThat(em.find(Order.class, orderA.getId()).getOrderItems()).hasSize(1);
        assertThat(em.find(Product.class, product.getId())).isNotNull();
    }
}
