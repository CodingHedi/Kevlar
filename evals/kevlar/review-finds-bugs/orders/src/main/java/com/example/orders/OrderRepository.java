package com.example.orders;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class OrderRepository {

    private static final String SELECT =
            "SELECT id, customer_id, reference, total, status, created_at FROM orders ";

    private final JdbcClient jdbc;

    OrderRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    Optional<Order> findById(long id) {
        return jdbc.sql(SELECT + "WHERE id = :id").param("id", id).query(Order.class).optional();
    }

    List<Order> findByCustomer(long customerId, int limit) {
        return jdbc.sql(SELECT + "WHERE customer_id = :customerId ORDER BY id DESC LIMIT :limit")
                .param("customerId", customerId)
                .param("limit", limit)
                .query(Order.class)
                .list();
    }

    long insert(long customerId, String reference, BigDecimal total, Instant createdAt) {
        return jdbc.sql(
                        """
                        INSERT INTO orders (customer_id, reference, total, status, created_at)
                        VALUES (:customerId, :reference, :total, 'OPEN', :createdAt)
                        RETURNING id
                        """)
                .param("customerId", customerId)
                .param("reference", reference)
                .param("total", total)
                .param("createdAt", createdAt.atOffset(ZoneOffset.UTC))
                .query(Long.class)
                .single();
    }

    void insertLine(long orderId, String sku, int quantity) {
        jdbc.sql("INSERT INTO order_line (order_id, sku, quantity) VALUES (:orderId, :sku, :quantity)")
                .param("orderId", orderId)
                .param("sku", sku)
                .param("quantity", quantity)
                .update();
    }

    boolean cancel(long id) {
        return jdbc.sql("UPDATE orders SET status = 'CANCELLED' WHERE id = :id AND status = 'OPEN'")
                        .param("id", id)
                        .update()
                == 1;
    }
}
