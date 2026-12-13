# Shipping Manager MVP

## 1. Scope

Shipping Manager is an original Java portfolio project for a Spring Boot and design patterns challenge.
This specification defines the release contract. See [the roadmap](../ROADMAP.md) for delivery order and
[project status](../PROJECT_STATUS.md) for implemented capabilities. Changes require explicit approval.

## 2. Project identity

| Setting | Value |
|---|---|
| Author | Yuri Serrano |
| Private repository | [yurijserrano/shipping-manager](https://github.com/yurijserrano/shipping-manager) |
| Remote and default branch | `origin/main` |
| Maven coordinates | `br.com.yuriserrano:shipping-manager` |
| Base package | `br.com.yuriserrano.shippingmanager` |
| Entry point | `ShippingManagerApplication` |
| Development version | `0.1.0-SNAPSHOT` |
| Target release and license | `1.0.0`, GPL-3.0-only |
| Languages | English for code and technical documentation, Brazilian Portuguese for execution reports |

## 3. Approved MVP Specification

### 3.1. Business Context

Shipping Manager simulates a domestic shipping management platform for Brazilian e-commerce operations.

The application must support the complete workflow from shipping quotation to shipment creation, lifecycle management, and delivery tracking.

Shipping prices and delivery estimates are simulated business rules. They must not be presented as actual carrier quotations.

### 3.2. Functional Requirements

All 21 requirements are mandatory for release 1.0.0.

- RF-01: Validate origin and destination postal codes.
- RF-02: Retrieve postal code location information through ViaCEP.
- RF-03: Classify the shipping zone.
- RF-04: Validate package weight and dimensions.
- RF-05: Calculate volumetric and chargeable weights.
- RF-06: Calculate shipping quotes for multiple shipping methods.
- RF-07: Enforce shipping-method-specific eligibility restrictions.
- RF-08: Persist quotes and their available shipping options.
- RF-09: Retrieve existing quotes.
- RF-10: Enforce quote expiration and usage rules.
- RF-11: Create shipments from valid quotes.
- RF-12: Retrieve individual shipments.
- RF-13: List shipments with pagination and status filtering.
- RF-14: Enforce shipment lifecycle transitions.
- RF-15: Cancel shipments according to business rules.
- RF-16: Record immutable shipment tracking events.
- RF-17: Retrieve shipment tracking history.
- RF-18: Preserve application data across restarts.
- RF-19: Provide standardized HTTP error responses.
- RF-20: Provide interactive API documentation through OpenAPI and Swagger UI.
- RF-21: Implement Richardson Maturity Model Level 3 through meaningful, state-aware HATEOAS controls.

There are no optional features within the approved MVP.

### 3.3. External API Integration

ViaCEP is the only mandatory external API.

[ViaCEP official reference](https://viacep.com.br/)

Use ViaCEP to retrieve postal code information, municipality identifiers, and Brazilian state information.

- Use Spring RestClient.
- Be encapsulated behind a PostalCodeProvider contract.
- Implement the Adapter Pattern through a ViaCepAdapter.
- Configure explicit connection and response timeouts.
- Distinguish malformed postal codes, nonexistent postal codes, unavailable upstream services, timeouts, and malformed upstream responses.
- Avoid exposing internal upstream implementation details to API consumers.
- Avoid real network calls in automated tests.
- Use deterministic simulated HTTP responses for integration testing.

Do not introduce additional postal code providers, retries, caching, circuit breakers, or fallback providers within the MVP.

### 3.4. Shipping Zones

| Zone | Classification |
|---|---|
| LOCAL | Origin and destination belong to the same municipality |
| REGIONAL | Different municipalities within the same Brazilian state |
| NATIONAL | Origin and destination belong to different Brazilian states |

Use municipality identifiers provided by ViaCEP to distinguish municipalities with identical names.

Geolocation and physical distance calculation are outside the MVP.

### 3.5. Shipping Methods

Support exactly three shipping methods.

- ECONOMY
- STANDARD
- EXPRESS

Each method must implement its own pricing, delivery estimate, and eligibility behavior through the Strategy Pattern.

### 3.6. Package Constraints

| Attribute | Constraint |
|---|---|
| Actual weight | Greater than zero and no more than 30 kg |
| Length | 1–100 cm, inclusive |
| Width | 1–100 cm, inclusive |
| Height | 1–100 cm, inclusive |
| Sum of dimensions | No more than 200 cm |
| Chargeable weight | No more than 30 kg |
| Number of packages | Exactly one package per shipment |

#### Additional EXPRESS restrictions

- Chargeable weight must not exceed 10 kg.
- No individual dimension may exceed 60 cm.

An ineligible shipping method must not appear among the available quote options.

### 3.7. Weight Calculation

#### Volumetric weight

    volumetricWeight = (lengthCm × widthCm × heightCm) / 6000

The divisor represents a simulated commercial volumetric conversion factor of 6000 cubic centimeters per kilogram, based on an established logistics practice.

Represent the divisor through a clearly named constant.

#### Chargeable weight

    chargeableWeight = max(actualWeight, volumetricWeight)

Round chargeable weight upward to the next multiple of 0.1 kg, preserving exact multiples.

Ensure that intermediate arithmetic does not introduce premature rounding errors.

Use BigDecimal for monetary and weight calculations where exact decimal arithmetic is required.

Do not use floating-point arithmetic for monetary values.

### 3.8. Shipping Price Calculation

#### Price formula

    price = baseRate + (chargeableWeight × ratePerKg) + zoneSurcharge

#### Base pricing

| Method | Base rate (BRL) | Rate per kg (BRL) |
|---|---:|---:|
| ECONOMY | 8.00 | 2.00 |
| STANDARD | 12.00 | 3.00 |
| EXPRESS | 20.00 | 5.00 |

#### Zone surcharges

| Zone | ECONOMY | STANDARD | EXPRESS |
|---|---:|---:|---:|
| LOCAL | 0.00 | 0.00 | 0.00 |
| REGIONAL | 5.00 | 8.00 | 12.00 |
| NATIONAL | 12.00 | 18.00 | 25.00 |

#### Estimated delivery business days

| Zone | ECONOMY | STANDARD | EXPRESS |
|---|---:|---:|---:|
| LOCAL | 3 | 2 | 1 |
| REGIONAL | 5 | 3 | 2 |
| NATIONAL | 8 | 5 | 3 |

Return estimates in business days. Do not calculate calendar delivery dates.

All monetary values must use BRL and an appropriate two-decimal monetary representation.

### 3.9. Quote Lifecycle

- Remain valid for 24 hours after creation.
- Preserve their originally calculated shipping options, prices, and delivery estimates.
- Allow the creation of at most one shipment.
- Reject shipment creation when expired.
- Reject shipment creation when already used.
- Remain retrievable after expiration or usage.
- Remain consumed even if the associated shipment is subsequently cancelled.

Quote expiration must be evaluated using a testable time abstraction, such as an injected Clock.

The system must prevent concurrent requests from consuming the same quote more than once.

### 3.10. Shipment Lifecycle

- CREATED
- DISPATCHED
- IN_TRANSIT
- OUT_FOR_DELIVERY
- DELIVERED
- CANCELLED

#### Allowed transitions

| Current state | Allowed next states |
|---|---|
| CREATED | DISPATCHED, CANCELLED |
| DISPATCHED | IN_TRANSIT |
| IN_TRANSIT | OUT_FOR_DELIVERY |
| OUT_FOR_DELIVERY | DELIVERED |
| DELIVERED | None |
| CANCELLED | None |

Reject skipped transitions, backward transitions, repeated transitions, and transitions from terminal states.

Shipments may only be cancelled while in the CREATED state.

Each shipment must preserve the selected quote option's original price and delivery estimate.

### 3.11. Tracking

Creating a shipment must record its initial CREATED tracking event.

Every successful shipment state transition must record a corresponding tracking event.

Updating the shipment state and recording its tracking event must occur within the same database transaction.

Tracking events must be chronologically retrievable and immutable through the REST API.

The shipment lifecycle and tracking history must remain consistent under concurrent operations.

## 4. Mandatory Design Patterns

### 4.1. Strategy

Use independent shipping calculation strategies for ECONOMY, STANDARD, and EXPRESS.

The quote engine must not rely on a centralized conditional structure implementing all shipping-method-specific business rules.

### 4.2. Facade

Use a ShippingFacade to simplify access to the application's use cases.

The facade must coordinate appropriate services without becoming a God Object or duplicating domain rules.

### 4.3. Singleton

Use Spring-managed singleton-scoped beans and constructor-based dependency injection.

Keep singleton services stateless with respect to individual requests.

Do not introduce manually managed global singleton instances.

Spring singleton scope gives each container one shared instance per bean definition. The classical GoF Singleton controls construction and access within the class itself. Document this distinction when reviewing the implementation.

### 4.4. Adapter

Encapsulate ViaCEP integration through a PostalCodeProvider contract and an appropriate adapter implementation.

Domain and application services must not depend directly on ViaCEP-specific response structures.

### 4.5. State

Implement the shipment lifecycle using a genuine State Pattern.

Encapsulate state-specific transition behavior and expose allowed transitions through a consistent domain mechanism.

Persist shipment states as enum values. Keep behavioral state objects out of persistence.

The hypermedia representation must derive available shipment actions from the same authoritative business rules used to enforce state transitions.

### 4.6. Repository

Use Spring Data JPA repositories for persistence.

Repository is a persistence pattern outside the 23 classical GoF patterns.

### 4.7. Additional Patterns

Do not force Factory Method, Builder, Proxy, Observer, Decorator, Chain of Responsibility, or other patterns into the implementation merely to increase the number of patterns.

Framework-provided proxy behavior may be used naturally where appropriate.

Any additional architectural pattern requiring new complexity must be justified before introduction.

## 5. REST API Contract

Use the versioned base path `/api/v1`.

The MVP contains exactly nine functional HTTP endpoints, excluding framework-generated documentation endpoints.

| Method | Endpoint | Responsibility |
|---|---|---|
| GET | /api/v1 | Discover API resources and entry points |
| GET | /api/v1/shipping-methods | Retrieve the shipping method catalog |
| POST | /api/v1/quotes | Create a shipping quote |
| GET | /api/v1/quotes/{id} | Retrieve a quote |
| POST | /api/v1/shipments | Create a shipment |
| GET | /api/v1/shipments | List shipments |
| GET | /api/v1/shipments/{id} | Retrieve a shipment |
| PATCH | /api/v1/shipments/{id}/status | Transition or cancel a shipment |
| GET | /api/v1/shipments/{id}/tracking | Retrieve tracking history |

Shipment listing must support pagination and filtering by shipment status.

### Example request

    GET /api/v1/shipments?status=IN_TRANSIT&page=0&size=20

Use deterministic collection ordering.

Use appropriate HTTP semantics, including Location headers for newly created resources.

### Expected HTTP status codes

| Status | Application |
|---|---|
| 200 | Successful retrieval or update |
| 201 | Successfully created resource |
| 400 | Invalid request format or invalid input attributes |
| 404 | Resource not found |
| 409 | Invalid lifecycle transition, expired or consumed quote |
| 422 | Nonexistent postal code or ineligible shipping option |
| 500 | Unexpected internal error |
| 502 | Invalid upstream response |
| 503 | Temporary upstream unavailability or timeout |

Use Spring ProblemDetail and application/problem+json for standardized error responses.

Do not expose stack traces, credentials, or implementation details through HTTP errors.

## 6. Richardson Maturity Model Level 3

This is a mandatory MVP requirement.

- Resource-oriented endpoints.
- Correct HTTP method semantics.
- Appropriate HTTP status codes.
- Meaningful hypermedia controls.
- Stateless request handling.
- Resource discovery through an API entry point.

Use Spring HATEOAS and framework-supported hypermedia representations.

Support HAL using application/hal+json and HAL-FORMS using application/prs.hal-forms+json, including appropriate content negotiation.

Use suitable framework abstractions such as RepresentationModelAssembler, EntityModel, CollectionModel, and PagedModel where they provide value.

Do not expose JPA entities directly as HTTP response models.

Do not manually concatenate resource URLs throughout the application.

Generate links using controller mappings and Spring HATEOAS facilities.

### 6.1. Resource Discovery

The API root must provide controls for discovering the shipping method catalog, shipment collection, quote creation, and other applicable entry points.

Clients must not be required to hardcode every resource URI.

### 6.2. State-Aware Hypermedia

Hypermedia controls must reflect actual business capabilities.

#### State-dependent examples

- A valid, unused quote exposes the shipment creation operation.
- An expired or consumed quote does not expose shipment creation.
- A CREATED shipment exposes its allowed transition operation, including dispatch and cancellation.
- A DISPATCHED shipment exposes the transition to IN_TRANSIT.
- Terminal shipments expose no status transition controls.
- Shipments expose their tracking resources.

Use HAL-FORMS affordances to communicate HTTP mutation methods and relevant input properties.

Where an operation has state-dependent allowed values, expose those values through appropriate hypermedia controls or HAL-FORMS option metadata.

Do not represent unsupported operations as available actions.

Do not duplicate shipment transition rules within representation assemblers.

Absence of an action in a hypermedia representation must never replace server-side validation.

### 6.3. Collection Navigation

Paginated resources must provide appropriate navigation links, including self, first, last, previous, and next where applicable.

Preserve active filters when generating pagination links.

Handle empty collections and pagination boundaries consistently.

### 6.4. Validation

Automated tests must cover all of the following.

- Hypermedia media types and content negotiation.
- API root resource discovery.
- Resource self and relationship links.
- HAL-FORMS mutation affordances.
- State-dependent action availability.
- Expired and consumed quote behavior.
- Terminal shipment behavior.
- Filter-preserving pagination.
- Hypermedia navigation through the complete shipping workflow.

Swagger documentation alone does not satisfy Richardson Maturity Model Level 3.

Adding only self links does not satisfy this requirement.

## 7. Technology Stack

- Java 21 LTS.
- Spring Boot 4.2.x, subject to stable dependency compatibility verification.
- Spring MVC.
- Spring IoC and dependency injection.
- Spring Data JPA.
- Hibernate.
- H2 Database.
- Flyway.
- Spring RestClient.
- Spring HATEOAS.
- Jakarta Bean Validation.
- Springdoc OpenAPI.
- Swagger UI.
- JUnit Jupiter.
- Mockito.
- MockMvc.
- Maven.
- Git.
- GitHub.
- GitHub Actions.

Verify stable versions through authoritative documentation and dependency repositories.

Springdoc 3.2.1 is the identified stable candidate. Verify compatibility before selecting the exact dependency version.

### Official references

<https://docs.spring.io/spring-boot/system-requirements.html>

<https://springdoc.org/>

<https://docs.spring.io/spring-hateoas/docs/current/reference/html/>

<https://martinfowler.com/articles/richardsonMaturityModel.html>

Do not use SNAPSHOT, milestone, or release-candidate versions of external dependencies.

The project's own development version may use the SNAPSHOT suffix.

Do not independently override Spring Boot-managed transitive dependency versions without a documented necessity.

If the proposed dependency combination cannot be resolved or validated, report the evidence and do not silently downgrade or replace the approved technology stack.

### 7.1. Persistence

Use a file-backed H2 database for normal local execution.

Use isolated H2 databases for automated tests.

Use Flyway as the schema migration authority.

Hibernate must not independently create or modify the persistent database schema.

Introduce persistence configuration and database artifacts when required by the corresponding roadmap phase.

### 7.2. Architectural Guidelines

- Use a straightforward layered architecture.
- Apply SOLID principles pragmatically.
- Use constructor dependency injection.
- Separate domain behavior, application services, HTTP representations, persistence, and external integration responsibilities.
- Keep Spring-managed services appropriately thread-safe.
- Avoid premature abstractions.
- Avoid unnecessary interfaces.
- Avoid empty packages and placeholder classes.
- Avoid Lombok.
- Avoid MapStruct.
- Avoid unnecessary dependencies.
- Do not require Docker.
- Do not introduce microservices.
- Do not introduce authentication during the MVP.
- Do not store customer personal information.
- Treat the MVP as a local educational application. It lacks authentication and authorization and is unsuitable for production.

## 8. Explicitly Out of Scope

- Real carrier integrations.
- BrasilAPI or additional postal code providers.
- Postal code fallback providers.
- Geolocation.
- Physical distance calculations.
- Same-day delivery.
- Shipping insurance.
- Scheduled delivery.
- Notifications.
- Webhooks.
- Authentication and authorization.
- Customer registration.
- Multiple packages per shipment.
- Holiday calendars.
- Advanced caching.
- Circuit breakers.
- PostgreSQL.
- Containerization.
- Message brokers.
- Frontend applications.
- Cloud deployment.

Do not implement these features within release 1.0.0.

## 9. REST architecture and HTTP best practices

Richardson Maturity Model Level 3 is mandatory. Assess REST compliance and API quality independently.

The Shipping Manager API must also follow established REST architectural constraints, HTTP standards, and professional REST API design best practices.

### Applicable technical references

- Roy Fielding's REST architectural constraints.
- RFC 9110 — HTTP Semantics.
- RFC 9111 — HTTP Caching.
- RFC 9457 — Problem Details for HTTP APIs.
- RFC 8288 — Web Linking.
- RFC 5789 — PATCH Method for HTTP.
- RFC 3339 — Date and Time on the Internet.
- Richardson Maturity Model.
- Official Spring Framework and Spring HATEOAS documentation.
- OpenAPI Specification.

### Mandatory architecture and API quality checks

- Resource-oriented URI design.
- Correct HTTP method semantics.
- Appropriate HTTP status codes and response headers.
- Respect for safe and idempotent HTTP method semantics.
- Stateless request processing.
- Client-server separation.
- Uniform interface constraints.
- Layered system architecture.
- Explicit and appropriate HTTP caching policies.
- Correct content negotiation and media type handling.
- Consistent API versioning.
- Meaningful, state-aware HATEOAS controls.
- Correct HAL and HAL-FORMS representations.
- Consistent pagination, filtering, and deterministic sorting.
- Filter-preserving hypermedia pagination links.
- RFC 9457-compliant error representations.
- Syntactic and semantic input validation.
- Separation between persistence entities and HTTP representations.
- Transactional atomicity and concurrency protection.
- ISO 8601/RFC 3339-compatible timestamps represented in UTC.
- Exact monetary arithmetic.
- Consistent request and response contracts.
- Accurate OpenAPI documentation.
- Protection against unintended disclosure of internal implementation details.
- Automated HTTP contract and hypermedia validation.

Where conditional requests, cache validators, idempotency mechanisms, or other HTTP capabilities provide a concrete benefit, evaluate their applicability without introducing unnecessary complexity.

Do not add HTTP methods, endpoints, infrastructure, or business functionality solely to demonstrate a particular technical capability.

The optional REST code-on-demand constraint is not required.

Do not confuse stateless HTTP interactions with the absence of persistent business resource state.

Do not claim that Richardson Maturity Model Level 3 automatically establishes full REST architectural compliance.

Do not claim production readiness given the explicitly excluded authentication and authorization capabilities.

Phase 7 implements and tests the HTTP contracts. Phase 9 audits each requirement.

The final API audit must assess these requirements individually, provide supporting implementation and test evidence, and identify any justified non-applicable requirements.

These requirements strengthen the technical quality of the approved MVP without expanding its business scope.

## 10. Release acceptance criteria

Use this checklist alongside all requirements above. Phase 9 must trace each requirement to implementation and test evidence.

- [ ] RF-01 through RF-07 pass deterministic tests for validation, provider errors, zone selection, decimal boundaries, pricing, estimates and eligibility across all methods and zones.
- [ ] RF-08 through RF-11 preserve quoted terms across retrieval, expiry and cancellation. Test the 24-hour validity boundary with a controlled clock. Concurrent consumers create at most one shipment.
- [ ] RF-12 through RF-18 pass retrieval, filtering, pagination, transition, rollback, concurrency and restart tests. Tracking history matches every committed change.
- [ ] RF-19 through RF-21 pass HTTP contract tests across all nine endpoints. Verify errors, headers, negotiation, discovery, links, state-dependent controls and end-to-end navigation. Check OpenAPI and Swagger UI against those contracts.
- [ ] Review all six required pattern applications, layer boundaries, persistence ownership and scope exclusions. Complete the individual REST audit in section 9.
- [ ] Run the complete regression suite and verify CI. Resolve confirmed defects and revalidate the affected requirements.
- [ ] Complete the Phase 10 release checks in the [roadmap](../ROADMAP.md), including clean setup, documentation, license, version, tag and GitHub Release.
