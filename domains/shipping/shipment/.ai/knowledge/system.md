# System Knowledge Baseline — `shipment`

| Metadata | Value |
| --- | --- |
| Document status | `accepted` |
| Source commit | `55e3cb5c6ad5bf1e22c9f972ef817d6ae33ec590` (`main`) |
| Assessment date | `2026-12-23` |
| Verification method | Static analysis |
| Runtime verification | Not performed |
| Uncommitted changes | `docs/RUNBOOK.md` (pre-existing edit: Gradle `bootRun` invocation); this `.ai/knowledge/` baseline (untracked) |

> **Scope:** `domains/shipping/shipment` and its direct shared/platform dependencies (`libs/public-id-codec`, `platform-spring-boot`).
> **Note:** Observed implementation is separated from intended/documented architecture and inferred runtime behavior.
>
> **Status tags:** `[NORMATIVE]`, `[OBSERVED]`, `[INTENDED]`, `[INFERRED]`, `[HISTORICAL]`, `[UNKNOWN/CONFLICT]`, `[UNVERIFIED]` (definitions in [domain.md](domain.md)).

---

## 1. Current Architecture and Module Boundaries

### Gradle Composite Topology
- `[NORMATIVE]` System uses a Gradle composite build where each execution unit, shared library, and platform module is an independent build included from root `settings.gradle.kts` ([ADR-0006](../../../../../docs/architecture/adr/ADR-0006_local_Repository_Structure_Gradle_Composite.md), [ADR-0005](../../../../../docs/architecture/adr/ADR-0005_Module_Taxonomy_System_Execution_Units_Leaf_Modules.md)).
- `[OBSERVED]` Root `settings.gradle.kts` includes:
  - `libs/public-id-codec` (`ip.logistics.codec:public-id-codec:1.0.0`)
  - `domains/shipping/shipment` (rootProject name: `shipment`)
  - `domains/shipping/edge-ingestion` (unrelated to `shipment`; no cross-references found via static grep)
  - `domains/ai/agent-runtime` (unrelated to `shipment`; no cross-references found via static grep)
  - `platform-spring-boot` (`ip.logistics.platform:platform-spring-boot:1.0.0`)
- `[OBSERVED]` Wrapper distribution: Gradle `9.8.0` (`gradle/wrapper/gradle-wrapper.properties`); JVM toolchain: Java `21` (`domains/shipping/shipment/build.gradle.kts`).

### Internal Leaf Modules (`domains/shipping/shipment/settings.gradle.kts`)

| Gradle Project | Directory | Actual Responsibility `[OBSERVED]` | Key Dependencies `[OBSERVED]` |
| --- | --- | --- | --- |
| `:shipment-domain` | `libs/domain` | Pure Kotlin domain model (`Shipment`, `ShipmentId`, `TrackingCode`, `LockerId`, `ParcelDetails`, `DomainEvent`, `ShipmentCreated`) | Kotlin stdlib only |
| `:shipment-application` | `libs/application` | Use-case ports/handlers (`CreateShipmentHandler`, `GetShipmentViewHandler`), outbound ports, `EventBus`, `ParcelIdDto`, `RegisterParcelResult`, and experimental `Hyp001` | `api(:shipment-domain)`, `kotlin-logging-jvm:3.0.5`, `logback-classic:1.5.13`, `net.bytebuddy:byte-buddy:1.18.2` |
| `:shipment-inbound-web` | `adapters/inbound-web` | REST controllers (`ParcelController`, `DevTokenController`), DTOs, commented mapper, unused `HttpAuthContributor` implementations (`ParcelsStaticAuth`, `ParcelsDynamicAuth`, `PermissionsProvider`) | `api(:shipment-application)`, `platform-spring-boot:1.0.0`, Spring Boot 4.0.0 web/security/oauth2, `jakarta.validation-api:3.1.1`, both `tools.jackson.module` and `com.fasterxml.jackson.module` |
| `:shipment-outbound-jpa` | `adapters/outbound-jpa` | **In-memory** repositories (`InMemoryShipmentRepository`, `InMemoryShipmentViewRepository`) and `InProcessEventBus` (no JPA/JDBC present) | `api(:shipment-application)`, `spring-boot-starter-web` (`spring-boot-starter-jdbc` commented out) |
| `:shipment-outbound-system` | `adapters/outbound-system` | `RandomUuidInternalParcelIdGenerator` (unused by `CreateShipmentHandler`) | `api(:shipment-application)`, `java-uuid-generator:4.0.1`, `spring-context:7.0.0` |
| `:shipment-id-codec` | `adapters/id-codec` | `ParcelPublicIdBase32Codec` delegating to `PublicIdService` | `api(:shipment-application)`, `api(:shipment-share)`, `public-id-codec:1.0.0`, `java-uuid-generator:4.0.1`, `spring-context:7.0.0` |
| `:shipment-share` | `adapters/share` | **Empty module** (no source files, empty `dependencies {}`) | None |
| `:shipment-service` | `services/shipment-service` | Spring Boot runtime (`ShipmentServiceApplication`), wiring (`ParcelConfig`), `application.yml`, `logback-spring.xml` | All internal leaf modules (except `domain` transitively), `platform-spring-boot:1.0.0`, `public-id-codec:1.0.0`, `spring-boot-starter-web` |

