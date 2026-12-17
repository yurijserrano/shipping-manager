# Changelog

Shipping Manager follows Semantic Versioning.

## 1.0.0 — 2026-12-17

Initial stable MVP for simulating domestic shipping in Brazil.

### ✨ Highlights

- Look up Brazilian postal codes through ViaCEP and compare eligible ECONOMY, STANDARD, and EXPRESS options by zone and chargeable weight.
- Create a shipment from a single-use, 24-hour quote and preserve its simulated BRL price and delivery estimate.
- Track a shipment through delivery or cancel it before dispatch. Browse shipments by status and page.

### 🏗️ Architecture and Technology

- Java 21 and Spring Boot expose nine REST operations under `/api/v1`, with HAL links, state-aware HAL-FORMS actions, and RFC 9457 Problem Details.
- A facade coordinates quote and shipment services. Pricing strategies, shipment states, and a ViaCEP adapter keep business decisions separate from HTTP concerns.
- Spring Data JPA and Hibernate persist quotes, shipments, and tracking events in file-backed H2. Flyway manages migrations. Status changes and tracking events commit together.

### ✅ Documentation and Validation

- The [README](README.md) covers setup, API discovery, architecture, and workflows. OpenAPI and Swagger UI document the running API.
- The [Postman guide](docs/postman/POSTMAN_GUIDE.md) walks through 28 requests using the [collection](docs/postman/ShippingManager.postman_collection.json) and [environment](docs/postman/ShippingManager.postman_environment.json).
- The Maven suite covers pricing, lifecycle rules, HTTP contracts, concurrency, and persistence across 444 tests in 42 suites. GitHub Actions runs the same verification.
- Manual acceptance covered live ViaCEP lookups and a process restart. Two full Newman runs used simulated postal responses. A Postman Desktop smoke test verified import and API discovery.
