package com.example.dashboard.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;

import com.example.dashboard.model.DataQualityReport.ServiceDay;
import com.example.dashboard.model.UsageRecord;
import com.fasterxml.jackson.databind.ObjectMapper;

class UsageDataLoaderTest {

	private UsageDataLoader load(String json) throws IOException {
		ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
		return new UsageDataLoader(mapper, new ByteArrayResource(json.getBytes(StandardCharsets.UTF_8)));
	}

	@Test
	void removesDuplicatesAndKeepsTheCanonicalRecord() throws IOException {
		UsageDataLoader loader = load("""
				[
					{"date":"2025-01-02","service":" Billing ","region":"east","requests":90,"errors":2,"p95_ms":80,"cost_usd":4},
					{"date":"2025-01-02","service":"billing","region":"east","requests":10,"errors":1,"p95_ms":40,"cost_usd":2},
					{"date":"2025-01-02","service":"billing","region":"east","requests":10,"errors":1,"p95_ms":40,"cost_usd":2},
					{"date":"2025-01-01","service":"billing","region":"east","requests":20,"errors":0,"p95_ms":50,"cost_usd":3}
				]
				""");

		assertThat(loader.getRecords()).extracting(UsageRecord::requests).containsExactly(20L, 10L);
		assertThat(loader.getReport().exactDuplicates()).isEqualTo(1);
		assertThat(loader.getReport().quarantinedRecords()).extracting(UsageRecord::requests).containsExactly(90L);
	}

	@Test
	void excludesMissingLatencyAndNegativeCostButPreservesOtherFields() throws IOException {
		UsageDataLoader loader = load("""
				[
					{"date":"2025-02-01","service":" Mail ","region":"west","requests":30,"errors":1,"p95_ms":null,"cost_usd":1.25},
					{"date":"2025-02-03","service":"mail","region":"west","requests":50,"errors":2,"p95_ms":75,"cost_usd":-2}
				]
				""");

		var rows = loader.getRecords();
		assertThat(rows).extracting(UsageRecord::service).containsExactly("mail", "mail");
		assertThat(rows).extracting(UsageRecord::requests).containsExactly(30L, 50L);
		assertThat(rows).extracting(UsageRecord::errors).containsExactly(1L, 2L);
		assertThat(rows).extracting(UsageRecord::p95Ms).containsExactly(null, 75);
		assertThat(rows).extracting(UsageRecord::costUsd).containsExactly(new BigDecimal("1.25"), null);
		var summary = new DashboardService(loader).getDashboard(null, null, null).summary();
		assertThat(summary.worstDailyP95Ms()).isEqualTo(75);
		assertThat(summary.knownCostUsd()).isEqualByComparingTo("1.25");
		assertThat(loader.getReport().missingLatencyValues()).isEqualTo(1);
		assertThat(loader.getReport().negativeCosts()).extracting(UsageRecord::costUsd).containsExactly(new BigDecimal("-2"));
		assertThat(loader.getReport().missingServiceDays()).containsExactly(new ServiceDay("mail", LocalDate.of(2025, 2, 2)));
	}

	@Test
	void rejectsMalformedCountsInsteadOfCoercingThemToZero() {
		String template = """
				[{"date":"2025-01-01","service":"mail","region":"west",%s}]
				""";
		for (String fields : new String[] {
				"\"errors\":0", "\"requests\":1", "\"requests\":null,\"errors\":0",
				"\"requests\":1,\"errors\":2", "\"requests\":1.5,\"errors\":0"
		}) {
			assertThatThrownBy(() -> load(template.formatted(fields))).isInstanceOf(IOException.class);
		}
	}

	@Test
	void quarantinesBothConflictingRowsWithoutAUniqueCanonicalMatch() throws IOException {
		var loader = load("""
				[
					{"date":"2025-01-01","service":"mail","region":"east","requests":10,"errors":1},
					{"date":"2025-01-01","service":"mail","region":"east","requests":11,"errors":1}
				]
				""");
		assertThat(loader.getRecords()).isEmpty();
		assertThat(loader.getReport().quarantinedRecords()).hasSize(2);
		assertThat(loader.getReport().missingServiceDays()).hasSize(1);
	}
}
