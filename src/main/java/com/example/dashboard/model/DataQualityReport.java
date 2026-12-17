package com.example.dashboard.model;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

public final class DataQualityReport {
	private final int rawRecords;
	private final int acceptedRecords;
	private final int uniqueServices;
	private final int exactDuplicates;
	private final List<UsageRecord> quarantinedRecords;
	private final int missingLatencyValues;
	private final List<UsageRecord> negativeCosts;
	private final List<ServiceDay> missingServiceDays;

	public DataQualityReport(
			int rawRecords,
			int acceptedRecords,
			int uniqueServices,
			int exactDuplicates,
			List<UsageRecord> quarantinedRecords,
			int missingLatencyValues,
			List<UsageRecord> negativeCosts,
			List<ServiceDay> missingServiceDays) {
		this.rawRecords = rawRecords;
		this.acceptedRecords = acceptedRecords;
		this.uniqueServices = uniqueServices;
		this.exactDuplicates = exactDuplicates;
		this.quarantinedRecords = Collections.unmodifiableList(new ArrayList<>(quarantinedRecords));
		this.missingLatencyValues = missingLatencyValues;
		this.negativeCosts = Collections.unmodifiableList(new ArrayList<>(negativeCosts));
		this.missingServiceDays = Collections.unmodifiableList(new ArrayList<>(missingServiceDays));
	}

	public int getRawRecords() {
		return rawRecords;
	}

	public int getAcceptedRecords() {
		return acceptedRecords;
	}

	public int getUniqueServices() {
		return uniqueServices;
	}

	public int getExactDuplicates() {
		return exactDuplicates;
	}

	public List<UsageRecord> getQuarantinedRecords() {
		return quarantinedRecords;
	}

	public int getMissingLatencyValues() {
		return missingLatencyValues;
	}

	public List<UsageRecord> getNegativeCosts() {
		return negativeCosts;
	}

	public List<ServiceDay> getMissingServiceDays() {
		return missingServiceDays;
	}

	public static final class ServiceDay {
		private final String service;
		private final LocalDate date;

		public ServiceDay(
				String service,
				LocalDate date) {
			this.service = service;
			this.date = date;
		}

		public String getService() {
			return service;
		}

		public LocalDate getDate() {
			return date;
		}

		@Override
		public boolean equals(Object obj) {
			if (this == obj) return true;
			if (!(obj instanceof ServiceDay)) return false;
			ServiceDay other = (ServiceDay) obj;
			return Objects.equals(service, other.service)
					&& Objects.equals(date, other.date);
		}

		@Override
		public int hashCode() {
			return Objects.hash(service, date);
		}

		@Override
		public String toString() {
			return service + " on " + date;
		}
	}
}
