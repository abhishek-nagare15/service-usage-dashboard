const toggle = document.getElementById("theme-toggle");
const systemTheme = matchMedia("(prefers-color-scheme: dark)");

function syncThemeButton() {
	const theme = document.documentElement.dataset.theme;
	const dark = theme ? theme === "dark" : systemTheme.matches;
	toggle.setAttribute("aria-pressed", String(dark));
	toggle.title = dark ? "Switch to light mode" : "Switch to dark mode";
}

toggle.addEventListener("click", () => {
	const theme = toggle.getAttribute("aria-pressed") === "true" ? "light" : "dark";
	document.documentElement.dataset.theme = theme;
	syncThemeButton();
	try {
		localStorage.setItem("theme", theme);
	} catch {
		// The selected theme still works for this page.
	}
});
systemTheme.addEventListener("change", syncThemeButton);
syncThemeButton();

const byId = id => document.getElementById(id);
const form = byId("filters");
const search = byId("search");
const statuses = {
	CRITICAL: "Critical",
	WORSENING: "Worsening",
	STABLE: "Stable",
	INSUFFICIENT_DATA: "Insufficient data"
};
const priority = Object.keys(statuses);
const usd = new Intl.NumberFormat("en-US", { style: "currency", currency: "USD" });
const dates = new Intl.DateTimeFormat("en-US", {
	month: "short", day: "numeric", year: "numeric", timeZone: "UTC"
});
let services = [];
let pending;
let lastQuery = "";
let displayedQuery;

function number(value) {
	return value == null ? "N/A" : value.toLocaleString("en-US");
}

function percent(value) {
	return value == null ? "N/A" : value.toFixed(2) + "%";
}

function latency(value) {
	return value == null ? "N/A" : number(Math.round(value)) + " ms";
}

function date(value) {
	return value ? dates.format(new Date(value)) : "N/A";
}

function element(tag, text) {
	const node = document.createElement(tag);
	node.textContent = text;
	return node;
}

function renderTable() {
	const body = byId("rows");
	body.replaceChildren();
	for (const item of services) {
		const row = document.createElement("tr");
		row.className = item.status;
		const name = element("th", item.service);
		name.scope = "row";
		row.append(name);
		const values = [
			number(item.totalRequests),
			number(item.totalErrors),
			percent(item.errorRatePercent),
			latency(item.worstDailyP95Ms),
			latency(item.averageDailyP95Ms),
			item.knownCostUsd == null ? "N/A" : usd.format(item.knownCostUsd)
		];
		for (const value of values) {
			row.append(element("td", value));
		}
		const badge = element("span", statuses[item.status] ?? "N/A");
		badge.className = "badge";
		row.insertCell(1).append(badge);
		body.append(row);
	}
	filterRows();
}

function filterRows() {
	const term = search.value.trim().toLowerCase();
	let matches = 0;
	for (const row of byId("rows").rows) {
		row.hidden = !row.cells[0].textContent.toLowerCase().includes(term);
		if (!row.hidden) matches++;
	}
	byId("empty").hidden = matches > 0;
	byId("empty").textContent = services.length
		? "No services match your search. Try a different name."
		: "No observations for these filters. Change the dates or reset the filters.";
}

function renderWarnings() {
	const warnings = byId("warnings");
	warnings.replaceChildren();
	for (const item of services) {
		if (item.status !== "CRITICAL" && item.status !== "WORSENING") continue;
		const banner = document.createElement("div");
		banner.className = "warning " + item.status;
		banner.append(element("strong", statuses[item.status] + " · " + item.service));
		banner.append(" ", item.status === "CRITICAL"
			? "Error rate and average daily P95 both reached their warning thresholds."
			: "Error rate or average daily P95 reached the warning threshold.");
		warnings.append(banner);
	}
}

function renderQuality(report) {
	const values = {
		"Accepted records": number(report.acceptedRecords) + " of " + number(report.rawRecords),
		"Exact duplicates": number(report.exactDuplicates),
		"Quarantined conflicts": number(report.quarantinedRecords.length),
		"Missing latency values": number(report.missingLatencyValues),
		"Negative costs": number(report.negativeCosts.length),
		"Missing service-days": number(report.missingServiceDays.length)
	};
	const list = byId("quality");
	list.replaceChildren();
	for (const [label, value] of Object.entries(values)) {
		const group = document.createElement("div");
		group.append(element("dt", label), element("dd", value));
		list.append(group);
	}
}

function renderDataset(data) {
	const select = byId("service");
	select.replaceChildren(new Option("All services", ""));
	for (const name of data.availableServices) {
		select.add(new Option(name, name));
	}
	byId("coverage").textContent = "Data range: " + date(data.datasetStart) + " – " + date(data.datasetEnd);
	renderQuality(data.dataQuality);
}

function render(data, selectedService) {
	if (displayedQuery === undefined) renderDataset(data);
	byId("service").value = selectedService;
	byId("from").value = data.from ?? "";
	byId("to").value = data.to ?? "";

	const summary = data.summary;
	byId("requests").textContent = number(summary.totalRequests);
	byId("scope").textContent = (selectedService || "All services") + " · " + date(data.from) + " – " + date(data.to);
	byId("rate").textContent = percent(summary.errorRatePercent);
	byId("errors").textContent = number(summary.totalErrors) + " total errors";
	byId("latency").textContent = latency(summary.worstDailyP95Ms);
	byId("worst").textContent = summary.worstDailyP95Service
		? summary.worstDailyP95Service + " · " + date(summary.worstDailyP95Date) : "N/A";

	services = data.services.sort((a, b) => priority.indexOf(a.status) - priority.indexOf(b.status));
	byId("comparison").textContent = "Status compares 7 days ending " + date(data.to)
		+ " with the previous 7 days.";
	renderWarnings();
	renderTable();
}

function filterQuery() {
	return new URLSearchParams(new FormData(form)).toString();
}

async function loadDashboard(query = "") {
	if (pending && query === lastQuery) return;
	if (!byId("dashboard").hidden && query === displayedQuery) {
		filterRows();
		return;
	}
	pending?.abort();
	const request = new AbortController();
	pending = request;
	lastQuery = query;
	const message = byId("message");
	message.className = "";
	message.textContent = "Loading service usage…";
	byId("dashboard").hidden = true;
	byId("retry").hidden = true;
	try {
		const response = await fetch("/api/dashboard" + (query ? "?" + query : ""), { signal: request.signal });
		const data = await response.json();
		if (request.signal.aborted) return;
		if (!response.ok) {
			message.className = "error";
			message.textContent = data.error || "Unable to load the dashboard.";
			byId("retry").hidden = response.status < 500;
			return;
		}
		render(data, new URLSearchParams(query).get("service") || "");
		displayedQuery = filterQuery();
		message.textContent = "";
		byId("dashboard").hidden = false;
	} catch {
		if (request.signal.aborted) return;
		message.className = "error";
		message.textContent = "Could not load service data. Check the connection and retry.";
		byId("retry").hidden = false;
	} finally {
		if (pending === request) pending = null;
	}
}

form.addEventListener("submit", event => {
	event.preventDefault();
	search.value = "";
	loadDashboard(filterQuery());
});
byId("reset").addEventListener("click", () => {
	search.value = "";
	loadDashboard();
});
byId("retry").addEventListener("click", () => loadDashboard(lastQuery));
search.addEventListener("input", filterRows);
loadDashboard();