### Actual vs Intended Architecture
- `[NORMATIVE]` `ADR-0001` and `ADR-0002` prescribe use-case-centric vertical-slice leaf modules (`application/<usecase>/`), thin handlers, no business logic in handlers, and no handler-to-handler calls. They do **not** explicitly prohibit logging, frameworks, or bytecode libraries in the application layer.
- `[NORMATIVE]` `ADR-0003` requires that each application service "runs within a single transactional boundary". Its Kotlin snippet illustrates `@Service` and `@Transactional`, which are **example annotations**, not normative implementation mandates.
- `[NORMATIVE]` `ADR-0004` states that `libs/application` contains use cases, ports, and transactional/application logic and is "framework-agnostic" (it does not explicitly mention logging or bytecode libraries).
- `[OBSERVED]` Actual code groups application classes by technical role (`command/`, `query/`, `port/`, `shared/`), declares `logback-classic` and `net.bytebuddy:byte-buddy:1.18.2` (used by `Hyp001.kt`) in `shipment-application`, has no transactional boundary annotations, and keeps `adapters/outbound-jpa` as an in-memory adapter declaring `spring-boot-starter-web`.
- `[INFERRED]` Whether `logback-classic` / `byte-buddy` / `Hyp001.kt` conflict with `ADR-0004`'s "framework-agnostic" intent is an **architectural assessment**, not a directly established violation (see `OQ-11`). Applicability and supersession across `ADR-0001`–`ADR-0005` are unclear (`[UNKNOWN/CONFLICT]`; see `OQ-10`).
- `[NORMATIVE]` `ADR-0005` specifies an aggregate project re-exporting leaf modules and naming convention `:domains:shipping:parcel-*`. `[OBSERVED]` Root `shipment` applies `base` with no `api(project(...))` re-exports and names projects `:shipment-*`.
- `[OBSERVED]` Plugin version mismatch in `domains/shipping/shipment/settings.gradle.kts`: `kotlin("jvm") version "2.2.0"` vs `kotlin("plugin.spring") version "2.0.21"`; `platform-spring-boot` uses `2.2.0` for both. Build/runtime impact is `[UNVERIFIED]` (`OQ-13`).
- `[OBSERVED]` `adapters/inbound-web` declares both `tools.jackson.module:jackson-module-kotlin` (Jackson 3) and `com.fasterxml.jackson.module:jackson-module-kotlin` (Jackson 2). Resolved runtime classpath and compatibility with Spring Boot `4.0.0` are `[UNVERIFIED]` (`OQ-13`).
- `[OBSERVED]` Package naming mixes `ip.logistics.parcel.domain.model` (missing `shipping`), `ip.logistics.shipping.parcel.*`, and `ip.logistics.shipping.shipment.service.*` (including typo package `confg` in `ParcelConfig.kt`).

---

## 2. Component Responsibilities and Wiring

Runtime entry point: [ShipmentServiceApplication.kt](../../services/shipment-service/src/main/kotlin/ip/logistics/shipping/shipment/service/command/ShipmentServiceApplication.kt)
- Verifies `ZoneId.systemDefault() == ZoneId.of("UTC")` in `main(...)` before `runApplication` (satisfies `ADR-0017` fail-fast rule).
- Prints code source locations of `ParcelPublicIdCodec`, `GetShipmentViewHandler`, and `ParcelPublicIdBase32Codec` to stdout on startup.
- `@SpringBootApplication(scanBasePackages = ["ip.logistics.shipping.parcel", "ip.logistics.platform.security", "ip.logistics.shipping.shipment.service.confg"])`.
  - `[OBSERVED]` `ip.logistics.platform.http` (where `Errors.kt` resides) is **not** in `scanBasePackages` (and `Errors.kt` has no `@RestControllerAdvice`).

