package com.example.lab.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CorsConfigTest {

	@Test
	void splitsTrimsAndDropsEmptyOrigins() {
		assertThat(CorsConfig.origins(" http://localhost:38080 , https://www.testwebsite.com,,"))
				.containsExactly("http://localhost:38080", "https://www.testwebsite.com");
	}
}
