# Verification Knowledge Baseline — `shipment`

| Metadata | Value |
| --- | --- |
| Document status | `accepted` |
| Source commit | `55e3cb5c6ad5bf1e22c9f972ef817d6ae33ec590` (`main`) |
| Assessment date | `2026-12-23` |
| Verification method | Static analysis |
| Runtime verification | Not performed |
| Uncommitted changes | `docs/RUNBOOK.md` (pre-existing edit: Gradle `bootRun` invocation); this `.ai/knowledge/` baseline (untracked) |

> **Execution status disclaimer:** Per task constraints, **no build, test, install, service startup, or k6 commands were executed**. Every command below was discovered solely through **static inspection** of repository files.
>
> **Status tags:** `[NORMATIVE]`, `[OBSERVED]`, `[INTENDED]`, `[INFERRED]`, `[HISTORICAL]`, `[UNKNOWN/CONFLICT]`, `[UNVERIFIED]` (definitions in [domain.md](domain.md)).

---

## 1. Automated Test Inventory

Distinguish **JVM unit/integration/contract tests** from **automated HTTP-level assertions** (Section 2):

- `[OBSERVED]` **JVM unit, integration, and contract tests:** **None exist** (`src/test/`, `*Test.kt`, `*Tests.kt`, `*Spec.kt`) in `domains/shipping/shipment`, `libs/public-id-codec`, `platform-spring-boot`, or elsewhere in the repository.
- `[OBSERVED]` **Test dependencies in Gradle:** None are declared in `domains/shipping/shipment`, `libs/public-id-codec`, or `platform-spring-boot`. Elsewhere in the monorepo, `domains/ai/agent-runtime/build.gradle.kts` **does** declare `testImplementation(kotlin("test"))` (though no test files exist there either).
- `[OBSERVED]` **Contract tests for `public-id-codec`:** Required by `ADR-0019` and `PublicIdService.kt` KDoc (golden vectors, round-trip property tests, negative cases), but **not present** in `libs/public-id-codec`.
- `[OBSERVED]` **Automated HTTP-level assertions:** Do exist outside Gradle via Postman/Newman (`tests/api/postman/shipping-collection.json`) and k6 (`perf/k6/EXP-001_...js`); see Section 2.
- `[INTENDED]` `domains/shipping/shipment/readme.md` suggests domain, application, and integration tests, none of which have been implemented.

---

## 2. Existing Verification Mechanisms and Scripts

