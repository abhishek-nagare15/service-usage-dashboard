package com.example.dashboard.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;

import com.example.dashboard.model.DashboardResponse;
import com.example.dashboard.model.DashboardResponse.ServiceSummary;
import com.example.dashboard.model.DashboardResponse.Status;
import com.fasterxml.jackson.databind.ObjectMapper;

class DashboardServiceTest {

	private final List<String> rows = new ArrayList<>();

	private void add(String service, int day, int requests, int errors, Integer latency) {
		rows.add(String.format(Locale.ROOT,
				"{\"service\":\"%s\",\"date\":\"2025-01-%02d\",\"region\":\"east\","
						+ "\"requests\":%d,\"errors\":%d,\"p95_ms\":%s,\"cost_usd\":1}",
				service, day, requests, errors, latency));
	}

	private DashboardService dashboard() throws IOException {
		String json = "[" + String.join(",", rows) + "]";
		ByteArrayResource resource = new ByteArrayResource(json.getBytes(StandardCharsets.UTF_8));
		return new DashboardService(new UsageDataLoader(new ObjectMapper().findAndRegisterModules(), resource));
	}

	@Test
	void weightsErrorRateByRequestVolumeAndHandlesZeroTraffic() throws IOException {
		add("mail", 1, 100, 10, 30);
		add("mail", 2, 900, 0, 50);
		add("idle", 2, 0, 0, null);

		DashboardResponse result = dashboard().getDashboard(null, null, null);
		assertThat(result.getSummary().getErrorRatePercent()).isEqualTo(1.0);
		assertThat(result.getServices()).extracting(ServiceSummary::getErrorRatePercent)
				.containsExactly(null, 1.0);
	}

	@Test
	void comparesTwoWeeksAtInclusiveThresholdsEvenForASingleSelectedDay() throws IOException {
		for (int day = 1; day <= 14; day++) {
			boolean recent = day > 7;
			add("both", day, 200, recent ? 2 : 1, recent ? 130 : 100);
			add("errors", day, 200, recent ? 2 : 1, 100);
			add("latency", day, 200, 1, recent ? 130 : 100);
			add("steady", day, 200, 1, 100);
			if (day >= 3) {
				add("five", day, 200, 1, 100);
			}
			if (day >= 4) {
				add("four", day, 200, 1, 100);
			}
		}

		LocalDate end = LocalDate.of(2025, 1, 14);
		DashboardResponse result = dashboard().getDashboard(null, end, end);
		assertThat(result.getServices()).extracting(ServiceSummary::getStatus).containsExactly(
				Status.CRITICAL, Status.WORSENING, Status.STABLE,
				Status.INSUFFICIENT_DATA, Status.WORSENING, Status.STABLE);
	}

	@Test
	void handlesEmptyDatasetAndEmptySelectionWithoutInventingTotals() throws IOException {
		DashboardResponse empty = dashboard().getDashboard(null, null, null);
		assertThat(empty.getServices()).isEmpty();
		assertThat(empty.getTo()).isNull();
		assertThat(empty.getSummary().getTotalRequests()).isNull();

		add("mail", 1, 10, 1, null);
		LocalDate missing = LocalDate.of(2025, 1, 2);
		DashboardResponse result = dashboard().getDashboard(" MAIL ", missing, missing);
		assertThat(result.getAvailableServices()).containsExactly("mail");
		assertThat(result.getServices()).isEmpty();
		assertThat(result.getSummary().getKnownCostUsd()).isNull();
		assertThat(result.getSummary().getErrorRatePercent()).isNull();
	}

	@Test
	void detectsExactHalfPointIncreaseEvenWhenLatencyIsMissing() throws IOException {
		for (int day = 1; day <= 14; day++) {
			// 0.07% to 0.57% is exactly the threshold.
			add("mail", day, 10000, day > 7 ? 57 : 7, null);
			add("idle", day, 0, 0, null);
		}
		DashboardResponse result = dashboard().getDashboard(null, null, null);
		assertThat(result.getServices()).extracting(ServiceSummary::getStatus)
				.containsExactly(Status.INSUFFICIENT_DATA, Status.WORSENING);
		assertThat(result.getSummary().getWorstDailyP95Ms()).isNull();
	}
}
