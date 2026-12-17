package com.example.dashboard.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import org.springframework.stereotype.Service;

import com.example.dashboard.model.DashboardResponse;
import com.example.dashboard.model.DashboardResponse.ServiceSummary;
import com.example.dashboard.model.DashboardResponse.Status;
import com.example.dashboard.model.DashboardResponse.Summary;
import com.example.dashboard.model.UsageRecord;

@Service
public class DashboardService {

	// Operational heuristics only. These thresholds do not represent service SLAs.
	private static final int MIN_VALID_DAYS = 5;
	private static final BigDecimal ERROR_INCREASE_POINTS = new BigDecimal("0.5");
	private static final long LATENCY_INCREASE_PERCENT = 30;

	private final UsageDataLoader loader;
	private final Map<String, List<UsageRecord>> historyByService;
	private final List<String> available;

	public DashboardService(UsageDataLoader loader) {
		this.loader = loader;
		Map<String, List<UsageRecord>> grouped = new TreeMap<>();
		for (UsageRecord row : loader.getRecords()) {
			grouped.computeIfAbsent(row.getService(), key -> new ArrayList<>()).add(row);
		}
		grouped.replaceAll((name, rows) -> Collections.unmodifiableList(rows));
		historyByService = Collections.unmodifiableMap(grouped);
		available = Collections.unmodifiableList(new ArrayList<>(grouped.keySet()));
	}

	public DashboardResponse getDashboard(String service, LocalDate from, LocalDate to) {
		List<UsageRecord> records = loader.getRecords();
		String filter = service == null ? "" : service.trim().toLowerCase(Locale.ROOT);
		if (!filter.isEmpty() && !historyByService.containsKey(filter)) {
			throw new IllegalArgumentException("Unknown service.");
		}

		// The loader returns observations in chronological order.
		LocalDate first = records.isEmpty() ? null : records.get(0).getDate();
		LocalDate last = records.isEmpty() ? null : records.get(records.size() - 1).getDate();
		LocalDate end = to == null ? last : to;
		LocalDate start = from == null && end != null ? end.minusDays(6) : from;
		if (start != null && end != null && start.isAfter(end)) {
			throw new IllegalArgumentException("The from date must be on or before the to date.");
		}

		List<ServiceSummary> services = new ArrayList<>();
		Totals overall = new Totals();
		for (String name : filter.isEmpty() ? available : Collections.singletonList(filter)) {
			List<UsageRecord> history = historyByService.get(name);
			Totals selected = new Totals();
			for (UsageRecord row : history) {
				if (row.getDate().isAfter(end)) break;
				if (row.getDate().isBefore(start)) continue;
				selected.add(row);
			}
			if (selected.empty) continue;
			overall.merge(selected);
			services.add(new ServiceSummary(name, selected.requests, selected.errors, selected.errorRate(),
					selected.worstLatency(), selected.averageLatency(), selected.cost, status(history, end)));
		}
		return new DashboardResponse(start, end, first, last, available, overall.summary(), services, loader.getReport());
	}

	// Mutable only within one request. Null cost and latency mean no valid observations.
	private static class Totals {
		boolean empty = true;
		long requests;
		long errors;
		long latencySum;
		int latencyCount;
		UsageRecord worst;
		BigDecimal cost;

		void add(UsageRecord row) {
			if (row.getP95Ms() != null) {
				latencySum += row.getP95Ms();
				latencyCount++;
			}
			addSummary(row.getRequests(), row.getErrors(), row.getCostUsd(), row);
		}

		void merge(Totals other) {
			latencySum += other.latencySum;
			latencyCount += other.latencyCount;
			addSummary(other.requests, other.errors, other.cost, other.worst);
		}

		private void addSummary(long volume, long failures, BigDecimal amount, UsageRecord peak) {
			empty = false;
			requests += volume;
			errors += failures;
			if (amount != null) cost = cost == null ? amount : cost.add(amount);
			if (peak != null && peak.getP95Ms() != null && (worst == null || peak.getP95Ms() > worst.getP95Ms())) {
				worst = peak;
			}
		}

		Double errorRate() {
			return requests == 0 ? null : 100.0 * errors / requests;
		}

		Double averageLatency() {
			return latencyCount == 0 ? null : (double) latencySum / latencyCount;
		}

		Integer worstLatency() {
			return worst == null ? null : worst.getP95Ms();
		}

		Summary summary() {
			return new Summary(empty ? null : requests, empty ? null : errors, errorRate(), worstLatency(),
					worst == null ? null : worst.getService(), worst == null ? null : worst.getDate(), cost);
		}
	}

	private static class Window {
		final Set<LocalDate> trafficDays = new HashSet<>();
		final Set<LocalDate> latencyDays = new HashSet<>();
		long requests;
		long errors;
		long latencySum;
		int latencyCount;

		void add(UsageRecord row) {
			if (row.getRequests() > 0) {
				trafficDays.add(row.getDate());
				requests += row.getRequests();
				errors += row.getErrors();
			}
			if (row.getP95Ms() != null) {
				latencyDays.add(row.getDate());
				latencySum += row.getP95Ms();
				latencyCount++;
			}
		}

		// Compare percentages without rounding either rate at the inclusive threshold.
		boolean errorRateIncreased(Window previous) {
			BigDecimal currentVolume = BigDecimal.valueOf(requests);
			BigDecimal previousVolume = BigDecimal.valueOf(previous.requests);
			BigDecimal difference = BigDecimal.valueOf(errors).multiply(previousVolume)
					.subtract(BigDecimal.valueOf(previous.errors).multiply(currentVolume));
			return difference.movePointRight(2).compareTo(
					ERROR_INCREASE_POINTS.multiply(previousVolume).multiply(currentVolume)) >= 0;
		}
	}

	private Status status(List<UsageRecord> history, LocalDate end) {
		LocalDate start = end.minusDays(6);
		LocalDate previousStart = start.minusDays(7);
		Window current = new Window();
		Window previous = new Window();
		for (UsageRecord row : history) {
			if (row.getDate().isAfter(end)) break;
			if (row.getDate().isBefore(previousStart)) continue;
			Window week = row.getDate().isBefore(start) ? previous : current;
			week.add(row);
		}

		boolean hasRates = current.trafficDays.size() >= MIN_VALID_DAYS && previous.trafficDays.size() >= MIN_VALID_DAYS;
		boolean hasLatency = current.latencyDays.size() >= MIN_VALID_DAYS
				&& previous.latencyDays.size() >= MIN_VALID_DAYS && previous.latencySum > 0;
		boolean moreErrors = hasRates && current.errorRateIncreased(previous);
		boolean slower = hasLatency && current.latencySum * previous.latencyCount * 100
				>= previous.latencySum * current.latencyCount * (100 + LATENCY_INCREASE_PERCENT);

		if (moreErrors && slower) {
			return Status.CRITICAL;
		}
		if (moreErrors || slower) {
			return Status.WORSENING;
		}
		return hasRates && hasLatency ? Status.STABLE : Status.INSUFFICIENT_DATA;
	}
}