| Mechanism | Path | Purpose | Current Compatibility / Issues `[OBSERVED]` |
| --- | --- | --- | --- |
| Postman / Newman API check | [tests/api/postman/shipping-collection.json](../../../../../tests/api/postman/shipping-collection.json), [tests/api/run.sh](../../../../../tests/api/run.sh), `Makefile` (`test-api-parcel`) | Sends `POST /api/shipping/v1/parcels` (expects HTTP `201`, extracts `trackingCode`) then `GET /api/shipping/v1/parcels/{{trackingCode}}` (expects HTTP `200`). | Matches current HTTP paths and DTO fields. However, `run.sh` runs `npm install -g newman` / `npm update -g newman` (mutating global env) and echoes `AUTH_TOKEN` to stdout. Checks status codes only, not response schema/fields/invariants. |
| k6 — HYP-001 / EXP-001 GET baseline | [exp-001_hyp-001-tail-latency-driven-gc-pressure.js](../../../../../perf/k6/EXP-001_HYP-001-tail-latency-driven-gc-pressure/exp-001_hyp-001-tail-latency-driven-gc-pressure.js) | Obtains dev token from `/dev/token?sub=123`, seeds `SEED_COUNT` parcels via `POST`, probes `GET` for first seeded parcel (fails fast if not `200`), runs `warmup` + `measure` `constant-arrival-rate` GET scenarios with `phase:measure` error thresholds (`rate==0`, `count==0`). | Matches current endpoints and DTO fields. Uses `responseType: 'none'` (does not validate JSON body on GET). All seeded parcels have identical payload (`WAW-01`, `BER-01`, `1000`, `M`, `null`). `docs/RUNBOOK.md` notes unverified clean-clone startup and advises verifying `warmup`/`measure` phase boundary. |
| k6 — HYP-002 silent exception swallowing | [exp001_hyp002_silent_exception_swallowing_baseline.js](../../../../../perf/k6/EXP-00x_HYP-002_silent_exception_swallowing/exp001_hyp002_silent_exception_swallowing_baseline.js) | Constant-arrival-rate `POST /api/shipping/v1/parcels` after fetching dev token. | **Payload mismatch:** sends `{ from: 'Warsaw', to: 'Berlin' }` instead of `{ fromLocker, toLocker, weightGrams, size, clientOperationId }`. Expects `http_req_failed rate == 0`. Script tags itself as `EXP-001` / `HYP-001` despite directory name `EXP-00x_HYP-002`. |
| k6 — `smoke.js` | [perf/k6/smoke.js](../../../../../perf/k6/smoke.js) | `ramping-arrival-rate` 50 → 9000 RPS over 5m against `POST /api/shipping/v1/parcels`. | **Stale/broken:** sends wrong JSON payload `{ from, to }` and embeds a hardcoded HS256 JWT token (`exp: 1764357540`, i.e., 2025-11-28 UTC — expired relative to current date `2026-12-23`). |
| k6 — `steady.js` | [perf/k6/steady.js](../../../../../perf/k6/steady.js) | `constant-arrival-rate` 300 RPS for 10m against `GET /api/hello`. | **Stale/broken:** targets non-existent endpoint `/api/hello` with no auth header. |
| Manual `curl` probes | `docs/RUNBOOK.md`, `perf/k6/README.md` | Check `/dev/token?sub=123`, `POST` / `GET` `/api/shipping/v1/parcels`. | Statically matches controller mappings and `dev` profile behavior. |
| JVM profiling / observability tooling (documented) | `docs/research/tooling.md`, `perf/k6/README.md` | `jcmd ... JFR.start/stop`, `-XX:+FlightRecorder`, `async-profiler`, Actuator/Prometheus, JMC. | Tooling commands only; no automated script or JFR/profiler artifact capture pipeline is checked into the repo. |
| CI/CD pipelines | — | — | `[OBSERVED]` No `.github/workflows/` or other CI configuration found in top-level repository listing. |

---

## 3. Discovered Build, Run, and Test Commands

All commands below are **statically discovered — NOT executed in this session**:

| Command | Source | Notes |
| --- | --- | --- |
| `./gradlew tasks` | `README.md` | Explore root composite Gradle tasks. |
| `./gradlew --version` | `docs/RUNBOOK.md` | Wrapper targets Gradle `9.8.0`. |
| `./gradlew buildAll` | `build.gradle.kts` | Builds `platform-spring-boot`, `public-id-codec`, `shipment`, `edge-ingestion`, `agent-runtime`. |
| `./gradlew :shipment:shipment-service:bootRun --args='--spring.profiles.active=dev'` | `docs/RUNBOOK.md`, `perf/k6/README.md` | Run from **repo root** so sibling included builds (`public-id-codec`, `platform-spring-boot`) resolve. `bootRun` sets `-Duser.timezone=UTC`. |
| `make test-api-parcel AUTH_TOKEN="..." BASE_URL="http://localhost:8080"` | `Makefile`, `tests/README.md` | Runs `tests/api/run.sh` (attempts global `npm install/update -g newman` and echoes token). |
| `RATE=200 SEED_COUNT=1000 WARMUP=2m MEASURE=10m MODE=baseline k6 run perf/k6/EXP-001_HYP-001-tail-latency-driven-gc-pressure/exp-001_hyp-001-tail-latency-driven-gc-pressure.js` | `docs/RUNBOOK.md`, `perf/k6/README.md` | Full HYP-001 / EXP-001 GET baseline scenario. |
| `RATE=20 SEED_COUNT=20 WARMUP=10s MEASURE=30s MODE=smoke k6 run perf/k6/EXP-001_HYP-001-tail-latency-driven-gc-pressure/exp-001_hyp-001-tail-latency-driven-gc-pressure.js` | `docs/RUNBOOK.md` | Short local smoke check (not a comparable benchmark). |
| `curl -i 'http://localhost:8080/dev/token?sub=123'` | `docs/RUNBOOK.md` | Verifies dev JWT issuance (`access_token`). |
| IntelliJ run configuration `parcel-service-dev` | `.run/parcel-service-dev.run.xml` | Runs `ShipmentServiceApplicationKt` in module `shipment.shipment-service.main` with `-Duser.timezone=UTC`. |

