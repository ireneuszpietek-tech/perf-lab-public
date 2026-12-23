# Domain Knowledge Baseline — `shipment`

| Metadata | Value |
| --- | --- |
| Document status | `accepted` |
| Source commit | `55e3cb5c6ad5bf1e22c9f972ef817d6ae33ec590` (`main`) |
| Assessment date | `2026-12-23` |
| Verification method | Static analysis |
| Runtime verification | Not performed |
| Uncommitted changes | `docs/RUNBOOK.md` (pre-existing edit: Gradle `bootRun` invocation); this `.ai/knowledge/` baseline (untracked) |

> **Scope:** `domains/shipping/shipment` (Bounded Context: `shipping`).
> **Purpose:** Evidence-based baseline of domain concepts, rules, operations, invariants, and lifecycle prior to agentic workflow adoption. Does **not** define new requirements.
>
> **Status tags used across the baseline:**
> - `[NORMATIVE]` — explicit, applicable rules and accepted decisions.
> - `[OBSERVED]` — facts directly established through source inspection.
> - `[INTENDED]` — documented intentions, planned capabilities, or TODOs.
> - `[INFERRED]` — conclusions derived from available evidence (not directly observed).
> - `[HISTORICAL]` — earlier observations or implementation states not revalidated.
> - `[UNKNOWN/CONFLICT]` — missing, ambiguous, or contradictory knowledge.
> - `[UNVERIFIED]` — claims requiring execution or additional evidence.

---

## 1. Domain Context and Terminology

- **Repository role** `[NORMATIVE]`: Experimental software engineering laboratory, not a commercial logistics product. The logistics domain is a constrained testbed for reproducible JVM and distributed-system experiments (`AGENTS.md`, `README.md`).
- **Bounded Context:** `shipping` `[NORMATIVE]` ([domains/README.md](../../../../README.md), [services/README.md](../../services/README.md)).
- **Execution unit naming** `[UNKNOWN/CONFLICT]`:
  - Directory, Gradle root project (`shipment`), and `services/README.md` call the unit **`shipment`** ("subdomena/agregat").
  - `domains/shipping/shipment/readme.md`, packages (`ip.logistics.parcel.domain.model`, `ip.logistics.shipping.parcel.*`), REST path (`/api/shipping/v1/parcels`), controller (`ParcelController`), and DTOs still frequently use **`parcel`**.
  - `Shipment` aggregate contains `ParcelSpec` and `ParcelDetails` also exists (unused). Whether `shipment` and `parcel` are synonyms or distinct domain concepts is **unspecified** (see [open-questions.md](open-questions.md)).
- **Key terms in code/docs:**
  - **Shipment** `[OBSERVED]` — aggregate created with origin locker, destination locker, parcel spec, status, and `updatedAt` timestamp (`Shipment.kt`).
  - **Parcel** `[INTENDED]` / `[UNKNOWN/CONFLICT]` — described in `domains/shipping/shipment/readme.md` as the aggregate representing an individual parcel; in current code represented as `ParcelSpec` (embedded value object) and unused `ParcelDetails`.
  - **Locker / `fromLocker` / `toLocker`** `[OBSERVED]` — origin and destination locker identifiers represented as plain `String` on `Shipment` and `CreateShipmentCommand`; an unused `LockerId(val uuid: UUID)` value object also exists.
  - **TrackingCode** `[OBSERVED]` — versioned, opaque external identifier exposed via HTTP APIs (`TrackingCode.kt`, `ParcelPublicIdBase32Codec.kt`).
  - **ShipmentId** `[OBSERVED]` — internal UUID-based aggregate identifier (`ShipmentId.kt`).
  - **Client operation ID (`clientOperationId`)** `[OBSERVED]` / `[INTENDED]` — optional `String?` field on `CreateShipmentCommand` and `CreateShipmentRequestDto`, commented as intended for POST idempotency, currently unused in handler logic.
  - **Capacity/failure concepts mentioned in root README** `[INTENDED]` — finite locker capacity, courier capacity limits, late/duplicate/out-of-order scanner events, queues, backpressure, retries (`README.md`). None of these are currently modeled in `domains/shipping/shipment/libs/domain`.

---

## 2. Domain Model (Entities, Aggregates, Value Objects)

All observed domain types reside in package `ip.logistics.parcel.domain.model` under `domains/shipping/shipment/libs/domain/src/main/kotlin/ip/logistics/parcel/domain/model/`.

