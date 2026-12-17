package com.example.dashboard.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Objects;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;

public final class UsageRecord {
	private final LocalDate date;
	private final String service;
	private final String region;
	private final long requests;
	private final long errors;
	private final Integer p95Ms;
	private final BigDecimal costUsd;

	@JsonCreator
	public UsageRecord(
			@JsonProperty("date") LocalDate date,
			@JsonProperty("service") String service,
			@JsonProperty("region") String region,
			@JsonProperty(value = "requests", required = true) long requests,
			@JsonProperty(value = "errors", required = true) long errors,
			@JsonProperty("p95_ms") Integer p95Ms,
			@JsonProperty("cost_usd") BigDecimal costUsd) {
		if (date == null || isBlank(service) || isBlank(region)) {
			throw new IllegalArgumentException("A usage record requires a date, service and region.");
		}
		if (requests < 0 || errors < 0 || errors > requests) {
			throw new IllegalArgumentException("Invalid request or error count for " + service + " on " + date);
		}
		if (p95Ms != null && p95Ms < 0) {
			throw new IllegalArgumentException("Negative latency for " + service + " on " + date);
		}
		this.date = date;
		this.service = service;
		this.region = region;
		this.requests = requests;
		this.errors = errors;
		this.p95Ms = p95Ms;
		this.costUsd = costUsd;
	}

	private static boolean isBlank(String value) {
		return value == null || value.codePoints().allMatch(Character::isWhitespace);
	}

	public LocalDate getDate() {
		return date;
	}

	public String getService() {
		return service;
	}

	public String getRegion() {
		return region;
	}

	public long getRequests() {
		return requests;
	}

	public long getErrors() {
		return errors;
	}

	@JsonProperty("p95_ms")
	public Integer getP95Ms() {
		return p95Ms;
	}

	@JsonProperty("cost_usd")
	public BigDecimal getCostUsd() {
		return costUsd;
	}

	@Override
	public boolean equals(Object obj) {
		if (this == obj) return true;
		if (!(obj instanceof UsageRecord)) return false;
		UsageRecord other = (UsageRecord) obj;
		return Objects.equals(date, other.date)
				&& Objects.equals(service, other.service)
				&& Objects.equals(region, other.region)
				&& requests == other.requests
				&& errors == other.errors
				&& Objects.equals(p95Ms, other.p95Ms)
				&& Objects.equals(costUsd, other.costUsd);
	}

	@Override
	public int hashCode() {
		return Objects.hash(date, service, region, requests, errors, p95Ms, costUsd);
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
