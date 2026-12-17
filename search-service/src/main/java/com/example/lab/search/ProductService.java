package com.example.lab.search;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;

@Service
public class ProductService {

	private final ElasticsearchStore store;
	private final ProductCache cache;

	public ProductService(ElasticsearchStore store, ProductCache cache) {
		this.store = store;
		this.cache = cache;
	}

	/** Cache first, then Elasticsearch; a product found in the index is cached for the next call. */
	public Optional<Product> find(String id) {
		Optional<Product> cached = cache.get(id);
		if (cached.isPresent()) {
			return cached;
		}
		Optional<Product> product = store.get(id);
		product.ifPresent(cache::put);
		return product;
	}

	public Product save(Product product) {
		Product toIndex = (product.id() == null || product.id().isBlank()) ? product.withId(UUID.randomUUID().toString()) : product;
		store.index(toIndex);
		cache.evict(toIndex.id());
		return toIndex;
	}

	/** Returns how many products were indexed. */
	public int saveAll(List<Product> products) {
		List<Product> withIds = products.stream()
				.map(p -> (p.id() == null || p.id().isBlank()) ? p.withId(UUID.randomUUID().toString()) : p)
				.toList();
		int failed = store.bulk(withIds);
		withIds.forEach(p -> cache.evict(p.id()));
		return withIds.size() - failed;
	}

	public SearchResult search(String text, int page, int size) {
		return store.search(text, page, size);
	}
}
