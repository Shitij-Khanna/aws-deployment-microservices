package com.example.lab.checkout;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.example.lab.checkout.CheckoutDtos.AddItemRequest;
import com.example.lab.checkout.CheckoutDtos.CartView;

@Service
public class CartService {

	static final int MAX_QUANTITY = 99;

	private final CartRepository carts;
	private final ProductClient products;

	public CartService(CartRepository carts, ProductClient products) {
		this.carts = carts;
		this.products = products;
	}

	CartView create() {
		UUID id = carts.create();
		return new CartView(id, "OPEN", java.util.List.of());
	}

	CartView get(UUID cartId) {
		String status = carts.status(cartId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "cart " + cartId + " not found"));
		return new CartView(cartId, status, carts.items(cartId));
	}

	CartView addItem(UUID cartId, AddItemRequest request) {
		if (request.productId() == null || request.productId().isBlank()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "productId is required");
		}
		int quantity = request.quantity() == null ? 1 : request.quantity();
		if (quantity < 1 || quantity > MAX_QUANTITY) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "quantity must be between 1 and " + MAX_QUANTITY);
		}
		String status = carts.status(cartId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "cart " + cartId + " not found"));
		if (!"OPEN".equals(status)) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "cart " + cartId + " is already checked out");
		}
		if (products.find(request.productId()).isEmpty()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "unknown product " + request.productId());
		}
		carts.addItem(cartId, request.productId(), quantity);
		return get(cartId);
	}
}
