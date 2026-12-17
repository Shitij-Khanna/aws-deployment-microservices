package com.example.lab.checkout;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

final class CheckoutDtos {

	private CheckoutDtos() {
	}

	record AddItemRequest(String productId, Integer quantity) {
	}

	record CartItem(String productId, int quantity) {
	}

	record CartView(UUID id, String status, List<CartItem> items) {
	}

	record PlaceOrderRequest(UUID cartId, UUID accountId) {
	}

	record OrderLine(String productId, String name, BigDecimal unitPrice, int quantity) {
	}

	record OrderRow(UUID id, UUID cartId, UUID accountId, String status, BigDecimal total) {
	}

	record OrderView(UUID id, UUID cartId, UUID accountId, String status, BigDecimal total, List<OrderLine> lines) {
	}

	/** What the search service tells about a product (only the fields checkout needs). */
	record ProductInfo(String id, String name, BigDecimal price) {
	}
}
