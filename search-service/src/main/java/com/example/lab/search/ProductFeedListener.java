package com.example.lab.search;

import java.nio.charset.StandardCharsets;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import tools.jackson.databind.json.JsonMapper;

/**
 * The inbound feed: one JSON product per message on the import queue (this stands in for the PIM feed of a real
 * system). A message that cannot be processed is rejected without requeue, so it ends up in the dead-letter queue.
 */
@Component
@ConditionalOnProperty(name = "lab.feed.enabled", havingValue = "true", matchIfMissing = true)
public class ProductFeedListener {

	private static final Logger log = LoggerFactory.getLogger(ProductFeedListener.class);
	private static final JsonMapper JSON = JsonMapper.builder().build();

	private final ProductService service;

	public ProductFeedListener(ProductService service) {
		this.service = service;
	}

	@RabbitListener(queues = "${lab.feed.queue}")
	public void onMessage(Message message) {
		try {
			Product product = JSON.readValue(new String(message.getBody(), StandardCharsets.UTF_8), Product.class);
			Product saved = service.save(product);
			log.info("Feed: indexed product {}", saved.id());
		}
		catch (RuntimeException e) {
			log.warn("Feed: message rejected (dead-lettered): {}", e.toString());
			throw new AmqpRejectAndDontRequeueException("Cannot process product message", e);
		}
	}
}
