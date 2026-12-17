<p align="center">
  <img src="assets/java-project-mark.svg" alt="Java project mark with a stylized coffee cup" width="160" height="164">
</p>
<h1 align="center">Shipping Manager</h1>
<p align="center">A Java and Spring Boot REST API for shipping quotes, hypermedia-driven workflows, and shipment tracking in Brazil.</p>
<p align="center">
  <img src="https://img.shields.io/badge/Java-21-A24F00?style=for-the-badge&amp;labelColor=30363D" alt="Java 21">
  <img src="https://img.shields.io/badge/Spring_Boot-4.2.0-327324?style=for-the-badge&amp;labelColor=30363D" alt="Spring Boot 4.2.0">
  <img src="https://img.shields.io/badge/Maven-Wrapper-C71A36?style=for-the-badge&amp;labelColor=30363D" alt="Maven Wrapper">
  <img src="https://img.shields.io/badge/H2-2.5.252-0F5176?style=for-the-badge&amp;labelColor=30363D" alt="H2 Database 2.5.252">
  <a href=".github/workflows/ci.yml">
    <img src="https://img.shields.io/badge/CI-GitHub_Actions-216E39?style=for-the-badge&amp;labelColor=30363D" alt="Continuous integration with GitHub Actions">
  </a>
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/License-GPLv3-7356A8?style=for-the-badge&amp;labelColor=30363D" alt="Licensed under GPL-3.0-only">
  </a>
</p>

## 📖 Overview

Shipping Manager follows one package from a shipping quote to its final tracking event. A client can discover how to create a shipment, see which actions are legal now, and follow the resulting history. After dispatch, for example, cancellation disappears from the response and the server rejects any attempt to cancel.

