package com.example.lab.checkout;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.example.lab.checkout.CheckoutDtos.CartItem;
import com.example.lab.checkout.CheckoutDtos.OrderLine;
import com.example.lab.checkout.CheckoutDtos.OrderView;
import com.example.lab.checkout.CheckoutDtos.PlaceOrderRequest;
import com.example.lab.checkout.CheckoutDtos.ProductInfo;

@Service
public class OrderService {

	private final CartRepository carts;
	private final OrderRepository orders;
	private final ProductClient products;
	private final AccountClient accounts;

	public OrderService(CartRepository carts, OrderRepository orders, ProductClient products, AccountClient accounts) {
		this.carts = carts;
		this.orders = orders;
		this.products = products;
		this.accounts = accounts;
	}

	/**
	 * Prices the cart with the current product data of the search service, then stores the order. The remote calls are
	 * made before the database transaction starts, so no connection is held while waiting for another service.
	 */
	OrderView place(PlaceOrderRequest request) {
		if (request.cartId() == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "cartId is required");
		}
		String status = carts.status(request.cartId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "cart " + request.cartId() + " not found"));
		if (!"OPEN".equals(status)) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "cart " + request.cartId() + " is already checked out");
		}
		List<CartItem> items = carts.items(request.cartId());
		if (items.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "the cart is empty");
		}
		if (request.accountId() != null && !accounts.exists(request.accountId())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "unknown account " + request.accountId());
		}

		List<OrderLine> lines = new ArrayList<>();
		BigDecimal total = BigDecimal.ZERO;
		for (CartItem item : items) {
			ProductInfo product = products.find(item.productId())
					.orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "product " + item.productId() + " is no longer available"));
			if (product.price() == null) {
				throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "product " + item.productId() + " has no price");
			}
			lines.add(new OrderLine(product.id() == null ? item.productId() : product.id(), product.name(), product.price(), item.quantity()));
			total = total.add(product.price().multiply(BigDecimal.valueOf(item.quantity())));
		}

		try {
			return orders.create(request.cartId(), request.accountId(), lines, total)
					.orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "cart " + request.cartId() + " is already checked out"));
		}
		catch (DuplicateKeyException e) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "cart " + request.cartId() + " is already checked out");
		}
	}

	OrderView get(UUID orderId) {
		return orders.find(orderId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "order " + orderId + " not found"));
	}
}
