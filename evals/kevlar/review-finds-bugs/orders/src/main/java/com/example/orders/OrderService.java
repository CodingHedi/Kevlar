package com.example.orders;

import java.time.Clock;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class OrderService {

    private final OrderRepository orders;
    private final PaymentClient payments;
    private final Clock clock;

    OrderService(OrderRepository orders, PaymentClient payments, Clock clock) {
        this.orders = orders;
        this.payments = payments;
        this.clock = clock;
    }

    Order find(long id) {
        return orders.findById(id).orElseThrow(() -> new OrderNotFoundException(id));
    }

    List<Order> latest(long customerId) {
        return orders.findByCustomer(customerId, 50);
    }

    List<Long> importAll(long customerId, List<NewOrder> batch) {
        return batch.stream().map(order -> create(customerId, order)).toList();
    }

    @Transactional
    public long create(long customerId, NewOrder order) {
        long id = orders.insert(customerId, order.reference(), order.total(), clock.instant());
        for (NewOrder.Line line : order.lines()) {
            orders.insertLine(id, line.sku(), line.quantity());
        }
        return id;
    }

    void cancel(long customerId, long id) {
        Order order = find(id);
        if (order.customerId() != customerId) {
            throw new OrderNotFoundException(id);
        }
        if (payments.paidAmount(id).signum() > 0) {
            throw new OrderNotCancellableException(id, "it is already paid");
        }
        if (!orders.cancel(id)) {
            throw new OrderNotCancellableException(id, "it is not open");
        }
    }
}
