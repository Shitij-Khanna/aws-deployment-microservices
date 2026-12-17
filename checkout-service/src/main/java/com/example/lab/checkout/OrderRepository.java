package com.example.lab.checkout;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.example.lab.checkout.CheckoutDtos.OrderLine;
import com.example.lab.checkout.CheckoutDtos.OrderRow;
import com.example.lab.checkout.CheckoutDtos.OrderView;

@Repository
public class OrderRepository {

	private final JdbcClient jdbc;

	public OrderRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * Closes the cart and stores the order with its lines in one transaction. Returns empty when the cart was no longer open
	 * (checked out by a concurrent request); a second order for the same cart is also refused by a unique constraint.
	 */
	@Transactional
	public Optional<OrderView> create(UUID cartId, UUID accountId, List<OrderLine> lines, BigDecimal total) {
		int closed = jdbc.sql("UPDATE carts SET status = 'CHECKED_OUT' WHERE id = :id AND status = 'OPEN'")
				.param("id", cartId).update();
		if (closed == 0) {
			return Optional.empty();
		}
		UUID orderId = UUID.randomUUID();
		jdbc.sql("INSERT INTO orders (id, cart_id, account_id, status, total) VALUES (:id, :cart, :account, 'CONFIRMED', :total)")
				.param("id", orderId)
				.param("cart", cartId)
				.param("account", accountId)
				.param("total", total)
				.update();
		for (OrderLine line : lines) {
			jdbc.sql("INSERT INTO order_lines (order_id, product_id, name, unit_price, quantity) VALUES (:order, :product, :name, :price, :quantity)")
					.param("order", orderId)
					.param("product", line.productId())
					.param("name", line.name())
					.param("price", line.unitPrice())
					.param("quantity", line.quantity())
					.update();
		}
		return Optional.of(new OrderView(orderId, cartId, accountId, "CONFIRMED", total, lines));
	}

	public Optional<OrderView> find(UUID orderId) {
		Optional<OrderRow> order = jdbc.sql("SELECT id, cart_id, account_id, status, total FROM orders WHERE id = :id")
				.param("id", orderId)
				.query(OrderRow.class)
				.optional();
		return order.map(row -> new OrderView(row.id(), row.cartId(), row.accountId(), row.status(), row.total(),
				jdbc.sql("SELECT product_id, name, unit_price, quantity FROM order_lines WHERE order_id = :id ORDER BY product_id")
						.param("id", orderId)
						.query(OrderLine.class)
						.list()));
	}
}
