package com.example.lab.checkout;

import java.net.http.HttpClient;
import java.time.Duration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/** One RestClient per downstream service, with short timeouts: a slow service fails the call instead of piling up threads. */
@Configuration
class ClientConfig {

	@Bean
	RestClient searchRestClient(LabProperties properties) {
		return client(properties.searchServiceUrl());
	}

	@Bean
	RestClient accountRestClient(LabProperties properties) {
		return client(properties.accountServiceUrl());
	}

	private static RestClient client(String baseUrl) {
		HttpClient http = HttpClient.newBuilder()
				.version(HttpClient.Version.HTTP_1_1)
				.connectTimeout(Duration.ofSeconds(2))
				.build();
		JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(http);
		factory.setReadTimeout(Duration.ofSeconds(3));
		return RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
	}
}