**Executed successfully in this session:** *None* (read-only static analysis per task constraints).

---

## 4. Environment Requirements and External Dependencies

Statical requirements derived from `docs/RUNBOOK.md`, `build.gradle.kts`, `settings.gradle.kts`, and `application.yml`:

- **JDK:** Java **21** (`jvmToolchain(21)` in `shipment`, `platform-spring-boot`, `public-id-codec`).
- **Gradle:** Checked-in wrapper (`9.8.0`); network access required for initial dependency download (Maven Central / Gradle Plugin Portal).
- **JVM flag:** `-Duser.timezone=UTC` is **mandatory**; `ShipmentServiceApplicationKt.main` throws `IllegalStateException` otherwise. Configured on Gradle `bootRun` and `.run/parcel-service-dev.run.xml`.
- **k6:** Required on `PATH` for load scripts.
- **Node.js / npm / Newman:** Required for `tests/api/run.sh` (`make test-api-parcel`).
- **PostgreSQL:** Configured in `application.yml` (`jdbc:postgresql://postgres:5432/app`), `[INFERRED]` / `[UNVERIFIED]` likely unused by current in-memory adapters because no JDBC/JPA dependency is explicitly declared — resolved classpath and startup behavior were **not** verified.
- **Docker Compose (`infra/compose/docker-compose.yml`):** Optional supporting services (`postgres:16-alpine`, `prom/prometheus:v2.54.1`, `grafana/grafana:10.4.5`, `localstack/localstack:3`), but `core-kotlin` service path (`../../services/core-kotlin`) and Prometheus scrape target (`core-kotlin:8080`) do **not** match `shipment-service`.
- **Profiling tools (optional, for experiments):** JFR (built into JDK), JDK Mission Control, `async-profiler` (`docs/research/tooling.md`).

---

## 5. What Can Currently Be Verified vs What Cannot

### Currently Verifiable (via existing artifacts once approved to run)
- `[INFERRED]` Whether composite build compiles `shipment` and its sibling included builds (`public-id-codec`, `platform-spring-boot`).
- `[INFERRED]` Whether `shipment-service` starts under `dev` profile with `-Duser.timezone=UTC` without PostgreSQL.
- `[INFERRED]` Basic happy-path HTTP `POST` (`201`) -> `GET` (`200`) flow with a valid dev JWT (via `shipping-collection.json` or EXP-001 k6 script setup/probe).
- `[INFERRED]` Sustained GET-only arrival-rate latency/error distribution (status code `200` only) via EXP-001 k6 script.

