package com.example.dashboard.service;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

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

	private static final class ObservationKey {
		private final LocalDate date;
		private final String service;
		private final String region;

		private ObservationKey(
				LocalDate date,
				String service,
				String region) {
			this.date = date;
			this.service = service;
			this.region = region;
		}

		@Override
		public boolean equals(Object obj) {
			if (this == obj) return true;
			if (!(obj instanceof ObservationKey)) return false;
			ObservationKey other = (ObservationKey) obj;
			return Objects.equals(date, other.date)
					&& Objects.equals(service, other.service)
					&& Objects.equals(region, other.region);
		}

		@Override
		public int hashCode() {
			return Objects.hash(date, service, region);
		}
	}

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

		List<UsageRecord> distinct = raw.stream().distinct().collect(Collectors.toList());
		Map<ObservationKey, List<UsageRecord>> groups = new LinkedHashMap<>();
		Set<String> services = new TreeSet<>();
		for (UsageRecord row : distinct) {
			String service = row.normalizedService();
			services.add(service);
			ObservationKey key = new ObservationKey(row.getDate(), service, row.getRegion());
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
			if (selected.getP95Ms() == null) {
				missingLatency++;
			}
			if (selected.hasNegativeCost()) {
				negativeCosts.add(selected);
			}
			accepted.add(selected.cleaned());
		}

		accepted.sort(Comparator.comparing(UsageRecord::getDate));
		records = Collections.unmodifiableList(accepted);
		report = new DataQualityReport(raw.size(), records.size(), services.size(),
				raw.size() - distinct.size(), quarantined, missingLatency,
				negativeCosts, findMissingDays(raw, services));

		log.info("Usage data: {} raw, {} accepted, {} services, {} exact duplicates, "
				+ "{} conflicts, {} missing latencies, {} negative costs, {} missing service-days: {}",
				report.getRawRecords(), report.getAcceptedRecords(), report.getUniqueServices(),
				report.getExactDuplicates(), report.getQuarantinedRecords().size(), report.getMissingLatencyValues(),
				report.getNegativeCosts().size(), report.getMissingServiceDays().size(), report.getMissingServiceDays());
	}

	private static UsageRecord selectRecord(List<UsageRecord> group) {
		if (group.size() == 1) {
			return group.get(0);
		}

		// Assume the already trimmed, lowercase spelling is authoritative only when unique.
		// Otherwise quarantine the entire group. Never infer another service from traffic.
		List<UsageRecord> canonical = group.stream()
				.filter(row -> row.getService().equals(row.normalizedService()))
				.collect(Collectors.toList());
		return canonical.size() == 1 ? canonical.get(0) : null;
	}

	private List<ServiceDay> findMissingDays(List<UsageRecord> raw, Set<String> services) {
		if (raw.isEmpty()) {
			return Collections.emptyList();
		}
		LocalDate first = raw.stream().map(UsageRecord::getDate).min(LocalDate::compareTo).orElseThrow(IllegalStateException::new);
		LocalDate last = raw.stream().map(UsageRecord::getDate).max(LocalDate::compareTo).orElseThrow(IllegalStateException::new);
		Set<ServiceDay> observed = new HashSet<>();
		for (UsageRecord row : records) {
			observed.add(new ServiceDay(row.getService(), row.getDate()));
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
		return missing;
	}

	public List<UsageRecord> getRecords() {
		return records;
	}

	public DataQualityReport getReport() {
		return report;
	}
}
