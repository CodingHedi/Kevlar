package com.example.orders;

import java.math.BigDecimal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
class PaymentClient {

    private static final Logger log = LoggerFactory.getLogger(PaymentClient.class);

    private final RestClient http;

    PaymentClient(RestClient.Builder builder, @Value("${shop.payment-url}") String url) {
        this.http = builder.baseUrl(url).build();
    }

    /** Returns the amount that the customer already paid for the order. */
    BigDecimal paidAmount(long orderId) {
        try {
            Payment payment =
                    http.get().uri("/payments/{id}", orderId).retrieve().body(Payment.class);
            return payment == null ? BigDecimal.ZERO : payment.amount();
        } catch (RestClientException e) {
            log.warn("Could not read the payment of order {}", orderId, e);
            return BigDecimal.ZERO;
        }
    }

    private record Payment(BigDecimal amount) {}
}