| Type | Kind | Fields / Values | Source | Status |
| --- | --- | --- | --- | --- |
| `Shipment` | Aggregate class (private constructor, factory `create(...)`) | `id: ShipmentId`, `fromLocker: String`, `toLocker: String`, `spec: ParcelSpec`, `private var status: ShipmentStatus`, `private var updatedAt: Instant` | [Shipment.kt](../../libs/domain/src/main/kotlin/ip/logistics/parcel/domain/model/Shipment.kt) | `[OBSERVED]` |
| `ShipmentStatus` | Enum | `AWAITING_DROPOFF`, `CANCELLED`, `ACCEPTED`, `IN_TRANSIT` | [Shipment.kt](../../libs/domain/src/main/kotlin/ip/logistics/parcel/domain/model/Shipment.kt) | `[OBSERVED]` |
| `ParcelSpec` | Data class (value object) | `weightGrams: Int`, `size: String` | [Shipment.kt](../../libs/domain/src/main/kotlin/ip/logistics/parcel/domain/model/Shipment.kt) | `[OBSERVED]` |
| `ShipmentId` | `@JvmInline value class` | `value: UUID` | [ShipmentId.kt](../../libs/domain/src/main/kotlin/ip/logistics/parcel/domain/model/ShipmentId.kt) | `[OBSERVED]` |
| `TrackingCode` | `@JvmInline value class` | `value: String` (`require(value.isNotBlank())`) | [TrackingCode.kt](../../libs/domain/src/main/kotlin/ip/logistics/parcel/domain/model/TrackingCode.kt) | `[OBSERVED]` |
| `LockerId` | Data class (value object) | `uuid: UUID` | [LockerId.kt](../../libs/domain/src/main/kotlin/ip/logistics/parcel/domain/model/LockerId.kt) | `[OBSERVED]` — not referenced anywhere in `shipment` |
| `ParcelDetails` | Data class (value object) | `label: String` | [ParcelDetails.kt](../../libs/domain/src/main/kotlin/ip/logistics/parcel/domain/model/ParcelDetails.kt) | `[OBSERVED]` — not referenced anywhere in `shipment` |

Note on `Shipment` mutability `[OBSERVED]`: `status` and `updatedAt` are `private var` fields with read-only accessors `status()` and `updatedAt()`, but no mutating domain methods exist yet.

---

## 3. Supported Business Operations

| Operation | Inbound Port | Handler | Command / Input | Output | Status |
| --- | --- | --- | --- | --- | --- |
| Create shipment | `CreateShipment` ([CreateShipment.kt](../../libs/application/src/main/kotlin/ip/logistics/shipping/parcel/application/port/inbound/CreateShipment.kt)) | `CreateShipmentHandler` ([CreateShipmentHandler.kt](../../libs/application/src/main/kotlin/ip/logistics/shipping/parcel/application/command/CreateShipmentHandler.kt)) | `CreateShipmentCommand(fromLocker, toLocker, weightGrams, size, clientOperationId)` | `CreateShipmentResult(trackingCode, status)` | `[OBSERVED]` |
| Get shipment view | `GetShipmentView` ([GetShipmentView.kt](../../libs/application/src/main/kotlin/ip/logistics/shipping/parcel/application/port/inbound/GetShipmentView.kt)) | `GetShipmentViewHandler` ([GetShipmentViewHandler.kt](../../libs/application/src/main/kotlin/ip/logistics/shipping/parcel/application/query/GetShipmentViewHandler.kt)) | `TrackingCode` | `ShipmentView?` | `[OBSERVED]` |

Other operations mentioned in docs/comments but **not present in code** `[INTENDED]` (not proof that the requirement does not exist):
- Status transitions / parcel lifecycle updates (`domains/shipping/shipment/readme.md`, `ADR-0003`: `ShipParcelUseCase`).
- Label generation, pricing calculation, route assignment, tracking timeline (`domains/shipping/shipment/readme.md`, `ADR-0003`).
- Damaged, lost, returned workflows (`domains/shipping/shipment/readme.md`).
- Unused active class `RegisterParcelResult` ([RegisterParcelResult.kt](../../libs/application/src/main/kotlin/ip/logistics/shipping/parcel/application/command/RegisterParcelResult.kt)) and commented-out `toRegisterParcelCommand()` ([ParcelMappers.kt](../../adapters/inbound-web/src/main/kotlin/ip/logistics/shipping/parcel/adapter/inbound/web/mapper/ParcelMappers.kt)) suggest legacy or alternative naming (`[INFERRED]`; see `OQ-16`).