### Not Covered or Cannot Be Reliably Verified Currently
- **Domain & application JVM tests:** No unit/integration tests exist (`Shipment`, `TrackingCode`, `CreateShipmentHandler`, `GetShipmentViewHandler`, `InMemoryShipmentRepository`, `InProcessEventBus`).
- **Public ID codec contract & security invariants:** No golden vectors, round-trip tests, type-mismatch tests, or invalid-input tests (static issues documented in [system.md](system.md#shared-library-contract-public-id-codec)).
- **Authorization & scope enforcement:** No automated checks verify HTTP `401`/`403` behavior. Static configuration gaps (`SecurityCfg` not invoking `HttpAuthContributor`, `/api/parcels` vs `/api/shipping/v1/parcels`) make runtime behavior `[UNVERIFIED]` ([system.md](system.md#6-security-and-platform-dependencies-platform-spring-boot), `OQ-01`).
- **Invalid input / error response contract:** No tests for blank tracking codes, malformed Base32, negative weights, missing fields, or `400` vs `500` mapping.
- **Idempotency & concurrency behavior:** `clientOperationId` is commented out; no concurrency tests for `InMemoryShipmentRepository` or `InProcessEventBus`.
- **Persistence & database behavior:** Only in-memory maps exist; no PostgreSQL/JPA adapter, schema migrations, or persistence tests exist.
- **Event publication & read-model projection:** No subscriber tests exist; `ShipmentViewRepository` is currently bypassed and unpopulated.
- **General 70/30 read/write baseline (`docs/overview/goals.md`):** That document sets 70% GET / 30% POST **"unless otherwise specified"**. While HYP-001's GET-only workload is permitted as an experiment-specific workload, no checked-in k6 script exercises the general 70/30 baseline (`OQ-17`).
- **Spring Boot Actuator / Prometheus metrics:** Configured in `application.yml`, but dependencies are not explicitly declared in inspected `build.gradle.kts` files (resolved runtime classpath `[UNVERIFIED]`) and `/actuator/prometheus` is not in `SecurityCfg`'s `permitAll()` (`OQ-02`).
- **Reproducible JVM telemetry capture:** No checked-in script coordinates JFR/GC logs with k6 run windows or records environment metadata automatically.
- **Response body correctness under load:** EXP-001 k6 uses `responseType: 'none'` and only asserts HTTP `200`.

---

## 6. Known Historical Observations (Not Revalidated)

- `[HISTORICAL]` `AGENTS.md` and `docs/RUNBOOK.md` quote earlier EXP-001 baseline notes: `144,001` checks, `~199.42/s`, mean `2.11 ms`, median `2.06 ms`, p90 `2.68 ms`, p95 `2.90 ms`, max `116.84 ms`, `0%` failures. Commit SHA, JVM flags, hardware, GC settings, and raw artifacts are **not attached**, and `docs/research/HYP-001-...md` still states observations are not yet documented there.
- `[HISTORICAL]` `docs/performance.md` contains two raw k6 output blocks (~30.2k RPS and ~26.0k RPS, 20 VUs, 0% errors) with **no** accompanying script name, endpoint, commit SHA, JVM settings, or environment description.
- `[HISTORICAL]` `docs/research/HYP-00X-silent-exception-swallowing/experiments/EXP-001-startup-jfr-baseline.md` lists Metaspace/k6 numbers under template headings without linked raw JFR artifacts, commit SHA, or code-under-test.
- `[HISTORICAL]` `docs/RUNBOOK.md` notes a previous composite-build resolution failure for `ip.logistics.codec:public-id-codec:1.0.0` (likely when running Gradle from inside `domains/shipping/shipment` instead of repo root, per `perf/k6/README.md`).

---

## 7. Known Verification Limitations

- `[OBSERVED]` No CI checks exist to prevent drift between ADRs, k6 scripts, OpenAPI contracts, and code.
- `[INFERRED]` `DEBUG` logging enabled in `logback-spring.xml` (and, to a lesser extent, per-request lightweight `INFO` logging — see [system.md](system.md#8-configuration-logging-and-existing-system-properties--limitations) and `OQ-09`) may confound latency, CPU, and allocation measurements during JVM experiments.
- `[UNVERIFIED]` Compatibility/classpath effects of `kotlin("jvm") 2.2.0` vs `kotlin("plugin.spring") 2.0.21`, dual Jackson 2/3 declarations in `inbound-web`, and Spring Boot `4.0.0` + `spring-context:7.0.0` + `io.spring.dependency-management:1.1.6` were not tested (no build executed; `OQ-13`).
- `[OBSERVED]` `ShipmentServiceApplication.kt` and `SecurityCfg.kt` print diagnostic lines to stdout on startup/load.