Explicit bean wiring in [ParcelConfig.kt](../../services/shipment-service/src/main/kotlin/ip/logistics/shipping/shipment/service/confg/ParcelConfig.kt):
- `clock(): Clock = Clock.systemUTC()`
- `publicIdService(): PublicIdService = PublicIdServiceImpl()`
- `parcelPublicIdCodec(publicIdService): ParcelPublicIdCodec = ParcelPublicIdBase32Codec(publicIdService)`
- `createShipment(shipmentRepository, codec, eventBus, clock): CreateShipment = CreateShipmentHandler(...)`
- `getShipmentView(shipmentRepository, codec): GetShipmentView = GetShipmentViewHandler(codec, shipmentRepository)`

Component-scanned Spring beans under `ip.logistics.shipping.parcel` and `ip.logistics.platform.security`:
- `ParcelController`, `DevTokenController` (`@Profile("dev")`)
- `InMemoryShipmentRepository` (`@Service`), `InMemoryShipmentViewRepository` (`@Component`, unused by `GetShipmentViewHandler`), `InProcessEventBus` (`@Service`)
- `RandomUuidInternalParcelIdGenerator` (`@Component`, unused by `CreateShipmentHandler`)
- `ParcelsStaticAuth` (`@Order(0)`), `ParcelsDynamicAuth` (`@Order(1)`), `PermissionsProvider` (`@Component`) — **registered as beans but never invoked** (see Section 6)
- `SecurityCfg`, `DevJwtCfg` (`@Profile("dev")`)

---

## 3. Public Interfaces and Contracts

### HTTP Endpoints (Static Contract & Configuration)

| Method & Path | Controller | Configured Auth `[OBSERVED]` / Expected `[INFERRED]` | Request Body | Response |
| --- | --- | --- | --- | --- |
| `POST /api/shipping/v1/parcels` | `ParcelController.create` ([ParcelController.kt](../../adapters/inbound-web/src/main/kotlin/ip/logistics/shipping/parcel/adapter/inbound/web/controller/ParcelController.kt)) | Matched by `.anyRequest().authenticated()` (scope contributors not invoked in `SecurityCfg`; runtime auth `[UNVERIFIED]`, see Section 6) | `CreateShipmentRequestDto(fromLocker: String, toLocker: String, weightGrams: Int, size: String, clientOperationId: String?)` | `201 Created`, `Location: /api/shipping/v1/parcels/{trackingCode}`, `CreateShipmentResponseDto(trackingCode: String, status: String)` |
| `GET /api/shipping/v1/parcels/{trackingCode}` | `ParcelController.get` | Matched by `.anyRequest().authenticated()` (scope contributors not invoked in `SecurityCfg`; runtime auth `[UNVERIFIED]`, see Section 6) | Path variable `trackingCode` | `200 OK` with `ShipmentView` JSON (`trackingCode`, `status`, `fromLocker`, `toLocker`, `weightGrams`, `size`, `lastUpdatedAt`), or `404 Not Found` |
| `GET /dev/token?sub=...&scope=...` | `DevTokenController.token` (`@Profile("dev")`) | `permitAll()` | Query params `sub` (default `"user1"`), optional `scope` | `200 OK`, `{"access_token": "<HS256 JWT>"}` (TTL: `13600` seconds, `kid: "dev-hs256"`) |

- `[OBSERVED]` `ParcelController.get` returns application-layer `ShipmentView` directly instead of a web DTO (`ParcelResponseDto` exists but is unused).
- `[OBSERVED]` `contracts/http/openapi/ops-tracking.v1.yaml` is empty (0 bytes); no OpenAPI contract documents the shipment endpoints.
- `[OBSERVED]` No global `@RestControllerAdvice` is declared in inspected modules to map `IllegalArgumentException` (from blank `TrackingCode` or invalid Base32/prefix/version in `ParcelV1Codec`) or `Errors.*` exceptions to structured HTTP 4xx responses.
- `[OBSERVED]` `application.yml` configures Actuator exposure (`health,info,prometheus`) and `http.server.requests` histogram/SLOs (`5ms,10ms,25ms,50ms,100ms,250ms`), while neither `spring-boot-starter-actuator` nor `micrometer-registry-prometheus` is **explicitly declared** in inspected `build.gradle.kts` files. `[INFERRED]` / `[UNVERIFIED]` Actual presence or absence on the resolved runtime classpath was not checked (`OQ-02`).