---

## 4. Business Rules and Invariants

### Normative / Documented Rules
- `[NORMATIVE]` **Public/private identifier separation** ([ADR-0010](../../../../../docs/architecture/adr/ADR-0010_Public_Private_Identifier_Pattern.md)): Internal aggregate ID is a UUID (ADR specifies "UUIDv7 (or time-based UUID)"), external ID is an opaque reversible string (e.g., `parcel-1-<Base32>`).
- `[NORMATIVE]` **External identifier encoding** ([ADR-0012](../../../../../docs/architecture/adr/ADR-0012_Base32_Encoding_Identifiers.md)): RFC 4648 Base32, uppercase alphabet (`A–Z 2–7`), no padding (`=`), reversible to 128-bit UUID.
- `[NORMATIVE]` **Centralized ID mapping** ([ADR-0019](../../../../../docs/architecture/adr/ADR-0019:_Centralized_PublicId_Library.md)): Single closed registry keyed by `(type, version)`; strict parsing with no silent fallbacks; adapters must not supply codecs or routing rules.
- `[NORMATIVE]` **UTC-first time handling** ([ADR-0016](../../../../../docs/architecture/adr/ADR-0016_Standardized_Handling_Time_Timezones_Timestamps.md), [ADR-0017](../../../../../docs/architecture/adr/ADR-0017_Time_Handling_Time_Zone_Strategy.md)): JVM timezone must be UTC (fail-fast at startup); internal points in time must use `Instant`; `LocalDateTime` is forbidden for instants; user/request timezones are explicit domain/request concepts (`X-User-Timezone`).

