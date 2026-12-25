package com.sangyunpark99.dropx.payment.external;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "pg")
public record PgProperties(String baseUrl, Duration connectTimeout, Duration readTimeout) {
}