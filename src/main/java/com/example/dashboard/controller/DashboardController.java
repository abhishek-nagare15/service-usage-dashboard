package com.example.dashboard.controller;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Collections;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.dashboard.model.DashboardResponse;
import com.example.dashboard.service.DashboardService;

@RestController
public class DashboardController {

	private final DashboardService dashboard;

	public DashboardController(DashboardService dashboard) {
		this.dashboard = dashboard;
	}

	@GetMapping("/api/dashboard")
	public DashboardResponse getDashboard(
			@RequestParam(required = false) String service,
			@RequestParam(required = false) String from,
			@RequestParam(required = false) String to) {
		return dashboard.getDashboard(service, parseDate(from), parseDate(to));
	}

	private LocalDate parseDate(String date) {
		if (date == null) return null;
		try {
			if (date.length() == 10) return LocalDate.parse(date);
		} catch (DateTimeParseException ex) {
			// Invalid calendar dates and invalid formats share the same API error.
		}
		throw new IllegalArgumentException("Use valid calendar dates in YYYY-MM-DD format.");
	}

	@ExceptionHandler(IllegalArgumentException.class)
	public ResponseEntity<Map<String, String>> invalidFilter(IllegalArgumentException ex) {
		return ResponseEntity.badRequest().body(Collections.singletonMap("error", ex.getMessage()));
	}
}