### Observed Input Constraints & Enforcement
- `[OBSERVED]` **Domain value object invariant:** `TrackingCode` rejects blank strings via `require(value.isNotBlank())` ([TrackingCode.kt](../../libs/domain/src/main/kotlin/ip/logistics/parcel/domain/model/TrackingCode.kt)).
- `[OBSERVED]` **Kotlin type / nullability constraints:** `fromLocker: String`, `toLocker: String`, `weightGrams: Int`, and `size: String` are non-nullable (only `clientOperationId: String?` is nullable) on both `CreateShipmentCommand` and `CreateShipmentRequestDto`. Runtime JSON deserialization enforcement is `[UNVERIFIED]`.
- `[OBSERVED]` **HTTP boundary annotation:** `ParcelController.create(...)` declares `@Valid`, though `CreateShipmentRequestDto` currently carries no Bean Validation constraint annotations.
- `[OBSERVED]` **Aggregate initialization:** `Shipment.create(...)` always initializes status to `ShipmentStatus.AWAITING_DROPOFF` and emits a single `ShipmentCreated(id, now)` event ([Shipment.kt](../../libs/domain/src/main/kotlin/ip/logistics/parcel/domain/model/Shipment.kt)).
- `[OBSERVED]` **ID generation:** `ShipmentId` is generated via `UUID.randomUUID()` (UUIDv4, differing from `ADR-0010`'s UUIDv7 specification) directly inside `CreateShipmentHandler.handle(...)`, bypassing `InternalParcelIdGenerator` (whose implementation also generates UUIDv4; see `OQ-06`).
- `[OBSERVED]` **Codec format checks:** `ParcelV1Codec.decode(...)` checks 3 `-`-separated parts, prefix `"parcel"`, version `"1"`, and a 16-byte Base32 payload ([system.md](system.md#shared-library-contract-public-id-codec)).
- `[OBSERVED]` **No explicit domain business-rule validation observed** for `fromLocker`, `toLocker`, `weightGrams` bounds (e.g., negative/zero weights), allowed `size` values, or `fromLocker == toLocker`. Absence of these checks does not establish that no requirement exists (`OQ-14`).
- `[OBSERVED]` **POST idempotency (`clientOperationId`)** is commented out in `CreateShipmentHandler.kt`; `[INFERRED]` repeated requests with the same `clientOperationId` are not deduplicated (`[UNVERIFIED]` at runtime; see `OQ-15`).

### Unspecified / Not Enforced vs Documented `[UNKNOWN/CONFLICT]`
- Weight, dimension, and parcel type validation rules are referenced in `domains/shipping/shipment/readme.md`, but no thresholds, allowed `size` values, or units beyond `weightGrams: Int` are defined.
- Locker existence, availability, capacity, and `fromLocker != toLocker` constraints are not specified.
- Absence of `X-User-Timezone` / user preferred timezone in `shipment` does not mean timezone rules are irrelevant; they are simply not modeled yet.
- Authorization rules for reading/creating shipments (who may access which shipment; tenant/customer ownership) are **unspecified** in domain/application layers.

---

## 5. Lifecycle and State Transitions

- `[OBSERVED]` Current `ShipmentStatus` values in `Shipment.kt`:
  - `AWAITING_DROPOFF` (only reachable state — set in `Shipment.create(...)`)
  - `CANCELLED` (declared, no transition implemented)
  - `ACCEPTED` (declared, no transition implemented)
  - `IN_TRANSIT` (declared, no transition implemented)
- `[OBSERVED]` No state transition methods, guards, or terminal-state rules exist in `Shipment`.
- `[UNKNOWN/CONFLICT]` Three different status vocabularies appear across the repository:
  1. **Current code (`Shipment.kt`):** `AWAITING_DROPOFF`, `CANCELLED`, `ACCEPTED`, `IN_TRANSIT`.
  2. **Module README (`domains/shipping/shipment/readme.md`):** `CREATED`, `REGISTERED`, `IN_TRANSIT`, `DELIVERED`, `RETURNED`, …
  3. **Commented mapper (`ParcelMappers.kt`):** `CREATED`, `IN_TRANSIT`, `DELIVERED`.
- `[UNKNOWN/CONFLICT]` Allowed transitions, cancellation rules, drop-off/acceptance triggers, and whether `DELIVERED`/`RETURNED`/`DAMAGED`/`LOST` belong in `ShipmentStatus` are unspecified.

---

## 6. Domain Events

- `[OBSERVED]` Interface: `sealed interface DomainEvent { val eventId: UUID; val occurredAt: Instant }` ([ShipmentCreated.kt](../../libs/domain/src/main/kotlin/ip/logistics/parcel/domain/model/ShipmentCreated.kt)).
- `[OBSERVED]` Implemented events:
  - `ShipmentCreated(shipmentId: ShipmentId, occurredAt: Instant, eventId: UUID = UUID.randomUUID())` — returned by `Shipment.create(...)` and published synchronously via `EventBus.publish(...)` in `CreateShipmentHandler.handle(...)`.
- `[INTENDED]` Module README mentions `ParcelCreated` and `ParcelDelivered`; `README.md` mentions scanner events arriving late, twice, or out of order. None are implemented in `shipment`.
- `[OBSERVED]` `eventId` is generated with `UUID.randomUUID()` (not injected or UUIDv7); event schema versioning, ordering guarantees, and delivery semantics (at-least-once / exactly-once / idempotent consumers) are unspecified.

---

## 7. Known and Unspecified Business Requirements

- **Known (from docs/ADRs):**
  - `[NORMATIVE]` Opaque, reversible, versioned Base32 public tracking codes decoupled from internal UUIDs (`ADR-0010`, `ADR-0012`, `ADR-0019`; applicability/alignment open in `OQ-06`, `OQ-07`).
  - `[NORMATIVE]` UTC timestamps (`Instant`) across backend logic and APIs (`ADR-0016`, `ADR-0017`).
  - `[NORMATIVE]` Domain logic isolated from frameworks (`ADR-0001`, `ADR-0002`, `ADR-0004`) and kept lightweight (`docs/overview/goals.md`).
  - `[INTENDED]` Research-scenario needs for **HYP-001** (not contractual business requirements): repeatable REST operation returning consistent successful responses across baseline vs lower-allocation variants (`docs/research/HYP-001-tail-latency-driven-gc-pressure/HYP-001-tail-latency-driven-allocation-rate-gc-pressure.md`).
- **Unspecified (do not assume absent):**
  - Valid locker code format, locker existence, and finite locker capacity behavior.
  - Allowed parcel sizes, weight bounds, and validation error semantics.
  - Idempotency contract for `clientOperationId` (TTL, conflict handling when payload differs, scope per client/tenant).
  - Full shipment lifecycle and allowed state transitions.
  - Multi-tenancy, customer/courier identity, and ownership-based access control.
  - Pricing, label generation, routing, and tracking timeline boundaries (whether inside `shipment` or separate execution units).
  - Consistency requirements between write model and read model (strong vs eventual; whether CQRS read projection is a real requirement or an experiment variable).
