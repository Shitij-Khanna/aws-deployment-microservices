package com.example.lab.search;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Creates the index (and, when SEED_ON_STARTUP=true and the index is empty, loads the sample products) in the
 * background, so the pod starts even when Elasticsearch is not reachable yet. The index is also created lazily on
 * the first write, so this is only a head start.
 */
@Component
public class IndexInitializer implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(IndexInitializer.class);
	private static final int ATTEMPTS = 30;
	private static final long WAIT_MILLIS = 2000;

	private final ElasticsearchStore store;
	private final boolean seed;

	public IndexInitializer(ElasticsearchStore store, LabProperties properties) {
		this.store = store;
		this.seed = properties.seedOnStartup();
	}

	@Override
	public void run(ApplicationArguments args) {
		Thread.ofVirtual().name("index-init").start(this::initialise);
	}

	private void initialise() {
		for (int attempt = 1; attempt <= ATTEMPTS; attempt++) {
			try {
				store.ensureIndex();
				if (seed && store.count() == 0) {
					int indexed = store.bulk(SampleProducts.all());
					log.info("Seeded {} sample products", indexed);
				}
				return;
			}
			catch (RuntimeException e) {
				log.warn("Index initialisation attempt {}/{} failed: {}", attempt, ATTEMPTS, e.toString());
				try {
					Thread.sleep(WAIT_MILLIS);
				}
				catch (InterruptedException interrupted) {
					Thread.currentThread().interrupt();
					return;
				}
			}
		}
		log.error("Index initialisation gave up; the index is created on the first write instead");
	}
}
