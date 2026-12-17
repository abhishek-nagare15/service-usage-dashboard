package com.example.dashboard.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class DashboardResponse {
	private final LocalDate from;
	private final LocalDate to;
	private final LocalDate datasetStart;
	private final LocalDate datasetEnd;
	private final List<String> availableServices;
	private final Summary summary;
	private final List<ServiceSummary> services;
	private final DataQualityReport dataQuality;

	public DashboardResponse(
			LocalDate from,
			LocalDate to,
			LocalDate datasetStart,
			LocalDate datasetEnd,
			List<String> availableServices,
			Summary summary,
			List<ServiceSummary> services,
			DataQualityReport dataQuality) {
		this.from = from;
		this.to = to;
		this.datasetStart = datasetStart;
		this.datasetEnd = datasetEnd;
		this.availableServices = Collections.unmodifiableList(new ArrayList<>(availableServices));
		this.summary = summary;
		this.services = Collections.unmodifiableList(new ArrayList<>(services));
		this.dataQuality = dataQuality;
	}

	public LocalDate getFrom() {
		return from;
	}

	public LocalDate getTo() {
		return to;
	}

	public LocalDate getDatasetStart() {
		return datasetStart;
	}

	public LocalDate getDatasetEnd() {
		return datasetEnd;
	}

	public List<String> getAvailableServices() {
		return availableServices;
	}

	public Summary getSummary() {
		return summary;
	}

	public List<ServiceSummary> getServices() {
		return services;
	}

	public DataQualityReport getDataQuality() {
		return dataQuality;
	}

	public static final class Summary {
		private final Long totalRequests;
		private final Long totalErrors;
		private final Double errorRatePercent;
		private final Integer worstDailyP95Ms;
		private final String worstDailyP95Service;
		private final LocalDate worstDailyP95Date;
		private final BigDecimal knownCostUsd;

		public Summary(
				Long totalRequests,
				Long totalErrors,
				Double errorRatePercent,
				Integer worstDailyP95Ms,
				String worstDailyP95Service,
				LocalDate worstDailyP95Date,
				BigDecimal knownCostUsd) {
			this.totalRequests = totalRequests;
			this.totalErrors = totalErrors;
			this.errorRatePercent = errorRatePercent;
			this.worstDailyP95Ms = worstDailyP95Ms;
			this.worstDailyP95Service = worstDailyP95Service;
			this.worstDailyP95Date = worstDailyP95Date;
			this.knownCostUsd = knownCostUsd;
		}

		public Long getTotalRequests() {
			return totalRequests;
		}

		public Long getTotalErrors() {
			return totalErrors;
		}

		public Double getErrorRatePercent() {
			return errorRatePercent;
		}

		public Integer getWorstDailyP95Ms() {
			return worstDailyP95Ms;
		}

		public String getWorstDailyP95Service() {
			return worstDailyP95Service;
		}

		public LocalDate getWorstDailyP95Date() {
			return worstDailyP95Date;
		}

		public BigDecimal getKnownCostUsd() {
			return knownCostUsd;
		}
	}

	public static final class ServiceSummary {
		private final String service;
		private final long totalRequests;
		private final long totalErrors;
		private final Double errorRatePercent;
		private final Integer worstDailyP95Ms;
		private final Double averageDailyP95Ms;
		private final BigDecimal knownCostUsd;
		private final Status status;

		public ServiceSummary(
				String service,
				long totalRequests,
				long totalErrors,
				Double errorRatePercent,
				Integer worstDailyP95Ms,
				Double averageDailyP95Ms,
				BigDecimal knownCostUsd,
				Status status) {
			this.service = service;
			this.totalRequests = totalRequests;
			this.totalErrors = totalErrors;
			this.errorRatePercent = errorRatePercent;
			this.worstDailyP95Ms = worstDailyP95Ms;
			this.averageDailyP95Ms = averageDailyP95Ms;
			this.knownCostUsd = knownCostUsd;
			this.status = status;
		}

		public String getService() {
			return service;
		}

		public long getTotalRequests() {
			return totalRequests;
		}

		public long getTotalErrors() {
			return totalErrors;
		}

		public Double getErrorRatePercent() {
			return errorRatePercent;
		}

		public Integer getWorstDailyP95Ms() {
			return worstDailyP95Ms;
		}

		public Double getAverageDailyP95Ms() {
			return averageDailyP95Ms;
		}

		public BigDecimal getKnownCostUsd() {
			return knownCostUsd;
		}

		public Status getStatus() {
			return status;
		}
	}

	public enum Status {
		CRITICAL, WORSENING, STABLE, INSUFFICIENT_DATA
	}
}
