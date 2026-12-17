package com.example.lab.search;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import tools.jackson.databind.json.JsonMapper;

/**
 * Talks to Elasticsearch over its REST API. No Elasticsearch client library on purpose: nothing in the service
 * depends on the client version, so the server version can move without a code change.
 */
@Component
public class ElasticsearchStore {

	private static final Logger log = LoggerFactory.getLogger(ElasticsearchStore.class);
	private static final ParameterizedTypeReference<Map<String, Object>> MAP = new ParameterizedTypeReference<>() {
	};
	private static final JsonMapper JSON = JsonMapper.builder().build();

	private final RestClient http;
	private final String alias;
	private final int shards;
	private final int replicas;
	private final AtomicBoolean indexReady = new AtomicBoolean(false);

	public ElasticsearchStore(LabProperties properties) {
		LabProperties.Elasticsearch es = properties.elasticsearch();
		this.alias = es.index();
		this.shards = es.shards();
		this.replicas = es.replicas();

		HttpClient client = HttpClient.newBuilder()
				.version(HttpClient.Version.HTTP_1_1)
				.connectTimeout(Duration.ofSeconds(2))
				.build();
		JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(client);
		factory.setReadTimeout(Duration.ofSeconds(5));

		RestClient.Builder builder = RestClient.builder().baseUrl(es.url()).requestFactory(factory);
		if (es.hasCredentials()) {
			builder.defaultHeaders(headers -> headers.setBasicAuth(es.username(), es.password()));
		}
		this.http = builder.build();
	}

	/** Creates products-v1 behind the alias when it does not exist yet. Safe to call from several pods at once. */
	public void ensureIndex() {
		if (indexReady.get()) {
			return;
		}
		try {
			http.head().uri("/_alias/{alias}", alias).retrieve().toBodilessEntity();
			indexReady.set(true);
			return;
		}
		catch (HttpClientErrorException.NotFound notFound) {
			// not there yet: create it below
		}
		try {
			http.put().uri("/{index}", alias + "-v1")
					.contentType(MediaType.APPLICATION_JSON)
					.body(SearchQueries.indexDefinition(alias, shards, replicas))
					.retrieve().toBodilessEntity();
			log.info("Created index {}-v1 behind alias {} ({} shards, {} replicas)", alias, alias, shards, replicas);
		}
		catch (HttpClientErrorException.BadRequest badRequest) {
			if (!badRequest.getResponseBodyAsString().contains("resource_already_exists_exception")) {
				throw badRequest;
			}
			// another pod created it first
		}
		indexReady.set(true);
	}

	public void index(Product product) {
		ensureIndex();
		http.put().uri("/{alias}/_doc/{id}?refresh=wait_for", alias, product.id())
				.contentType(MediaType.APPLICATION_JSON)
				.body(product)
				.retrieve().toBodilessEntity();
	}

	/** One bulk request; returns how many documents were rejected. */
	public int bulk(List<Product> products) {
		if (products.isEmpty()) {
			return 0;
		}
		ensureIndex();
		StringBuilder ndjson = new StringBuilder();
		for (Product product : products) {
			ndjson.append(JSON.writeValueAsString(Map.of("index", Map.of("_index", alias, "_id", product.id())))).append('\n');
			ndjson.append(JSON.writeValueAsString(product)).append('\n');
		}
		Map<String, Object> response = http.post().uri("/_bulk?refresh=wait_for")
				.contentType(MediaType.parseMediaType("application/x-ndjson"))
				.body(ndjson.toString())
				.retrieve().body(MAP);
		return Boolean.TRUE.equals(response == null ? null : response.get("errors")) ? failedItems(response) : 0;
	}

	public Optional<Product> get(String id) {
		try {
			Map<String, Object> response = http.get().uri("/{alias}/_doc/{id}", alias, id).retrieve().body(MAP);
			return Optional.ofNullable(response).map(r -> toProduct(id, r.get("_source")));
		}
		catch (HttpClientErrorException.NotFound notFound) {
			return Optional.empty();
		}
	}

	public SearchResult search(String text, int page, int size) {
		ensureIndex();
		Map<String, Object> body = SearchQueries.search(text, page, size);
		Map<String, Object> response = http.post().uri("/{alias}/_search", alias)
				.contentType(MediaType.APPLICATION_JSON)
				.body(body)
				.retrieve().body(MAP);

		Map<String, Object> hits = asMap(response == null ? null : response.get("hits"));
		long total = ((Number) asMap(hits.get("total")).getOrDefault("value", 0)).longValue();
		List<Product> items = new ArrayList<>();
		for (Object hit : (List<?>) hits.getOrDefault("hits", List.of())) {
			Map<String, Object> entry = asMap(hit);
			items.add(toProduct((String) entry.get("_id"), entry.get("_source")));
		}
		return new SearchResult(items, total, (Integer) body.get("from") / (Integer) body.get("size"), (Integer) body.get("size"));
	}

	public long count() {
		ensureIndex();
		Map<String, Object> response = http.get().uri("/{alias}/_count", alias).retrieve().body(MAP);
		return response == null ? 0 : ((Number) response.getOrDefault("count", 0)).longValue();
	}

	/** Cluster status: green, yellow or red (used by the readiness probe). */
	public String clusterStatus() {
		Map<String, Object> response = http.get().uri("/_cluster/health").retrieve().body(MAP);
		return response == null ? "unknown" : String.valueOf(response.get("status"));
	}

	private static Product toProduct(String id, Object source) {
		return JSON.convertValue(asMap(source), Product.class).withId(id);
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> asMap(Object value) {
		return value instanceof Map<?, ?> map ? (Map<String, Object>) map : Map.of();
	}

	private static int failedItems(Map<String, Object> response) {
		int failed = 0;
		for (Object item : (List<?>) response.getOrDefault("items", List.of())) {
			Map<String, Object> action = asMap(asMap(item).get("index"));
			if (action.get("error") != null) {
				failed++;
				log.warn("Bulk item rejected: {}", action.get("error"));
			}
		}
		return failed;
	}
}
