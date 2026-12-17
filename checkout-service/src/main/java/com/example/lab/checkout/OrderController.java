package com.example.lab.checkout;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.example.lab.checkout.CheckoutDtos.OrderView;
import com.example.lab.checkout.CheckoutDtos.PlaceOrderRequest;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

	private final OrderService service;

	public OrderController(OrderService service) {
		this.service = service;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	OrderView place(@RequestBody PlaceOrderRequest request) {
		return service.place(request);
	}

	@GetMapping("/{id}")
	OrderView get(@PathVariable UUID id) {
		return service.get(id);
	}
}
