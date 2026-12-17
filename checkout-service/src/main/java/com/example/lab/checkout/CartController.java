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

import com.example.lab.checkout.CheckoutDtos.AddItemRequest;
import com.example.lab.checkout.CheckoutDtos.CartView;

@RestController
@RequestMapping("/api/carts")
public class CartController {

	private final CartService service;

	public CartController(CartService service) {
		this.service = service;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	CartView create() {
		return service.create();
	}

	@GetMapping("/{id}")
	CartView get(@PathVariable UUID id) {
		return service.get(id);
	}

	@PostMapping("/{id}/items")
	CartView addItem(@PathVariable UUID id, @RequestBody AddItemRequest request) {
		return service.addItem(id, request);
	}
}
