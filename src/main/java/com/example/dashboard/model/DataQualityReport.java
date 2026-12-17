package com.example.dashboard.model;

import java.time.LocalDate;
import java.util.List;

public record DataQualityReport(
		int rawRecords,
		int acceptedRecords,
		int uniqueServices,
		int exactDuplicates,
		List<UsageRecord> quarantinedRecords,
		int missingLatencyValues,
		List<UsageRecord> negativeCosts,
		List<ServiceDay> missingServiceDays) {

	public record ServiceDay(String service, LocalDate date) {}
}
