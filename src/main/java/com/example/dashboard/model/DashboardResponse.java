package com.example.dashboard.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record DashboardResponse(
		LocalDate from, LocalDate to,
		LocalDate datasetStart, LocalDate datasetEnd,
		List<String> availableServices,
		Summary summary,
		List<ServiceSummary> services,
		DataQualityReport dataQuality) {

	public record Summary(
			Long totalRequests, Long totalErrors, Double errorRatePercent,
			Integer worstDailyP95Ms, String worstDailyP95Service, LocalDate worstDailyP95Date,
			BigDecimal knownCostUsd) {}

	public record ServiceSummary(
			String service, long totalRequests, long totalErrors, Double errorRatePercent,
			Integer worstDailyP95Ms, Double averageDailyP95Ms, BigDecimal knownCostUsd,
			Status status) {}

	public enum Status {
		CRITICAL, WORSENING, STABLE, INSUFFICIENT_DATA
	}
}
