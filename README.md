# Service usage dashboard

Review traffic, errors, latency and costs across eight services. The dashboard puts worsening services first and highlights critical changes. Filter by service and date, search the health table, or expand the data quality report for the full dataset.

## Technology stack

- **Backend** — Java 8, Spring Boot 2.7.18 and Jackson
- **Frontend** — HTML, CSS and vanilla JavaScript
- **Build and tests** — Maven 3.9.11 via the Maven Wrapper and JUnit 5

## Run locally

Install a Java 8 JDK, set `JAVA_HOME` to the JDK directory and add its `bin` directory to your `PATH`. Check that `javac -version` reports `1.8`. The first run needs internet access to download Maven and dependencies.

Run these commands from the repository root. The application uses port 8080 and requires no separate database or frontend server.

| Task | Windows PowerShell | macOS / Linux |
| --- | --- | --- |
| Start | `.\mvnw.cmd spring-boot:run` | `./mvnw spring-boot:run` |
| Test | `.\mvnw.cmd test` | `./mvnw test` |

Open [the dashboard](http://localhost:8080/). The responsive layout follows your system theme and remembers your light or dark mode selection.

**All eight JUnit tests passed** in the latest local run. They cover data cleaning, invalid input, weighted rates, empty results and trend detection.

## Screenshots

| Light mode | Dark mode |
| --- | --- |
| ![Light dashboard with service health and data quality](docs/screenshots/light.png) | ![Dark dashboard with service health and data quality](docs/screenshots/dark.png) |

## Architecture and performance

Spring Boot serves the static frontend and [GET /api/dashboard](http://localhost:8080/api/dashboard). The endpoint accepts optional `service`, `from` and `to` parameters. Dates are inclusive and use `YYYY-MM-DD`. The default view covers all services for the seven calendar days ending on the latest accepted date.

- `UsageDataLoader` reads and cleans the bundled JSON once at startup.
- `DashboardService` groups immutable observations by service once, scans the relevant histories and combines service totals. Each request uses its own counters.
- `DashboardController` parses filters and returns JSON. The browser cancels superseded requests, avoids duplicate filter submissions and searches existing rows locally.

## Metrics and alerts

The summary shows total requests, weighted error rate (total errors divided by total requests, expressed as a percentage) and the highest valid daily P95 latency. The table also shows errors, average daily P95 and known USD cost. Unavailable metrics appear as **N/A**.

Status compares the seven days ending on `to` with the preceding seven days, independently of `from`. Each metric needs at least five valid days in each window.

- **Worsening** — Error rate rises by at least 0.5 percentage points or average daily P95 rises by at least 30%.
- **Critical** — Both thresholds are met.
- **Stable** — Both comparisons are available and neither threshold is met.
- **Insufficient data** — No available metric triggers a warning and at least one comparison is unavailable.

## Data quality

The supplied dataset has 241 rows. The loader accepts 239 after removing one exact duplicate and quarantining one conflicting row.

- **Service names** — Trim whitespace and lowercase names. When date, normalized service and region collide, assume the single row already using the trimmed lowercase spelling is authoritative. Quarantine the other rows, or the entire group if there is no unique match.
- **Missing observations** — Report gaps without inventing values. The ambiguous row remains unassigned, leaving a gap for `web-gateway` on October 19.
- **Incomplete metrics** — Exclude two missing latency values and one negative cost only from their respective calculations. The cost could represent a credit, so known spending may be incomplete.
- **Invalid input** — Missing identity fields, invalid traffic counts or negative latency stop startup.

## Limitations and future improvements

- Spring Boot 2.7.18 is a legacy release. [Open-source support for Spring Boot 2.x has ended](https://spring.io/blog/2023/11/23/spring-boot-2-7-18-available-now/). Use a supported stack for production.
- The data is a static snapshot. Replace `src/main/resources/data/service-usage.json` and rebuild to refresh it. Daily percentiles cannot establish a combined request-level P95.
- Alert thresholds are heuristics. A future improvement would let each service define thresholds based on its own reliability and latency objectives.

## Development assistance

OpenAI Codex assisted with dataset analysis, implementation, testing, browser checks, code review and documentation. The application requires no AI service or API key at runtime.
