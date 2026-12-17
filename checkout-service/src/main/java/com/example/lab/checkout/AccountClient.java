package com.example.lab.checkout;

import java.util.UUID;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

@Component
public class AccountClient {

	private final RestClient client;

	public AccountClient(@Qualifier("accountRestClient") RestClient client) {
		this.client = client;
	}

	public boolean exists(UUID accountId) {
		try {
			client.get().uri("/api/accounts/{id}", accountId).retrieve().toBodilessEntity();
			return true;
		}
		catch (HttpClientErrorException.NotFound notFound) {
			return false;
		}
		catch (ResourceAccessException | HttpServerErrorException unavailable) {
			throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "the account service is not available");
		}
	}
}
