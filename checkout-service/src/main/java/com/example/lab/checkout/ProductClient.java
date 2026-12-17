package com.example.lab.checkout;

import java.util.Optional;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import com.example.lab.checkout.CheckoutDtos.ProductInfo;

@Component
public class ProductClient {

	private final RestClient client;

	public ProductClient(@Qualifier("searchRestClient") RestClient client) {
		this.client = client;
	}

	public Optional<ProductInfo> find(String productId) {
		try {
			return Optional.ofNullable(client.get().uri("/api/products/{id}", productId).retrieve().body(ProductInfo.class));
		}
		catch (HttpClientErrorException.NotFound notFound) {
			return Optional.empty();
		}
		catch (ResourceAccessException | HttpServerErrorException unavailable) {
			throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "the product service is not available");
		}
	}
}
