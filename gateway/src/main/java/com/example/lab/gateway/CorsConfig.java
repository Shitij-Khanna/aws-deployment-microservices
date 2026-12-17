package com.example.lab.gateway;

import java.util.Arrays;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;

/**
 * The web front end and the API live on different hostnames (www and api), so the browser needs CORS. It is answered
 * here, in a servlet filter, so a preflight request never reaches the routing.
 */
@Configuration
class CorsConfig {

	@Bean
	CorsFilter corsFilter(@Value("${lab.cors.allowed-origins}") String allowedOrigins) {
		CorsConfiguration configuration = new CorsConfiguration();
		configuration.setAllowedOrigins(origins(allowedOrigins));
		configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
		configuration.setAllowedHeaders(List.of("*"));
		configuration.setMaxAge(3600L);

		UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
		source.registerCorsConfiguration("/api/**", configuration);
		return new CorsFilter(source);
	}

	static List<String> origins(String commaSeparated) {
		return Arrays.stream(commaSeparated.split(","))
				.map(String::trim)
				.filter(origin -> !origin.isEmpty())
				.toList();
	}
}
