package com.example.lab.search;

import org.springframework.boot.health.contributor.AbstractHealthIndicator;
import org.springframework.boot.health.contributor.Health;
import org.springframework.stereotype.Component;

/** Part of the readiness group: the pod only gets traffic while the cluster answers and is not red. */
@Component("elasticsearchHealthIndicator")
public class ElasticsearchHealthIndicator extends AbstractHealthIndicator {

	private final ElasticsearchStore store;

	public ElasticsearchHealthIndicator(ElasticsearchStore store) {
		super("Elasticsearch health check failed");
		this.store = store;
	}

	@Override
	protected void doHealthCheck(Health.Builder builder) {
		String status = store.clusterStatus();
		if ("red".equals(status) || "unknown".equals(status)) {
			builder.down();
		}
		else {
			builder.up();
		}
		builder.withDetail("clusterStatus", status);
	}
}
