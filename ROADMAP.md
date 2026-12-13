# Shipping Manager roadmap

Phases 0 and 1 are complete. Phase 2 is next and awaits authorization. A checked item records
completed work. Review [project status](PROJECT_STATUS.md) for evidence before resuming.
Progress depends on available resources and successful validation, with no fixed calendar dates.

## Phase 0 — Project Planning

Completed and approved.

## Phase 1 — Project Foundation

- [x] 1.1. Inspect the environment and existing workspace.
- [x] 1.2. Create the private GitHub repository.
- [x] 1.3. Initialize local Git version control and configure origin.
- [x] 1.4. Initialize the Spring Boot project.
- [x] 1.5. Configure the foundational build, dependencies, and gitignore.
- [x] 1.6. Validate the initial application build and startup test.
- [x] 1.7. Register the approved MVP specification, roadmap, and project status.
  Include [methodology](METHODOLOGY.md) and validate all four continuity documents.

## Phase 2 — Domain Model

- [ ] 2.1. Model shipping methods and shipping zones.
- [ ] 2.2. Model packages.
- [ ] 2.3. Implement package constraints.
- [ ] 2.4. Implement volumetric and chargeable weight calculation.
- [ ] 2.5. Model quotes and shipping options.
- [ ] 2.6. Model shipments and tracking events.
- [ ] 2.7. Validate domain invariants.

## Phase 3 — External API Integration

- [ ] 3.1. Define the PostalCodeProvider contract.
- [ ] 3.2. Implement ViaCepAdapter.
- [ ] 3.3. Implement upstream error handling and timeout configuration.
- [ ] 3.4. Implement shipping zone classification.
- [ ] 3.5. Validate integration using simulated upstream responses.

## Phase 4 — Shipping Quote Engine

- [ ] 4.1. Define the Strategy contract.
- [ ] 4.2. Implement ECONOMY.
- [ ] 4.3. Implement STANDARD.
- [ ] 4.4. Implement EXPRESS.
- [ ] 4.5. Implement eligible strategy selection.
- [ ] 4.6. Implement quote creation and expiration rules.
- [ ] 4.7. Validate prices, estimates, and restrictions.

## Phase 5 — Persistence

- [ ] 5.1. Configure H2.
- [ ] 5.2. Implement Flyway migrations.
- [ ] 5.3. Implement quote persistence.
- [ ] 5.4. Implement shipment persistence.
- [ ] 5.5. Implement tracking persistence.
- [ ] 5.6. Validate database integrity and persistence across restarts.

## Phase 6 — Shipment Lifecycle

- [ ] 6.1. Implement shipment creation.
- [ ] 6.2. Implement the State Pattern.
- [ ] 6.3. Implement shipment transitions.
- [ ] 6.4. Implement cancellation.
- [ ] 6.5. Implement tracking history.
- [ ] 6.6. Validate transactional atomicity and concurrency.
- [ ] 6.7. Validate the complete shipment lifecycle.

## Phase 7 — REST API and Hypermedia

- [ ] 7.1. Implement ShippingFacade.
- [ ] 7.2. Implement request and response DTOs.
- [ ] 7.3. Implement shipping method and quote endpoints.
- [ ] 7.4. Implement shipment endpoints.
- [ ] 7.5. Implement tracking endpoint.
- [ ] 7.6. Implement pagination and filtering.
- [ ] 7.7. Implement global HTTP error handling.
- [ ] 7.8. Implement API root resource discovery.
- [ ] 7.9. Implement HAL resource representations and relationship links.
- [ ] 7.10. Implement HAL-FORMS affordances and state-aware controls.
- [ ] 7.11. Implement hypermedia pagination.
- [ ] 7.12. Validate HTTP contracts and Richardson Maturity Model Level 3 behavior.

Apply [MVP sections 5, 6 and 9](docs/MVP.md) throughout Phase 7. Test the nine endpoints
with MockMvc, covering method semantics, headers, cache policies, UTC timestamps, validation,
Problem Details, negotiation, state-aware affordances and filter-preserving navigation.
Evaluate conditional requests, validators and idempotency where useful.

## Phase 8 — API Documentation and CI

- [ ] 8.1. Configure OpenAPI.
- [ ] 8.2. Configure Swagger UI.
- [ ] 8.3. Document HTTP and hypermedia contracts.
- [ ] 8.4. Configure GitHub Actions.
- [ ] 8.5. Validate interactive documentation and continuous integration.

## Phase 9 — Final Quality Assurance

- [ ] 9.1. Audit architecture.
- [ ] 9.2. Audit Design Patterns.
- [ ] 9.3. Audit business rules and domain invariants.
- [ ] 9.4. Audit persistence, transactions, and concurrency.
- [ ] 9.5. Audit REST semantics and HATEOAS.
- [ ] 9.6. Execute the complete regression suite.
- [ ] 9.7. Remediate confirmed defects.
- [ ] 9.8. Validate every approved MVP requirement.

For 9.5 and 9.8, assess each REST and HTTP requirement separately from the maturity level.
Record a result, implementation reference and test evidence for each applicable item.
Explain each non-applicable decision. Compare OpenAPI with observed HTTP behavior, run
the full hypermedia workflow and verify corrections before the release decision.

## Phase 10 — Release

- [ ] 10.1. Prepare the final English README.
- [ ] 10.2. Add project visual assets.
- [ ] 10.3. Add the GPL-3.0-only LICENSE.
- [ ] 10.4. Prepare CHANGELOG.md.
- [ ] 10.5. Validate setup and execution in a clean environment.
- [ ] 10.6. Set the final version to 1.0.0.
- [ ] 10.7. Create the v1.0.0 Git tag.
- [ ] 10.8. Create the GitHub Release.
- [ ] 10.9. Verify repository integrity and release consistency.