### Application Ports `[OBSERVED]`
- Inbound: `CreateShipment`, `GetShipmentView`
- Outbound: `ShipmentRepository` (`save`, `get`), `ShipmentViewRepository` (`get`, `upsert` — unused), `ParcelPublicIdCodec` (`encode`, `decode`), `InternalParcelIdGenerator` (`newId` — unused), `EventBus` (`publish`, `subscribe`)

### Shared Library Contract: `public-id-codec`
- `PublicIdService` ([PublicIdService.kt](../../../../../libs/public-id-codec/src/main/kotlin/ip/logistics/codec/PublicIdService.kt)) defines `PublicIdType` (`TRACKING`, `COURIER`), `Version` (`Current`, `Exact(Int)`), `DecodedPublicId`, and `DecodeException` (`InvalidFormat`, `UnsupportedType`).
- `[OBSERVED]` `PublicIdServiceImpl` ([PublicIdServiceImpl.kt](../../../../../libs/public-id-codec/src/main/kotlin/ip/logistics/codec/PublicIdServiceImpl.kt)) only handles `TRACKING` + `Version.Current`:
  - `encode(...)` silently returns `""` (empty string) for any other `(type, version)`.
  - `decode(raw, expectedType)` **ignores `expectedType`** and unconditionally calls `ParcelV1Codec().decode(raw).uuid`.
- `[OBSERVED]` `ParcelV1Codec` ([ParcelV1Codec.kt](../../../../../libs/public-id-codec/src/main/kotlin/ip/logistics/codec/provider/ParcelV1Codec.kt)) formats IDs as `parcel-1-<Base32(16 bytes)>` and throws `IllegalArgumentException` via `require(...)` rather than `DecodeException`.
- `[OBSERVED]` `UuidBase32Codec` uses Apache `commons-codec` `Base32().encodeAsString(bytes).replace("=", "")` and allocates a new `Base32()` and `ByteBuffer` on every call; emits `DEBUG` logs on encode and decode.

---

## 4. Execution Flows

### `POST /api/shipping/v1/parcels` (CreateShipment) `[OBSERVED]`
1. Spring Security filter chain validates bearer HS256 JWT (under `dev` profile via `DevJwtCfg`; stateless session, CSRF disabled).
2. `ParcelController.create` constructs `CreateShipmentCommand` and calls `CreateShipmentHandler.handle(cmd)`.
3. Handler generates `ShipmentId(UUID.randomUUID())` and `now = Instant.now(clock)` (UTC).
4. `Shipment.create(...)` creates aggregate with status `AWAITING_DROPOFF` and returns `[ShipmentCreated(id, now)]`.
5. `InMemoryShipmentRepository.save(shipment)` stores shipment in `ConcurrentHashMap<UUID, Shipment>` and logs **two `INFO` lines** (`#Saved Parcel with id: ...`, `#Storage has ... rows`).
6. `events.forEach(bus::publish)` calls `InProcessEventBus.publish(...)` (currently iterates an empty `CopyOnWriteArrayList`).
7. `ParcelPublicIdBase32Codec.encode(id)` delegates to `PublicIdServiceImpl` -> `ParcelV1Codec` -> `UuidBase32Codec`.
8. Controller returns `201 Created` with `Location` header and `CreateShipmentResponseDto`.

### `GET /api/shipping/v1/parcels/{trackingCode}` (GetShipmentView) `[OBSERVED]`
1. Spring Security filter chain validates bearer JWT.
2. `ParcelController.get` logs at `INFO` (`Get parcel by public id: [...]`) and wraps path variable in `TrackingCode(trackingCode)`.
3. `GetShipmentViewHandler.handle(trackingCode)` decodes `trackingCode` via `ParcelPublicIdBase32Codec.decode(...)`.
4. Handler reads **directly from `ShipmentRepository.get(id)`** (`InMemoryShipmentRepository`).
5. If missing, returns `null` -> HTTP `404`. Otherwise allocates and returns a `ShipmentView` -> HTTP `200`.

