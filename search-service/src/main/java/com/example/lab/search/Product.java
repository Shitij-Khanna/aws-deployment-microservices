package com.example.lab.search;

import java.math.BigDecimal;

public record Product(String id, String name, String author, String description, BigDecimal price, String category) {

	public Product withId(String newId) {
		return new Product(newId, name, author, description, price, category);
	}
}