Built for a Java design patterns challenge, this local educational project implements a [defined MVP](docs/MVP.md). [ViaCEP](https://viacep.com.br/) supplies real Brazilian postal information. All prices in Brazilian reais (BRL), business-day estimates, and shipment movements are simulated. No carrier receives an order.

## ✨ Features

- Compare ECONOMY, STANDARD, and EXPRESS across local, regional, and national routes.
- Calculate chargeable weight from actual weight and package volume, then exclude ineligible methods.
- Choose one option from a 24-hour quote and retain its price and delivery estimate.
- Dispatch a shipment, follow it to delivery, or cancel it while it is still in CREATED.
- Retrieve chronological tracking events and browse shipments by status and page.
- Follow HAL links and HAL-FORMS actions that change as quotes and shipments change.
- Keep quotes, shipments, and tracking history in a local file-backed H2 database across restarts.

## 🚀 Getting Started

### 📋 Prerequisites

Use Git and a JDK 21 installation with `java` on your PATH. A local Maven installation is optional. The Maven Wrapper downloads the pinned Apache Maven 3.9.16 distribution on first use so developers and CI use the same Maven version. A live quote needs outbound HTTPS access to ViaCEP. The automated tests use simulated postal responses. H2 runs inside the application.

### ▶️ Build and Run

Clone the project with an account that has repository access.

```bash
git clone https://github.com/yurijserrano/shipping-manager.git
cd shipping-manager
```

Build the executable JAR and run the full test suite from the repository root. We recommend using the **Maven Wrapper** command for your shell.

**Windows PowerShell**

```powershell
.\mvnw.cmd -B -ntp clean verify
```

**Linux or macOS**

```bash
./mvnw -B -ntp clean verify
```

**Alternative with a local Maven installation**

If you already have Apache Maven on your PATH, you can use this equivalent command instead. The project was verified with Maven 3.9.16. A minimum supported Maven version has not been established.

```bash
mvn -B -ntp clean verify
```

After `BUILD SUCCESS`, start the application in the same directory on either platform.

```bash
java -jar target/shipping-manager-0.1.0-SNAPSHOT.jar
```

Wait for the startup message, then open [Swagger UI](http://127.0.0.1:8080/swagger-ui.html) or inspect the OpenAPI document as [JSON](http://127.0.0.1:8080/v3/api-docs) or [YAML](http://127.0.0.1:8080/v3/api-docs.yaml). The server listens on loopback. Press Ctrl+C in the server terminal to shut it down normally.

### 💾 Local Storage

The default database file is `./data/shipping-manager.mv.db`, relative to the working directory. Flyway applies the [schema migrations](src/main/resources/db/migration) and Hibernate validates the resulting schema. To keep a demo separate, use this alternative start command with a fresh file stem, omitting the extension.

```bash
java -jar target/shipping-manager-0.1.0-SNAPSHOT.jar --shipping.database.path=./data/demo
```

Use the same working directory and file stem to resume. For a guided run with a fresh database, follow the [Postman guide](docs/postman/POSTMAN_GUIDE.md).

## 📦 From Quote to Delivery

### ⚖️ Calculate a Quote

Send the following JSON to the quote registration target discovered at the API root. The example travels from São Paulo to Campinas, another municipality in the same state. Both CEPs are strings of exactly eight digits, including leading zeros.

```json
{
  "origin": "01001000",
  "destination": "13010000",
  "actualWeightKg": 2.41,
  "lengthCm": 10,
  "widthCm": 10,
  "heightCm": 10
}
```

The service classifies a route as LOCAL within the same municipality, REGIONAL between municipalities in the same state, or NATIONAL across state lines. It uses the state and IBGE municipality codes returned by ViaCEP.

1. Divide the package volume in cubic centimeters by 6,000. Here, 1,000 / 6,000 is about 0.167 kg.
2. Take the greater of actual and volumetric weight. Round **up** to the next tenth of a kilogram, retaining exact tenths. Here, 2.41 kg becomes **2.5 kg**.
3. For each eligible method, add the base rate, chargeable weight times the per-kilogram rate, and the zone surcharge.

| REGIONAL option | Calculation in BRL | Price | Business days |
|---|---|---:|---:|
| ECONOMY | 8.00 + 2.5 × 2.00 + 5.00 | 18.00 | 5 |
| STANDARD | 12.00 + 2.5 × 3.00 + 8.00 | 27.50 | 3 |
| EXPRESS | 20.00 + 2.5 × 5.00 + 12.00 | 44.50 | 2 |

Each shipment contains one package. Actual weight must be positive. Actual and chargeable weights cannot exceed 30 kg. Each dimension must be 1–100 cm and their sum at most 200 cm. EXPRESS also requires a chargeable weight of at most 10 kg and no dimension above 60 cm.

### 🚚 Choose a Method and Track the Shipment

Choosing STANDARD in this example locks in **BRL 27.50 and 3 business days**. Submit the form's fixed `quoteId` and the selected `method` to its POST target. The response contains the shipment's `Location` and its first status, CREATED. A quote can create at most one shipment within 24 hours. Used and expired quotes stay readable with their original terms.

```mermaid
stateDiagram-v2
    [*] --> CREATED
    CREATED --> DISPATCHED
    CREATED --> CANCELLED
    DISPATCHED --> IN_TRANSIT
    IN_TRANSIT --> OUT_FOR_DELIVERY
    OUT_FOR_DELIVERY --> DELIVERED
    DELIVERED --> [*]
    CANCELLED --> [*]
```

Creation and each successful transition append one tracking event. Follow the tracking link to read five events for a completed delivery or two for a cancellation. Events use UTC timestamps and retain insertion order for ties. Rejected transitions add no events. Cancelling a shipment leaves the quote consumed.

## 🌐 REST API

### 🧭 Discover the Next Action

Start at [the API root](http://127.0.0.1:8080/api/v1). In a second terminal, use curl (`curl.exe` in Windows PowerShell) to request HAL.

```bash
curl -H "Accept: application/hal+json" http://127.0.0.1:8080/api/v1
```

This excerpt from the HAL response shows where to browse shipments and register a quote. The long keys identify link relations. Follow their origin-relative `href` values on the API server.

```json
{
  "_links": {
    "self": { "href": "/api/v1" },
    "https://github.com/yurijserrano/shipping-manager#rel-shipments": { "href": "/api/v1/shipments" },
    "https://github.com/yurijserrano/shipping-manager#rel-register-quote": { "href": "/api/v1/quotes" }
  }
}
```

Request `application/prs.hal-forms+json` to discover actions. The root's default template describes the quote POST. Send the package above as `application/json` to its `target`. The available quote returns another POST template with the fixed quote ID and eligible methods. Choose STANDARD and submit that form to create a shipment.

The CREATED shipment advertises this HAL-FORMS template. The example replaces the returned UUID with `{id}`.

```json
{
  "_templates": {
    "default": {
      "method": "PATCH",
      "target": "/api/v1/shipments/{id}/status",
      "contentType": "application/json",
      "properties": [
        {
          "name": "status",
          "type": "text",
          "required": true,
          "options": {
            "inline": ["DISPATCHED", "CANCELLED"],
            "maxItems": 1,
            "minItems": 1
          }
        }
      ]
    }
  }
}
```

Use the actual target and send `{"status":"DISPATCHED"}` with the advertised method and content type. Read the new template before sending another command. Its only choice is now IN_TRANSIT. Terminal shipments offer a GET template and omit the change-status link.

These workflows demonstrate **Richardson Level 3** through state-aware hypermedia controls (HATEOAS). The server independently validates every command, including commands based on stale responses. The maturity level describes the observed navigation and affordances. It does not establish compliance with every REST constraint.

### 🛣️ Operations

All nine operations share the versioned prefix `/api/v1`. Each request carries its own inputs. Clients can follow links without a server-side conversation or session.

| Method | Resource | Success | Purpose |
|---|---|---|---|
| GET | `/api/v1` | 200 | Discover the catalog, shipment collection, and quote action |
| GET | `/api/v1/shipping-methods` | 200 | List supported methods |
| POST | `/api/v1/quotes` | 201 | Quote a package and save its options |
| GET | `/api/v1/quotes/{id}` | 200 | Read original terms and current availability |
| POST | `/api/v1/shipments` | 201 | Consume an eligible quote and create a shipment |
| GET | `/api/v1/shipments` | 200 | Browse or filter shipments |
| GET | `/api/v1/shipments/{id}` | 200 | Inspect the selected terms and current state |
| PATCH | `/api/v1/shipments/{id}/status` | 200 | Advance or cancel a shipment |
| GET | `/api/v1/shipments/{id}/tracking` | 200 | Read the immutable event history |

### 📄 Paging, Headers, and Errors

To find dispatched shipments, request the first ten results from the discovered collection.

```http
GET /api/v1/shipments?status=DISPATCHED&page=0&size=10
```

- **Paging.** Pages start at zero. The default size is 20 and the allowed range is 1–100. Results sort by creation time descending, then UUID ascending. Navigation links preserve the filter and page size.
- **Headers.** A 201 response includes `Location`. The API sets `Cache-Control: no-store` and `Vary: Accept`. Use `Content-Type: application/json` for commands and select HAL or HAL-FORMS with `Accept`.
- **Problem Details.** Include `application/problem+json` in `Accept` for [RFC 9457](https://www.rfc-editor.org/rfc/rfc9457) errors. The API returns `type`, `title`, `status`, `detail`, `instance`, and a stable `code`. Some validation failures also identify the affected fields. Excluding this media type can leave an error response without a body.

| HTTP status | Example |
|---|---|
| 400 / 404 | Invalid input or an unknown resource |
| 406 / 415 | No acceptable representation or unsupported request media type |
| 409 | A used or expired quote, or an invalid transition |
| 422 | A nonexistent CEP or an unavailable shipping method |
| 500 / 502 / 503 | Internal failure, invalid provider response, or temporary unavailability |

## 🛠️ Technology Stack

| Area | Technologies |
|---|---|
| Language and build | Java 21, Apache Maven 3.9.16 (provided by the Maven Wrapper and used for verification) |
| Web and integration | Spring Boot 4.2.0, Spring MVC, Spring HATEOAS 3.2.0, Spring RestClient |
| Persistence | Spring Data JPA 4.2.0, Hibernate ORM 7.4.15.Final, H2 2.5.252, Flyway 12.11.0 |
| API documentation | springdoc-openapi 3.3.0, OpenAPI 3.1, Swagger UI |
| Automated tests | JUnit Jupiter 6.1.3, Mockito 5.24.0, MockMvc |
| Verification tools | GitHub Actions, Postman Desktop, Postman Collection v2.1, Newman 6.2.3 |

## 🏗️ Architecture

The [Java packages](src/main/java/br/com/yuriserrano/shippingmanager) separate HTTP representations from business decisions and storage. Controllers validate input and call `ShippingFacade`. Assemblers turn domain snapshots into representations. JPA entities stay inside the persistence package.

```mermaid
flowchart TD
    API["REST controllers"] --> F["ShippingFacade"]
    F --> Q["QuoteRegistration"]
    F --> S["ShipmentService"]
    F -->|Shipment reads| R["Repository interfaces"]
    Q --> E["QuoteService"]
    E --> P["PostalCodeProvider"]
    P --> V["ViaCepAdapter"]
    V -->|HTTP| X["ViaCEP"]
    E --> D["Domain: zones, weights and pricing strategies"]
    S --> L["Domain: Shipment and ShipmentStatus"]
    Q -->|Save and retrieve quotes| R
    S -->|Lock, update and append events| R
    R --> J["JPA repositories and Spring Data"]
    J --> DB[("H2")]
```

The arrows show calls through interfaces to their runtime implementations. `QuoteRegistration` keeps remote lookups outside the database write transaction. `ShipmentService` locks the relevant quote or shipment and commits the state change and its tracking event together. Listing reads the page and count in one repeatable-read transaction.

### 🧩 Design Patterns

| Pattern | Implementation and rationale |
|---|---|
| Strategy | `ShippingStrategies` evaluates one `ShippingStrategy` per method. `EconomyShippingStrategy`, `StandardShippingStrategy`, and `ExpressShippingStrategy` own their rates, estimates, and eligibility rules. EXPRESS restrictions stay out of the quote orchestration. |
| State | Each `ShipmentStatus` enum constant defines its successors. `Shipment.transitionTo` enforces the same choices that `ShipmentAssembler` advertises, keeping HTTP controls aligned with the lifecycle. |
| Facade | `ShippingFacade` gives controllers one entry point for the catalog, `QuoteRegistration`, `ShipmentService`, and shipment queries. Controllers can focus on the HTTP contract. |
| Adapter | `ViaCepAdapter` implements the application's `PostalCodeProvider` interface. It calls ViaCEP through RestClient and uses `ViaCepResponse` to validate and translate the payload. This integration adapter also acts as a gateway, shielding the domain from provider fields and failure formats. It adapts an HTTP service without inheriting from an SDK class. |
| Repository | `JpaQuoteRepository`, `JpaShipmentRepository`, and `JpaTrackingRepository` implement application interfaces. They isolate entity mapping, locking, and database queries from business logic. Repository is a persistence pattern. |
| Spring singleton scope | Spring manages one shared instance per bean definition per application context by default. `QuoteConfiguration` wires the pricing strategies, clock, and quote engine through dependency injection. The classes have no global access point or GoF Singleton instance management. |

## 🧪 Testing

Run the same Maven Wrapper `clean verify` command shown in Getting Started. The verified baseline is **444 tests across 42 suites**, with zero failures, errors, or skips. Tests cover pricing boundaries, timed quote expiry, concurrent use, transaction rollback, persistence, HTTP negotiation, and hypermedia navigation. Controlled clocks and simulated provider responses keep the suite independent of live ViaCEP availability.

| Validation | Scope and result |
|---|---|
| Independent technical audit | Architecture, domain rules, integration, persistence, and HTTP contracts were reviewed. A technical counter-analysis informed the fixes, followed by an independent review of the results. |
| PowerShell acceptance | 47 scenarios across 14 checkpoints passed, covering all nine operations and live ViaCEP lookups. Eight response bodies matched byte for byte after restarting the Java process. |
| Newman | Two complete runs with simulated ViaCEP responses, one using in-memory H2 and one using isolated file storage. All 123 assertions passed in each run. |
| Postman Desktop | Smoke test of both imports and request 01, Discover HAL. HTTP 200 and all four assertions passed. |

### 📬 Try the Postman Workflow

Import the [collection](docs/postman/ShippingManager.postman_collection.json) and [environment](docs/postman/ShippingManager.postman_environment.json). Select **Shipping Manager | Local** and follow the [step-by-step guide](docs/postman/POSTMAN_GUIDE.md). The 28 requests use 24 environment variables to carry links, identifiers, and progress between sends. Each write needs a separate confirmation. Start with an empty database and allow internet access for live postal lookups.

## ⚙️ Continuous Integration

The [Maven verification workflow](.github/workflows/ci.yml) runs on pushes to `main`, pull requests targeting `main`, and manual dispatch. GitHub Actions sets up Temurin 21 on Ubuntu 24.04, caches Maven dependencies, reports the build environment, and runs `./mvnw -B -ntp clean verify`.

## ⚠️ Limitations

- The application runs locally without authentication or authorization. Keep it on loopback. It is unsuitable for production.
- Quotes depend on ViaCEP. The client uses connection and read timeouts without automatic retries or a fallback provider. A timeout for one stage does not bound total request time.
- Prices and delivery windows are illustrative. The service estimates business days without calculating calendar dates or holidays.
- Flyway reports that H2 2.5.252 exceeds its last verified H2 version, 2.3.232. The migration and restart tests passed on the documented stack.

## 🔮 Future Improvements

Potential follow-up work includes correlating diagnostics across requests, reviewing dependency overrides as managed versions evolve, and evaluating a separate Newman job in CI. The current workflow runs Maven verification only.

## 👨‍💻 Author

**Yuri Serrano** · [@yurijserrano](https://github.com/yurijserrano)

## ⚖️ License

Copyright © 2026 Yuri Serrano.

This project is licensed under the GNU General Public License v3.0 only (GPL-3.0-only).

See the [LICENSE](LICENSE) file for the full license text.

Third-party dependencies remain under their respective licenses.
