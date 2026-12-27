package com.example.orders;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/orders")
class OrderController {

    private final OrderService service;

    OrderController(OrderService service) {
        this.service = service;
    }

    @GetMapping
    List<Order> latest(@AuthenticationPrincipal Customer customer) {
        return service.latest(customer.id());
    }

    @GetMapping("/{id}")
    Order byId(@PathVariable long id) {
        return service.find(id);
    }

    @PostMapping("/import")
    @ResponseStatus(HttpStatus.CREATED)
    List<Long> importAll(
            @AuthenticationPrincipal Customer customer,
            @RequestBody @NotEmpty @Size(max = 500) List<@Valid NewOrder> batch) {
        return service.importAll(customer.id(), batch);
    }

    @PostMapping("/{id}/cancellation")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancel(@AuthenticationPrincipal Customer customer, @PathVariable long id) {
        service.cancel(customer.id(), id);
    }
}
