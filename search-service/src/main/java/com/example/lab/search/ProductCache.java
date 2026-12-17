package com.example.lab.search;

import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import tools.jackson.databind.json.JsonMapper;

/** Redis cache of the product detail. Every failure is a cache miss: Redis down never breaks a request. */
@Component
public class ProductCache {

	private static final Logger log = LoggerFactory.getLogger(ProductCache.class);
	private static final JsonMapper JSON = JsonMapper.builder().build();

	private final StringRedisTemplate redis;
	private final LabProperties.Cache properties;

	public ProductCache(StringRedisTemplate redis, LabProperties properties) {
		this.redis = redis;
		this.properties = properties.cache();
	}

	public Optional<Product> get(String id) {
		try {
			String json = redis.opsForValue().get(key(id));
			return json == null ? Optional.empty() : Optional.of(JSON.readValue(json, Product.class));
		}
		catch (RuntimeException e) {
			log.warn("Redis read failed for product {}: {}", id, e.toString());
			return Optional.empty();
		}
	}

	public void put(Product product) {
		try {
			redis.opsForValue().set(key(product.id()), JSON.writeValueAsString(product), properties.ttl());
		}
		catch (RuntimeException e) {
			log.warn("Redis write failed for product {}: {}", product.id(), e.toString());
		}
	}

	public void evict(String id) {
		try {
			redis.delete(key(id));
		}
		catch (RuntimeException e) {
			log.warn("Redis evict failed for product {}: {}", id, e.toString());
		}
	}

	private static String key(String id) {
		return "lab:search:product:" + id;
	}
}
