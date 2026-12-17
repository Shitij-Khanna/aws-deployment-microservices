package com.example.lab.search;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/products")
public class ProductController {

	private final ProductService service;

	public ProductController(ProductService service) {
		this.service = service;
	}

	@GetMapping
	public SearchResult search(@RequestParam(name = "q", defaultValue = "") String q,
			@RequestParam(name = "page", defaultValue = "0") int page,
			@RequestParam(name = "size", defaultValue = "20") int size) {
		return service.search(q, page, size);
	}

	@GetMapping("/{id}")
	public Product get(@PathVariable String id) {
		return service.find(id)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product " + id + " not found"));
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public Product create(@RequestBody Product product) {
		validate(product);
		return service.save(product);
	}

	@PostMapping("/bulk")
	public Map<String, Integer> createAll(@RequestBody List<Product> products) {
		products.forEach(ProductController::validate);
		return Map.of("indexed", service.saveAll(products));
	}

	private static void validate(Product product) {
		if (product.name() == null || product.name().isBlank()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "name is required");
		}
		if (product.price() != null && product.price().signum() < 0) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "price must not be negative");
		}
	}
}
