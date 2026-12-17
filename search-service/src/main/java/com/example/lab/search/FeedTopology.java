package com.example.lab.search;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The exchanges, queues and bindings of the feed, declared when the service connects to the broker (the lab broker
 * starts empty). Where the broker is managed by someone else, they would be created beforehand instead.
 */
@Configuration
@ConditionalOnProperty(name = "lab.feed.enabled", havingValue = "true", matchIfMissing = true)
public class FeedTopology {

	static final String DEAD_LETTER_EXCHANGE = "products.dlx";

	@Bean
	Queue importQueue(LabProperties properties) {
		return QueueBuilder.durable(properties.feed().queue())
				.deadLetterExchange(DEAD_LETTER_EXCHANGE)
				.deadLetterRoutingKey(properties.feed().queue())
				.build();
	}

	@Bean
	DirectExchange importExchange() {
		return new DirectExchange("products.import");
	}

	@Bean
	Binding importBinding(Queue importQueue, DirectExchange importExchange, LabProperties properties) {
		return BindingBuilder.bind(importQueue).to(importExchange).with(properties.feed().queue());
	}

	@Bean
	DirectExchange deadLetterExchange() {
		return new DirectExchange(DEAD_LETTER_EXCHANGE);
	}

	@Bean
	Queue deadLetterQueue(LabProperties properties) {
		return QueueBuilder.durable(properties.feed().queue() + ".dlq").build();
	}

	@Bean
	Binding deadLetterBinding(Queue deadLetterQueue, DirectExchange deadLetterExchange, LabProperties properties) {
		return BindingBuilder.bind(deadLetterQueue).to(deadLetterExchange).with(properties.feed().queue());
	}
}
