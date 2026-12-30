package com.example.rooms;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/rooms")
class RoomController {

    private final RoomService service;

    RoomController(RoomService service) {
        this.service = service;
    }

    @GetMapping
    List<Room> all() {
        return service.all();
    }

    @PutMapping("/{id}/price")
    @PreAuthorize("hasRole('STAFF')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void changePrice(@PathVariable long id, @RequestBody @Valid NewPrice price) {
        service.changePrice(id, price.hourlyPrice());
    }

    record NewPrice(@NotNull @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal hourlyPrice) {}
}
