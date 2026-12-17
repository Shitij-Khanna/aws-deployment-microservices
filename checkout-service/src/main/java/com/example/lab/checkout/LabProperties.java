package com.example.lab.checkout;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Where the other services are: a Kubernetes Service name in the cluster, a container name in docker-compose. */
@ConfigurationProperties(prefix = "lab")
public record LabProperties(String searchServiceUrl, String accountServiceUrl) {
}
