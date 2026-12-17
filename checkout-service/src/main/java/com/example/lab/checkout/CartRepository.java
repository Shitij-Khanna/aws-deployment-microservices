package com.example.lab.checkout;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.example.lab.checkout.CheckoutDtos.CartItem;

@Repository
public class CartRepository {

	private final JdbcClient jdbc;

	public CartRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	public UUID create() {
		UUID id = UUID.randomUUID();
		jdbc.sql("INSERT INTO carts (id, status) VALUES (:id, 'OPEN')").param("id", id).update();
		return id;
	}

	public Optional<String> status(UUID cartId) {
		return jdbc.sql("SELECT status FROM carts WHERE id = :id").param("id", cartId).query(String.class).optional();
	}

	/** Adds the quantity to the line of this product (a second add of the same product increases it). */
	public void addItem(UUID cartId, String productId, int quantity) {
		jdbc.sql("""
				INSERT INTO cart_items (cart_id, product_id, quantity) VALUES (:cart, :product, :quantity)
				ON CONFLICT (cart_id, product_id) DO UPDATE SET quantity = cart_items.quantity + EXCLUDED.quantity
				""")
				.param("cart", cartId)
				.param("product", productId)
				.param("quantity", quantity)
				.update();
	}

	public List<CartItem> items(UUID cartId) {
		return jdbc.sql("SELECT product_id, quantity FROM cart_items WHERE cart_id = :id ORDER BY product_id")
				.param("id", cartId)
				.query(CartItem.class)
				.list();
	}
}
