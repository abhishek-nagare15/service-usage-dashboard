package com.example.dashboard.service;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

import com.example.dashboard.model.DataQualityReport;
import com.example.dashboard.model.DataQualityReport.ServiceDay;
import com.example.dashboard.model.UsageRecord;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;

@Component
public class UsageDataLoader {

	private static final Logger log = LoggerFactory.getLogger(UsageDataLoader.class);

	private record ObservationKey(LocalDate date, String service, String region) {}

	private final List<UsageRecord> records;
	private final DataQualityReport report;

	public UsageDataLoader(ObjectMapper mapper,
			@Value("classpath:data/service-usage.json") Resource resource) throws IOException {
		List<UsageRecord> raw;
		try (InputStream input = resource.getInputStream()) {
			raw = mapper.readerFor(new TypeReference<List<UsageRecord>>() {})
					.with(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
					.without(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
					.readValue(input);
		}
		if (raw == null || raw.contains(null)) {
			throw new IOException("Expected a JSON array of non-null usage records.");
		}

		List<UsageRecord> distinct = raw.stream().distinct().toList();
		Map<ObservationKey, List<UsageRecord>> groups = new LinkedHashMap<>();
		Set<String> services = new TreeSet<>();
		for (UsageRecord row : distinct) {
			String service = row.normalizedService();
			services.add(service);
			ObservationKey key = new ObservationKey(row.date(), service, row.region());
			groups.computeIfAbsent(key, ignored -> new ArrayList<>()).add(row);
		}

		List<UsageRecord> accepted = new ArrayList<>();
		List<UsageRecord> quarantined = new ArrayList<>();
		List<UsageRecord> negativeCosts = new ArrayList<>();
		int missingLatency = 0;

		for (List<UsageRecord> group : groups.values()) {
			UsageRecord selected = selectRecord(group);
			if (group.size() > 1) {
				for (UsageRecord row : group) {
					if (!row.equals(selected)) quarantined.add(row);
				}
			}
			if (selected == null) {
				continue;
			}
			if (selected.p95Ms() == null) {
				missingLatency++;
			}
			if (selected.hasNegativeCost()) {
				negativeCosts.add(selected);
			}
			accepted.add(selected.cleaned());
		}

		accepted.sort(Comparator.comparing(UsageRecord::date));
		records = List.copyOf(accepted);
		report = new DataQualityReport(raw.size(), records.size(), services.size(),
				raw.size() - distinct.size(), List.copyOf(quarantined), missingLatency,
				List.copyOf(negativeCosts), findMissingDays(raw, services));

		log.info("Usage data: {} raw, {} accepted, {} services, {} exact duplicates, "
				+ "{} conflicts, {} missing latencies, {} negative costs, {} missing service-days: {}",
				report.rawRecords(), report.acceptedRecords(), report.uniqueServices(),
				report.exactDuplicates(), report.quarantinedRecords().size(), report.missingLatencyValues(),
				report.negativeCosts().size(), report.missingServiceDays().size(), report.missingServiceDays());
	}

	private static UsageRecord selectRecord(List<UsageRecord> group) {
		if (group.size() == 1) {
			return group.get(0);
		}

		// Assume the already trimmed, lowercase spelling is authoritative only when unique.
		// Otherwise quarantine the entire group. Never infer another service from traffic.
		List<UsageRecord> canonical = group.stream()
				.filter(row -> row.service().equals(row.normalizedService()))
				.toList();
		return canonical.size() == 1 ? canonical.get(0) : null;
	}

	private List<ServiceDay> findMissingDays(List<UsageRecord> raw, Set<String> services) {
		if (raw.isEmpty()) {
			return List.of();
		}
		LocalDate first = raw.stream().map(UsageRecord::date).min(LocalDate::compareTo).orElseThrow();
		LocalDate last = raw.stream().map(UsageRecord::date).max(LocalDate::compareTo).orElseThrow();
		Set<ServiceDay> observed = new HashSet<>();
		for (UsageRecord row : records) {
			observed.add(new ServiceDay(row.service(), row.date()));
		}

		List<ServiceDay> missing = new ArrayList<>();
		for (LocalDate date = first; !date.isAfter(last); date = date.plusDays(1)) {
			for (String service : services) {
				ServiceDay day = new ServiceDay(service, date);
				if (!observed.contains(day)) {
					missing.add(day);
				}
			}
		}
		return List.copyOf(missing);
	}

	public List<UsageRecord> getRecords() {
		return records;
	}

	public DataQualityReport getReport() {
		return report;
	}
}
