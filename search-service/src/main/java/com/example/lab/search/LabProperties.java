package com.example.lab.search;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Typed configuration, bound from the "lab" section of application.yml (every value comes from an environment variable). */
@ConfigurationProperties(prefix = "lab")
public record LabProperties(Elasticsearch elasticsearch, boolean seedOnStartup, Cache cache, Feed feed) {

	public record Elasticsearch(String url, String username, String password, String index, int shards, int replicas) {

		public boolean hasCredentials() {
			return username != null && !username.isBlank();
		}
	}

	public record Cache(Duration ttl) {
	}

	/** The inbound product feed (stands in for the PIM feed): one JSON product per message. */
	public record Feed(boolean enabled, String queue) {
	}
}
