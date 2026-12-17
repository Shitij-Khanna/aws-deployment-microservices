package com.example.lab.search;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Builds the Elasticsearch request bodies (plain maps, serialized to JSON by the HTTP client). */
final class SearchQueries {

	static final int MAX_PAGE_SIZE = 100;

	private SearchQueries() {
	}

	/** Index settings and mapping; shards and replicas come from the environment (1/0 locally, 2/1 on the 2 node cluster). */
	static Map<String, Object> indexDefinition(String alias, int shards, int replicas) {
		Map<String, Object> text = Map.of("type", "text", "fields", Map.of("keyword", Map.of("type", "keyword", "ignore_above", 256)));
		Map<String, Object> properties = new LinkedHashMap<>();
		properties.put("id", Map.of("type", "keyword"));
		properties.put("name", text);
		properties.put("author", text);
		properties.put("description", Map.of("type", "text"));
		properties.put("price", Map.of("type", "scaled_float", "scaling_factor", 100));
		properties.put("category", Map.of("type", "keyword"));

		Map<String, Object> definition = new LinkedHashMap<>();
		definition.put("settings", Map.of("number_of_shards", shards, "number_of_replicas", replicas));
		definition.put("mappings", Map.of("dynamic", "strict", "properties", properties));
		definition.put("aliases", Map.of(alias, Map.of()));
		return definition;
	}

	/** An empty text lists everything by name; otherwise a typo tolerant match on name, author and description. */
	static Map<String, Object> search(String text, int page, int size) {
		int safePage = Math.max(page, 0);
		int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);

		Map<String, Object> query = (text == null || text.isBlank())
				? Map.of("match_all", Map.of())
				: Map.of("multi_match", Map.of(
						"query", text.trim(),
						"fields", List.of("name^3", "author^2", "description"),
						"fuzziness", "AUTO"));

		Map<String, Object> body = new LinkedHashMap<>();
		body.put("query", query);
		body.put("from", safePage * safeSize);
		body.put("size", safeSize);
		body.put("sort", List.of("_score", Map.of("name.keyword", "asc")));
		body.put("track_total_hits", true);
		return body;
	}
}
