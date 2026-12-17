# Service usage dashboard

An operations dashboard for reviewing service traffic, errors, latency and known costs. Filter by service or date, search the health table, and expand the dataset-wide quality report. The interface follows the system theme and remembers a manual light or dark selection.

## Run locally

Install a Java 8 JDK, set `JAVA_HOME` to its directory and put its `bin` directory first on your path. Check that `javac -version` reports `1.8`. Run from the repository root with port 8080 available. The Maven Wrapper downloads Maven 3.9.11 and dependencies on first use. No separate database or frontend server is required.

| Task | Windows PowerShell | macOS / Linux |
| --- | --- | --- |
| Start | `.\mvnw.cmd spring-boot:run` | `./mvnw spring-boot:run` |
| Test | `.\mvnw.cmd test` | `./mvnw test` |

Open [the dashboard](http://localhost:8080/). Spring Boot serves the static page and [GET /api/dashboard](http://localhost:8080/api/dashboard). Optional filters are `service`, `from` and `to` (inclusive, YYYY-MM-DD). The default is the final seven days of the cleaned data.

The eight JUnit 5 tests cover data cleaning, invalid input, weighted rates, empty results and trend detection.

## Why Java 8

I chose Java 8 because it is the version I know best and can explain confidently in an interview. The models use constructors, final fields and getters. The service groups records once and uses ordinary loops for the calculations.

Spring Boot 2.7.18 supports Java 8. It is a legacy release, and [open-source support for Spring Boot 2.x has ended](https://spring.io/blog/2023/11/23/spring-boot-2-7-18-available-now/). This project is a local interview exercise. A production deployment should use a supported stack.

## Screenshots

| Light mode | Dark mode |
| --- | --- |
| ![Light dashboard with service health and data quality](docs/screenshots/light.png) | ![Dark dashboard with service health and data quality](docs/screenshots/dark.png) |

## Data and metrics

The loader reads the bundled JSON once at startup. It removes exact duplicates before normalizing service names. For conflicting observations with the same date, normalized service and region, it assumes the unique already-trimmed lowercase spelling is authoritative. It quarantines the other rows, or the whole group if there is no unique match. Missing service-days are reported without filling gaps.

Null latency and negative cost are excluded only from their respective calculations. Unusable identity fields, invalid traffic counts and negative latency fail startup. The error rate uses total errors divided by total requests. Unavailable metrics return null. Worst daily P95 is the highest recorded daily percentile.

Status compares the seven days ending on `to` with the previous seven days, independently of `from`. Each metric needs five valid days per window. A rise of 0.5 percentage points in error rate or 30% in average daily P95 triggers Worsening. Both trigger Critical. These are operational heuristics. Stable requires both comparisons to be available.

## Limitations

The dataset is a static snapshot. Replace `src/main/resources/data/service-usage.json` and rebuild to update it. Known cost omits missing or negative amounts, which could include credits. Daily percentiles cannot establish a combined request-level P95. Trend labels are heuristics, not service-level guarantees. The page uses modern CSS including `light-dark()`.

## Performance decisions and local measurements

- Keep immutable service histories in memory, grouped once at startup. Requests scan only relevant histories and combine service totals for the overall summary. All counters are request-local.
- Reuse the service options and dataset-wide quality report for the page lifetime. Search filters existing rows locally. Repeated identical submissions avoid extra requests, and newer filters cancel outdated requests.
- Retain the full quality report in the API for compatibility. If the dataset grows, measure response size and consider a separate, paginated view for detailed anomalies.

The following results describe the earlier optimization work on Java 17, before the Java 8 migration.

| Local check | Before optimization | After optimization |
| --- | ---: | ---: |
| Median default API response | 11.65 ms | 10.50 ms |
| Median time to dashboard rows | 107.7 ms | 131.0 ms |
| API calls on load plus two unchanged submissions | 3 | 1 |

These are observations from one local comparison. The API test used 201 sequential requests after 40 warm-ups. Headless Edge measured 11 navigations after two warm-ups with the browser cache disabled, up to the first animation frame after the rows appeared. Initial page load was slower in this sample. The timings are too variable to predict performance on other machines.

## Development assistance

OpenAI Codex assisted with dataset analysis, implementation, Java 8 migration, tests, browser checks, code review and documentation. The dashboard uses Spring Boot, Jackson, HTML, CSS and vanilla JavaScript. It requires no AI service or API key at runtime.
