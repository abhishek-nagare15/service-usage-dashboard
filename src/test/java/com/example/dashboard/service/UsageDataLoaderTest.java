package com.example.dashboard.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;

import com.example.dashboard.model.DashboardResponse.Summary;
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
		UsageDataLoader loader = load("["
				+ "{\"date\":\"2025-01-02\",\"service\":\" Billing \",\"region\":\"east\",\"requests\":90,\"errors\":2,\"p95_ms\":80,\"cost_usd\":4},"
				+ "{\"date\":\"2025-01-02\",\"service\":\"billing\",\"region\":\"east\",\"requests\":10,\"errors\":1,\"p95_ms\":40,\"cost_usd\":2},"
				+ "{\"date\":\"2025-01-02\",\"service\":\"billing\",\"region\":\"east\",\"requests\":10,\"errors\":1,\"p95_ms\":40,\"cost_usd\":2},"
				+ "{\"date\":\"2025-01-01\",\"service\":\"billing\",\"region\":\"east\",\"requests\":20,\"errors\":0,\"p95_ms\":50,\"cost_usd\":3}"
				+ "]");

		assertThat(loader.getRecords()).extracting(UsageRecord::getRequests).containsExactly(20L, 10L);
		assertThat(loader.getReport().getExactDuplicates()).isEqualTo(1);
		assertThat(loader.getReport().getQuarantinedRecords()).extracting(UsageRecord::getRequests).containsExactly(90L);
	}

	@Test
	void excludesMissingLatencyAndNegativeCostButPreservesOtherFields() throws IOException {
		UsageDataLoader loader = load("["
				+ "{\"date\":\"2025-02-01\",\"service\":\" Mail \",\"region\":\"west\",\"requests\":30,\"errors\":1,\"p95_ms\":null,\"cost_usd\":1.25},"
				+ "{\"date\":\"2025-02-03\",\"service\":\"mail\",\"region\":\"west\",\"requests\":50,\"errors\":2,\"p95_ms\":75,\"cost_usd\":-2}"
				+ "]");

		List<UsageRecord> rows = loader.getRecords();
		assertThat(rows).extracting(UsageRecord::getService).containsExactly("mail", "mail");
		assertThat(rows).extracting(UsageRecord::getRequests).containsExactly(30L, 50L);
		assertThat(rows).extracting(UsageRecord::getErrors).containsExactly(1L, 2L);
		assertThat(rows).extracting(UsageRecord::getP95Ms).containsExactly(null, 75);
		assertThat(rows).extracting(UsageRecord::getCostUsd).containsExactly(new BigDecimal("1.25"), null);
		Summary summary = new DashboardService(loader).getDashboard(null, null, null).getSummary();
		assertThat(summary.getWorstDailyP95Ms()).isEqualTo(75);
		assertThat(summary.getKnownCostUsd()).isEqualByComparingTo("1.25");
		assertThat(loader.getReport().getMissingLatencyValues()).isEqualTo(1);
		assertThat(loader.getReport().getNegativeCosts()).extracting(UsageRecord::getCostUsd).containsExactly(new BigDecimal("-2"));
		assertThat(loader.getReport().getMissingServiceDays()).containsExactly(new ServiceDay("mail", LocalDate.of(2025, 2, 2)));
	}

	@Test
	void rejectsMalformedCountsInsteadOfCoercingThemToZero() {
		String template = "[{\"date\":\"2025-01-01\",\"service\":\"mail\",\"region\":\"west\",%s}]";
		for (String fields : new String[] {
				"\"errors\":0", "\"requests\":1", "\"requests\":null,\"errors\":0",
				"\"requests\":1,\"errors\":2", "\"requests\":1.5,\"errors\":0"
		}) {
			assertThatThrownBy(() -> load(String.format(template, fields))).isInstanceOf(IOException.class);
		}
	}

	@Test
	void quarantinesBothConflictingRowsWithoutAUniqueCanonicalMatch() throws IOException {
		UsageDataLoader loader = load("["
				+ "{\"date\":\"2025-01-01\",\"service\":\"mail\",\"region\":\"east\",\"requests\":10,\"errors\":1},"
				+ "{\"date\":\"2025-01-01\",\"service\":\"mail\",\"region\":\"east\",\"requests\":11,\"errors\":1}"
				+ "]");
		assertThat(loader.getRecords()).isEmpty();
		assertThat(loader.getReport().getQuarantinedRecords()).hasSize(2);
		assertThat(loader.getReport().getMissingServiceDays()).hasSize(1);
	}
}