### Historical Read Path `[HISTORICAL]`
- Prior to commits `4b8591e` and `8d91639` (merged in PR #4 `0be0f5e`, 2026-10-27), `GetShipmentViewHandler` read from `ShipmentViewRepository` (`InMemoryShipmentViewRepository`), which had no registered subscriber to populate it, causing `404` responses (`AGENTS.md`, `docs/RUNBOOK.md`).
- Those commits switched `GetShipmentViewHandler` and `ParcelConfig` to read directly from `ShipmentRepository` while leaving `ShipmentViewRepository` and `InProcessEventBus` in place.

---

## 5. Persistence and State Management

- `[OBSERVED]` All state is **process-local, non-persistent, and unbounded in memory**:
  - `InMemoryShipmentRepository.storage: ConcurrentHashMap<UUID, Shipment>` (no eviction, no size bound, lost on restart).
  - `InMemoryShipmentViewRepository.inMemoryStorage: ConcurrentHashMap<UUID, ShipmentView>` (unused).
- `[OBSERVED]` Despite the module name `adapters/outbound-jpa` and `application.yml` configuring:
  ```yaml
  spring:
    datasource:
      url: jdbc:postgresql://postgres:5432/app
      username: app
      password: pass
  ```
  no JDBC/JPA/Flyway/Liquibase starter is **explicitly declared** in `shipment` Gradle builds. `[INFERRED]` / `[UNVERIFIED]` Whether Spring Boot resolves a DataSource from the runtime classpath or ignores `spring.datasource.*` has **not** been executed in this session (see [verification.md](verification.md)).
- `[OBSERVED]` No transaction management (`@Transactional`) is present anywhere in `shipment`.
- `[OBSERVED]` `InMemoryShipmentRepository.storage` is declared `val storage = ...` (public, not private).

---

## 6. Security and Platform Dependencies (`platform-spring-boot`)

- **Observed static configuration `[OBSERVED]`:**
  - `SecurityCfg` ([SecurityCfg.kt](../../../../../platform-spring-boot/src/main/kotlin/ip/logistics/platform/security/SecurityCfg.kt)) disables CSRF, form login, and HTTP Basic; enforces `STATELESS` sessions; permits `/actuator/health`, `/actuator/info`, and `/dev/token`; configures `.anyRequest().authenticated()` with `oauth2ResourceServer { it.jwt {} }`; prints `>>> LOADING SecurityFilterChain from platform/SecurityCfg <<<` to stdout; and **injects `contributors: ObjectProvider<HttpAuthContributor>` without invoking it**.
  - `ParcelsStaticAuth`, `ParcelsDynamicAuth`, and `PermissionsProvider` match `/api/parcels/**` and `/api/parcels`, whereas `ParcelController` is mapped to `/api/shipping/v1/parcels`.
  - `/actuator/prometheus` is not listed in `permitAll()`.
  - `DevJwtCfg` (`@Profile("dev")`) hardcodes symmetric HS256 secret `"0123456789abcdef0123456789abcdef"` and `kid: "dev-hs256"`. Platform README explicitly marks this as dev-only and not production-grade.
  - `spring.profiles.active: dev` is set as default in `application.yml`.
  - No non-`dev` `JwtDecoder` / `issuer-uri` / `jwk-set-uri` is configured (`application.yml` comments them out).
- **Inferred runtime implication `[INFERRED]` / `[UNVERIFIED]`:** Based on static inspection alone, under `dev` profile any valid HS256 JWT signed with the hardcoded key (including empty `scope: ""` from `/dev/token?sub=123`) would likely be accepted on both `POST` and `GET` shipment endpoints, and scope checks (`SCOPE_read:parcel`, `SCOPE_create:parcel`) would not run. Actual HTTP authorization behavior was **not** executed or verified (`OQ-01`).

---

## 7. Event Publication and Consumption

- `[OBSERVED]` `EventBus` port has `publish(DomainEvent)` and `subscribe((DomainEvent) -> Unit)`.
- `[OBSERVED]` `InProcessEventBus` is a synchronous in-process `CopyOnWriteArrayList` dispatcher (`handlers.forEach { it(event) }`) — no async execution, durability, retry, outbox, or error isolation.
- `[OBSERVED]` `CreateShipmentHandler` is the only publisher (`ShipmentCreated`).
- `[OBSERVED]` **Zero subscribers** exist anywhere in the inspected repository. Published events are currently discarded.
- `[HISTORICAL]` `AGENTS.md` notes earlier discussions of an outbox/producer + async consumer populating the shipment view; no outbox or broker exists in current code.

---

## 8. Configuration, Logging, and Existing System Properties / Limitations

- **Server config** (`application.yml`): port `8080`, Tomcat `accept-count: 100`, `threads.max: 200`, `spring.application.name: shipping-shipment-service`, `spring.profiles.active: dev`.
- **Logging configuration** ([logback-spring.xml](../../services/shipment-service/src/main/resources/logback-spring.xml)):
  - `[OBSERVED]` Format pattern is `%d{yyyy-MM-dd HH:mm:ss.SSS}` (omits `T` and `'Z'`), which is a **formatting noncompliance** with `ADR-0016`/`ADR-0017` (`yyyy-MM-dd'T'HH:mm:ss.SSS'Z'`). It does **not** by itself mean timestamps are generated outside UTC: `ShipmentServiceApplicationKt.main` enforces `ZoneId.systemDefault() == UTC`, `bootRun` passes `-Duser.timezone=UTC`, and `ParcelConfig.clock()` uses `Clock.systemUTC()`.
  - `[OBSERVED]` `logback-spring.xml` enables `DEBUG` by default for `ip.logistics`, `org.apache.coyote.http11`, and `org.apache.tomcat.util.net`, writing to `logs/application.log`, `logs/http.log`, `logs/tcp.log`, and `CONSOLE` — diverging from `ADR-0018`'s rule that `DEBUG` is disabled in production (whether this is intended for local diagnostics is unknown; `OQ-09`).
  - `[OBSERVED]` `application.yml` also sets `logging.level.[ip.logistics]: DEBUG` and `logging.file.name: logs/app.log` (potential overlap with `logback-spring.xml`; runtime effect `[UNVERIFIED]`).
  - `[OBSERVED]` Per-request `INFO` logs exist in `ParcelController.get` (1 identifier) and `InMemoryShipmentRepository.save` (ID + `storage.size`); `DEBUG` logs exist in `InMemoryShipmentRepository.get` and `UuidBase32Codec` encode/decode. Note: lightweight `INFO` logs containing identifiers and sizes are **explicitly permitted** by `ADR-0018` (Section 2.1), so their presence is not an automatic ADR violation, though their high-RPS overhead remains a benchmarking consideration (`[INFERRED]`).
  - `[OBSERVED]` Log files are configured under relative `logs/`; historical logs exist in `logs/` and `domains/shipping/shipment/services/shipment-service/logs/`.
- **Experimental / unused code inside `shipment`:**
  - `[OBSERVED]` `Hyp001.kt` ([Hyp001.kt](../../libs/application/src/main/kotlin/ip/logistics/shipping/parcel/application/command/Hyp001.kt)) resides in `shipment-application`, uses `net.bytebuddy:byte-buddy:1.18.2`, generates and retains classes in memory (`doWorkSilentlySoft()`), and silently swallows exceptions (`doWorkSilentlyHard()`). It is not wired or called anywhere in `shipment` (`OQ-11`).
  - `[OBSERVED]` Unused active types: `LockerId`, `ParcelDetails`, `ParcelIdDto`, `RegisterParcelResult`, `ParcelResponseDto`, `InternalParcelIdGenerator` / `RandomUuidInternalParcelIdGenerator`, `ShipmentViewRepository` / `InMemoryShipmentViewRepository`. Commented-out file: `ParcelMappers.kt`. Empty module: `adapters/share` (`OQ-16`).
- **Known system properties & limitations:**
  - `[OBSERVED]` Process-local unbounded memory storage; no restart durability (`OQ-19`).
  - `[OBSERVED]` No explicit domain business-rule validation, no `@RestControllerAdvice`, and commented-out idempotency (`domain.md`, `OQ-14`, `OQ-15`).
  - `[OBSERVED]` Actuator/Micrometer deps are not explicitly declared (resolved runtime classpath `[UNVERIFIED]`; `OQ-02`).
  - `[OBSERVED]` `infra/compose/docker-compose.yml` references non-existent `../../services/core-kotlin`, and `prometheus.yml` targets `core-kotlin:8080`.
  - `[OBSERVED]` Synchronous `InProcessEventBus` with no subscribers.
