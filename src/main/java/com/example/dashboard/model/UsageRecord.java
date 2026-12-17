package com.example.dashboard.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Locale;

import com.fasterxml.jackson.annotation.JsonProperty;

public record UsageRecord(
		LocalDate date,
		String service,
		String region,
		@JsonProperty(required = true) long requests,
		@JsonProperty(required = true) long errors,
		@JsonProperty("p95_ms") Integer p95Ms,
		@JsonProperty("cost_usd") BigDecimal costUsd) {

	public UsageRecord {
		if (date == null || service == null || service.isBlank() || region == null || region.isBlank()) {
			throw new IllegalArgumentException("A usage record requires a date, service and region.");
		}
		if (requests < 0 || errors < 0 || errors > requests) {
			throw new IllegalArgumentException("Invalid request or error count for " + service + " on " + date);
		}
		if (p95Ms != null && p95Ms < 0) {
			throw new IllegalArgumentException("Negative latency for " + service + " on " + date);
		}
	}

	public String normalizedService() {
		return service.trim().toLowerCase(Locale.ROOT);
	}

	public boolean hasNegativeCost() {
		return costUsd != null && costUsd.signum() < 0;
	}

	public UsageRecord cleaned() {
		String name = normalizedService();
		if (service.equals(name) && !hasNegativeCost()) return this;
		return new UsageRecord(date, name, region, requests, errors, p95Ms, hasNegativeCost() ? null : costUsd);
	}
}
