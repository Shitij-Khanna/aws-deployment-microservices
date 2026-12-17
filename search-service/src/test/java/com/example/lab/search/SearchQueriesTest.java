package com.example.lab.search;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;

class SearchQueriesTest {

	@Test
	void blankTextListsEverything() {
		Map<String, Object> body = SearchQueries.search("  ", 0, 20);

		assertThat(asMap(body.get("query"))).containsKey("match_all");
	}

	@Test
	void textIsMatchedOnNameAuthorAndDescriptionWithTypoTolerance() {
		Map<String, Object> body = SearchQueries.search(" harbour ", 2, 10);

		Map<?, ?> multiMatch = (Map<?, ?>) ((Map<?, ?>) body.get("query")).get("multi_match");
		assertThat(multiMatch.get("query")).isEqualTo("harbour");
		assertThat(multiMatch.get("fuzziness")).isEqualTo("AUTO");
		assertThat(body.get("from")).isEqualTo(20);
		assertThat(body.get("size")).isEqualTo(10);
	}

	@Test
	void pageSizeIsCappedAndNegativePagesStartAtZero() {
		Map<String, Object> body = SearchQueries.search("x", -5, 10_000);

		assertThat(body.get("size")).isEqualTo(SearchQueries.MAX_PAGE_SIZE);
		assertThat(body.get("from")).isEqualTo(0);
	}

	@Test
	void indexDefinitionUsesTheConfiguredShardsAndReplicasAndTheAlias() {
		Map<String, Object> definition = SearchQueries.indexDefinition("products", 2, 1);

		Map<?, ?> settings = (Map<?, ?>) definition.get("settings");
		assertThat(settings.get("number_of_shards")).isEqualTo(2);
		assertThat(settings.get("number_of_replicas")).isEqualTo(1);
		assertThat(asMap(definition.get("aliases"))).containsKey("products");
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> asMap(Object value) {
		return (Map<String, Object>) value;
	}
}
