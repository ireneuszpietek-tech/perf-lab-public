# Open Questions & Identified Discrepancies — `shipment`

| Metadata | Value |
| --- | --- |
| Document status | `accepted` |
| Source commit | `55e3cb5c6ad5bf1e22c9f972ef817d6ae33ec590` (`main`) |
| Assessment date | `2026-12-23` |
| Verification method | Static analysis |
| Runtime verification | Not performed |
| Uncommitted changes | `docs/RUNBOOK.md` (pre-existing edit: Gradle `bootRun` invocation); this `.ai/knowledge/` baseline (untracked) |

> **Purpose:** Track missing knowledge, requirements/design decisions requiring human input, observed discrepancies, claims requiring verification, and potential improvements without converting them into implementation tasks or resolving them via undocumented assumptions.
>
> **Status tags:** `[NORMATIVE]`, `[OBSERVED]`, `[INTENDED]`, `[INFERRED]`, `[HISTORICAL]`, `[UNKNOWN/CONFLICT]`, `[UNVERIFIED]` (definitions in [domain.md](domain.md)).

---

## 1. Security & Observability

### OQ-01: Should scope-based authorization (`HttpAuthContributor`) be active on `/api/shipping/v1/parcels`?
- **Category:** Observed discrepancy · Requirements/design decision · Claim requiring verification
- **Evidence:** `[OBSERVED]` `SecurityCfg.kt` injects `contributors: ObjectProvider<HttpAuthContributor>` without invoking it; `ParcelsStaticAuth`, `ParcelsDynamicAuth`, and `PermissionsProvider` match `/api/parcels/**` and `/api/parcels`, while `ParcelController` maps `/api/shipping/v1/parcels`. `[INFERRED]` / `[UNVERIFIED]` Under `dev` profile, any valid HS256 JWT (including `scope: ""` from `/dev/token?sub=123`) would likely pass auth without scope checks; actual HTTP authorization behavior has **not** been executed.
- **Why it matters:** Correctness and security-filter performance experiments (`HYP-002`) depend on whether scope enforcement is intended, and changing it affects k6/Postman callers.
- **Sources:** [system.md](system.md#6-security-and-platform-dependencies-platform-spring-boot), `platform-spring-boot/.../SecurityCfg.kt`, `.../inbound-web/.../security/*.kt`, `ParcelController.kt`, `DevTokenController.kt`.

### OQ-02: Should Actuator/Micrometer be on the runtime classpath and should `/actuator/prometheus` be permitted?
- **Category:** Observed discrepancy · Requirements/design decision · Claim requiring verification
- **Evidence:** `[OBSERVED]` `application.yml` configures `management.endpoints.web.exposure.include: health,info,prometheus` and `http.server.requests` histograms/SLOs, `docs/research/tooling.md` assumes Actuator + Micrometer, and `infra/compose/prometheus.yml` scrapes `/actuator/prometheus`. Neither `spring-boot-starter-actuator` nor `micrometer-registry-prometheus` is explicitly declared in inspected `build.gradle.kts` files, and `/actuator/prometheus` is not in `SecurityCfg`'s `permitAll()`. `[UNVERIFIED]` The resolved runtime classpath has not been inspected, so actual endpoint availability is unconfirmed.
- **Why it matters:** Affects whether Prometheus/Micrometer telemetry is currently available for observability-driven benchmarking.
- **Sources:** `application.yml`, `shipment-service/build.gradle.kts`, `platform-spring-boot/build.gradle.kts`, `SecurityCfg.kt`, `infra/compose/prometheus.yml`, `docs/research/tooling.md`.

### OQ-03: Is `spring.profiles.active: dev` intended as the default active profile?
- **Category:** Requirements/design decision
- **Evidence:** `[OBSERVED]` `application.yml` sets `spring.profiles.active: dev` unconditionally, activating `DevTokenController` and `DevJwtCfg` (hardcoded key). Non-`dev` JWT configuration is commented out.
- **Why it matters:** Affects assumptions about default security posture and reproducible test startup.
- **Sources:** `application.yml`, `platform-spring-boot/.../DevJwtCfg.kt`, `platform-spring-boot/.../README.md`, `docs/RUNBOOK.md`.

---

## 2. Domain Naming, Lifecycle, and Identifiers

### OQ-04: Is the canonical domain term `shipment` or `parcel` (or are they distinct concepts)?
- **Category:** Missing knowledge · Observed discrepancy
- **Evidence:** `[UNKNOWN/CONFLICT]` Directory/Gradle root and `services/README.md` use `shipment`, while `domains/shipping/shipment/readme.md`, package paths (`ip.logistics.parcel.domain.model`, `ip.logistics.shipping.parcel.*`), HTTP path (`/api/shipping/v1/parcels`), `ParcelController`, and `ParcelV1Codec` prefix (`parcel-1-...`) use `parcel`.
- **Why it matters:** Ambiguous ubiquitous language hinders future specifications and boundary decisions (e.g., 1:1 vs 1:N shipment-to-parcel).
- **Sources:** `domains/shipping/shipment/readme.md`, `services/README.md`, `Shipment.kt`, `ParcelDetails.kt`, `ParcelController.kt`, `ParcelV1Codec.kt`.

### OQ-05: Which shipment lifecycle states and transitions are normative?
- **Category:** Observed discrepancy · Requirements/design decision
- **Evidence:** `[UNKNOWN/CONFLICT]` Three status sets appear: `Shipment.kt` (`AWAITING_DROPOFF`, `CANCELLED`, `ACCEPTED`, `IN_TRANSIT`, no transition methods), `domains/shipping/shipment/readme.md` (`CREATED`, `REGISTERED`, `IN_TRANSIT`, `DELIVERED`, `RETURNED`, …), and commented-out `ParcelMappers.kt` (`CREATED`, `IN_TRANSIT`, `DELIVERED`).
- **Why it matters:** Defines the aggregate state machine, valid events, and future test cases.
- **Sources:** `Shipment.kt`, `domains/shipping/shipment/readme.md`, `ParcelMappers.kt`.

### OQ-06: Should internal IDs be UUIDv7 (per `ADR-0010`) instead of UUIDv4, and why is `InternalParcelIdGenerator` bypassed?
- **Category:** Observed discrepancy · Requirements/design decision
- **Evidence:** `[NORMATIVE]` `ADR-0010` specifies "UUIDv7 (or time-based UUID)"; `docs/todo.txt` notes monotonic ULIDs for index locality. `[OBSERVED]` `CreateShipmentHandler` directly calls `UUID.randomUUID()` (UUIDv4), bypassing `InternalParcelIdGenerator` (whose only implementation `RandomUuidInternalParcelIdGenerator` also generates UUIDv4).
- **Why it matters:** Affects ordering, future DB index locality, and allocation/CPU characteristics during experiments.
- **Sources:** `ADR-0010_Public_Private_Identifier_Pattern.md`, `docs/todo.txt`, `CreateShipmentHandler.kt`, `RandomUuidInternalParcelIdGenerator.kt`.

### OQ-07: Should `public-id-codec` enforce `expectedType`, `Version`, and `DecodeException` as specified by `ADR-0019`?
- **Category:** Observed discrepancy · Requirements/design decision
- **Evidence:** `[NORMATIVE]` `ADR-0019` and `PublicIdService.kt` KDoc specify strict parsing, type safety (`expectedType`), version registry, and no silent fallbacks; `ADR-0012` uses example prefix `par_...`. `[OBSERVED]` `PublicIdServiceImpl` returns `""` for unsupported `encode(...)` arguments and ignores `expectedType` in `decode(raw, expectedType)`; `ParcelV1Codec` uses prefix `parcel-1-...` and throws `IllegalArgumentException` instead of `DecodeException`.
- **Why it matters:** Security-sensitive identifier contract and error-mapping semantics (`400` vs `500` on `GET`).
- **Sources:** `ADR-0012_Base32_Encoding_Identifiers.md`, `ADR-0019:_Centralized_PublicId_Library.md`, `PublicIdService.kt`, `PublicIdServiceImpl.kt`, `ParcelV1Codec.kt`.

---

## 3. Architecture, Read/Write Path, Logging, and Build

### OQ-08: Is the direct read from `ShipmentRepository` temporary (for `HYP-001`) or the intended read path?
- **Category:** Requirements/design decision
- **Evidence:** `[HISTORICAL]` Commits `4b8591e` and `8d91639` switched `GetShipmentViewHandler` from `ShipmentViewRepository` to `ShipmentRepository` for `HYP-001`, while leaving `ShipmentViewRepository`, `InMemoryShipmentViewRepository`, and `InProcessEventBus` intact.
- **Why it matters:** Clarifies whether unused view/event artifacts should remain as an experiment variable, be populated, or be removed.
- **Sources:** `GetShipmentViewHandler.kt`, `ParcelConfig.kt`, `InMemoryShipmentViewRepository.kt`, `InProcessEventBus.kt`, commits `4b8591e`, `8d91639`.

### OQ-09: Is the current `logback-spring.xml` configuration intentional for local debugging or a discrepancy against `ADR-0016`/`ADR-0017`/`ADR-0018`?
- **Category:** Observed discrepancy · Potential improvement
- **Evidence:**
  - `[OBSERVED]` `logback-spring.xml` uses `%d{yyyy-MM-dd HH:mm:ss.SSS}` (omits `T` and `'Z'`). This is a **formatting noncompliance** with `ADR-0016`/`ADR-0017`, **not** proof that timestamps are generated outside UTC (`ShipmentServiceApplicationKt.main` enforces UTC, `bootRun` passes `-Duser.timezone=UTC`, and `ParcelConfig.clock()` uses `Clock.systemUTC()`).
  - `[OBSERVED]` `logback-spring.xml` enables `DEBUG` by default on `ip.logistics`, `org.apache.coyote.http11`, and `org.apache.tomcat.util.net` (diverging from `ADR-0018`'s rule that `DEBUG` is disabled in production).
  - `[OBSERVED]` Per-request `INFO` logs in `ParcelController.get` and `InMemoryShipmentRepository.save` log identifiers and `storage.size`, which `ADR-0018` (Section 2.1) **explicitly permits** — they are not an automatic ADR violation, though their high-RPS cost remains a benchmarking consideration (`[INFERRED]`).
  - `[OBSERVED]` `application.yml` also sets `logging.file.name: logs/app.log` alongside `logback-spring.xml` appenders (`[UNVERIFIED]` overlap at runtime).
- **Why it matters:** High-volume `DEBUG` (and possibly `INFO`) logging can confound latency, CPU, and GC measurements in `HYP-001`/`HYP-002`.
- **Sources:** `ADR-0016`, `ADR-0017`, `ADR-0018`, `logback-spring.xml`, `application.yml`, `ParcelController.kt`, `InMemoryShipmentRepository.kt`.

### OQ-10: Which architectural ADRs are authoritative and how do they supersede one another?
- **Category:** Observed discrepancy · Missing knowledge
- **Evidence:** `[UNKNOWN/CONFLICT]`
  - `ADR-0001` & `ADR-0002` prescribe vertical-slice leaf modules and forbid "application services" (neither explicitly prohibits logging, frameworks, or bytecode libraries).
  - `ADR-0003` normatively requires a "single transactional boundary" (its Kotlin snippet illustrating `@Service` and `@Transactional` is an example, not a mandatory annotation choice).
  - `ADR-0004` states `libs/application` is "framework-agnostic" (does not mention logging or bytecode explicitly).
  - `ADR-0005` specifies an aggregate Gradle project re-exporting `:domains:shipping:parcel-*`.
  - Actual code uses `libs/application/{command,query,port,shared}`, manual `@Bean` wiring, no transactional boundaries, and `:shipment-*` leaf modules without aggregate re-exports.
  - Filenames `ADR-0001`–`ADR-0006` contain mismatched internal IDs (`ADR-00Z`, `ADR-00W`, `ADR-003`, `ADR-0001`, `ADR-00Y`, `ADR-00X`).
- **Why it matters:** Without clear applicability/supersession, deviations from historical ADRs cannot be reliably classified as defects vs intentional evolution.
- **Sources:** `docs/architecture/adr/ADR-0001`–`ADR-0006`, `domains/shipping/shipment/settings.gradle.kts`.

### OQ-11: Should `Hyp001.kt` and `net.bytebuddy:byte-buddy:1.18.2` remain inside `shipment-application`?
- **Category:** Requirements/design decision · Potential improvement
- **Evidence:** `[OBSERVED]` `Hyp001.kt` (labeled `HYPOTHESIS H-0002`, unused by handlers) resides in `shipment-application` and declares `net.bytebuddy:byte-buddy:1.18.2`. `[INFERRED]` Whether this conflicts with `ADR-0004`'s "framework-agnostic" intent is an architectural assessment, not an established fact.
- **Why it matters:** Clarifies whether experiment-specific reproducers belong inside `shipment-application` or in an isolated module.
- **Sources:** `Hyp001.kt`, `libs/application/build.gradle.kts`, `ADR-0004`.

### OQ-12: Why do `shipment-outbound-jpa`, `application.yml`, and `docker-compose.yml` contain PostgreSQL / `core-kotlin` references?
- **Category:** Observed discrepancy · Missing knowledge
- **Evidence:** `[OBSERVED]` `adapters/outbound-jpa` declares `spring-boot-starter-web` (with `spring-boot-starter-jdbc` commented out) and holds only `ConcurrentHashMap` adapters; `application.yml` sets `jdbc:postgresql://postgres:5432/app` (runtime effect `[UNVERIFIED]`); `infra/compose/docker-compose.yml` references non-existent `../../services/core-kotlin`.
- **Why it matters:** Creates onboarding confusion (`docs/RUNBOOK.md`) and leaves unclear whether PostgreSQL integration is near-term or deferred.
- **Sources:** `adapters/outbound-jpa/build.gradle.kts`, `application.yml`, `infra/compose/docker-compose.yml`, `docs/RUNBOOK.md`.

### OQ-13: Are the Kotlin plugin version mismatch (`2.2.0` vs `2.0.21`) and dual Jackson 2/3 declarations intentional?
- **Category:** Observed discrepancy · Claim requiring verification
- **Evidence:** `[OBSERVED]` `domains/shipping/shipment/settings.gradle.kts` declares `kotlin("jvm") version "2.2.0"` and `kotlin("plugin.spring") version "2.0.21"`; `adapters/inbound-web/build.gradle.kts` declares both `tools.jackson.module:jackson-module-kotlin` and `com.fasterxml.jackson.module:jackson-module-kotlin`. `[UNVERIFIED]` Build and resolved classpath effects have not been tested.
- **Why it matters:** May represent unintended drift or relate to `NoSuchMethodError` / `LambdaForm` anomalies discussed in `HYP-001-Silent-Exception-Swallowing.md`.
- **Sources:** `domains/shipping/shipment/settings.gradle.kts`, `adapters/inbound-web/build.gradle.kts`, `docs/research/HYP-00X-silent-exception-swallowing/HYP-001-Silent-Exception-Swallowing.md`.

---

## 4. Missing Domain & Specification Knowledge

### OQ-14: What domain validation rules and HTTP error contract should `CreateShipment` and `GetShipmentView` enforce?
- **Category:** Missing knowledge · Requirements/design decision
- **Evidence:** `[OBSERVED]` Type/nullability constraints (`String`, `Int`), `TrackingCode`'s non-blank invariant, `ParcelV1Codec` format checks, and `@Valid` on `ParcelController.create` exist. However, no explicit business-rule checks (e.g., `weightGrams` bounds, allowed `size` values, locker format, `fromLocker != toLocker`) or Bean Validation annotations on `CreateShipmentRequestDto` are present; `Errors.kt` is unused and outside `scanBasePackages`; `contracts/http/openapi/ops-tracking.v1.yaml` is empty.
- **Why it matters:** Needed to define expected `400` / `404` / `409` responses and meaningful domain/API assertions.
- **Sources:** `CreateShipmentRequestDto.kt`, `ParcelController.kt`, `Shipment.kt`, `TrackingCode.kt`, `platform-spring-boot/.../Errors.kt`, `contracts/http/openapi/ops-tracking.v1.yaml`.

### OQ-15: What are the semantics of `clientOperationId` (POST idempotency)?
- **Category:** Missing knowledge · Requirements/design decision
- **Evidence:** `[INTENDED]` Commented code in `CreateShipmentHandler.kt` sketches an `IdempotencyStore`; scope (global vs per-caller), TTL, payload-mismatch handling, and concurrency guarantees are unspecified.
- **Why it matters:** Affects retry semantics and duplicate-write experiments mentioned in `README.md`.
- **Sources:** `CreateShipmentCommand.kt`, `CreateShipmentHandler.kt`, `README.md`.

### OQ-16: What is the status of unused active types, commented-out mappers, and empty `adapters/share`?
- **Category:** Missing knowledge · Potential improvement
- **Evidence:** `[OBSERVED]` Active but unreferenced types: `LockerId`, `ParcelDetails`, `ParcelIdDto`, `RegisterParcelResult`, `ParcelResponseDto`, `InternalParcelIdGenerator` / `RandomUuidInternalParcelIdGenerator`, `ShipmentViewRepository` / `InMemoryShipmentViewRepository`. Commented-out file: `ParcelMappers.kt`. Empty module: `adapters/share`.
- **Why it matters:** Clarifies whether these are planned features, experiment placeholders, or legacy remnants.
- **Sources:** `libs/domain/.../{LockerId,ParcelDetails}.kt`, `libs/application/.../{ParcelIdDto,RegisterParcelResult}.kt`, `adapters/inbound-web/.../{ParcelResponseDto,ParcelMappers}.kt`, `adapters/share/`.

---

## 5. Unspecified System Properties & Verification Questions

### OQ-17: Should a general 70/30 read/write workload be maintained alongside experiment-specific k6 scripts, and what is the status of stale scripts?
- **Category:** Missing knowledge · Requirements/design decision · Potential improvement
- **Evidence:** `[NORMATIVE]` / `[INTENDED]` `docs/overview/goals.md` states 200 RPS and 70% GET / 30% POST **"unless otherwise specified"**. Thus, `HYP-001 / EXP-001`'s GET-only workload does **not** contradict the general baseline. `[OBSERVED]` However, no checked-in k6 script exercises the 70/30 mix, and other scripts are stale (`smoke.js`: expired hardcoded JWT and `{from,to}` payload; `exp001_hyp002...js`: `{from,to}` payload and `HYP-001` tags; `steady.js`: non-existent `/api/hello`).
- **Why it matters:** Clarifies which workloads represent canonical verification targets vs archived experiment scripts.
- **Sources:** `docs/overview/goals.md`, `perf/k6/` scripts ([verification.md](verification.md#2-existing-verification-mechanisms-and-scripts)).

### OQ-18: What is the provenance and status of historical benchmark numbers in `AGENTS.md`, `docs/performance.md`, and `HYP-00X`?
- **Category:** Missing knowledge · Claim requiring verification
- **Evidence:** `[HISTORICAL]` Reported figures lack linked commit SHAs, JVM versions/flags, GC settings, hardware specs, raw k6 JSON, or JFR recordings; `EXP-001_CON-001-startup-artifacts.md` contains placeholder text (`xxxx`) and two sibling files are empty (0 bytes).
- **Why it matters:** Prevents treating unverified historical figures as regression baselines or causal evidence.
- **Sources:** `AGENTS.md`, `docs/performance.md`, `docs/RUNBOOK.md`, `docs/research/HYP-001-...`, `docs/research/HYP-00X-silent-exception-swallowing/...`.

### OQ-19: What memory bounds, reset policy, or encapsulation expectations apply to `InMemoryShipmentRepository`?
- **Category:** Missing knowledge · Requirements/design decision · Potential improvement
- **Evidence:** `[OBSERVED]` `InMemoryShipmentRepository.storage` is a public `ConcurrentHashMap` with no size bound or eviction.
- **Why it matters:** Long write-heavy load tests can accumulate unbounded `Shipment` objects, confounding GC/allocation experiments.
- **Sources:** `InMemoryShipmentRepository.kt`, `perf/k6/smoke.js`, `perf/k6/EXP-00x_HYP-002_silent_exception_swallowing/...`.

### OQ-20: Which 0-byte repository documentation/contract files are intentional placeholders vs abandoned?
- **Category:** Missing knowledge
- **Evidence:** `[OBSERVED]` Empty (0-byte) files: `docs/architecture.md`, `docs/knowledge.md`, `docs/notes.md`, `docs/scaling-results.md`, `docs/tradeoffs.md`, `docs/overview/context.md`, `docs/overview/system-summary.md`, `contracts/http/openapi/ops-tracking.v1.yaml`, and two `HYP-00X` files.
- **Why it matters:** Prevents assuming missing requirements do not exist or fabricating content for placeholders.
- **Sources:** `docs/`, `contracts/http/openapi/ops-tracking.v1.yaml`.
