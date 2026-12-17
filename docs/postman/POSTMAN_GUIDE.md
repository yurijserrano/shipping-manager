# Shipping Manager in Postman

Follow one parcel to delivery and cancel a second shipment. The walkthrough covers all nine [MVP operations](../MVP.md#5-rest-api-contract) in **28 individual sends**. It creates three quotes, two shipments and seven tracking events. Prices and estimates are simulations.

## Prepare a local run

Use a Git checkout containing this guide, Git, a Java 21 JDK on PATH, PowerShell 7 on Windows and a current Postman desktop app with scripting enabled. The Maven Wrapper downloads Maven and dependencies as needed. Leave port 8080 free. No separate database installation or API key is required.

Use a private workspace. The API has no authentication. Keep it on loopback. The application contacts ViaCEP for the sample postal codes in steps 05–07. You need internet access for those lookups. Never send private addresses or point the collection at a shared service.

### 1. Build in a fresh directory

From the repository root, run this block in PowerShell. It builds the committed revision in a new temporary directory so that a clean build leaves your checkout and earlier evidence intact. Save the printed directory path to resume later. The directory must remain available for the whole run.

~~~powershell
$ErrorActionPreference = 'Stop'
$run = Join-Path $env:TEMP ("shipping-postman-" + [guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $run | Out-Null
$zip = Join-Path $run 'source.zip'
$source = Join-Path $run 'source'
git archive --format=zip -o $zip HEAD
if ($LASTEXITCODE) { throw 'Could not export HEAD' }
Expand-Archive -LiteralPath $zip -DestinationPath $source
Push-Location $source
try {
    .\mvnw.cmd -B -ntp clean verify
    if ($LASTEXITCODE) { throw 'Build failed' }
} finally {
    Pop-Location
}
$jar = Join-Path $source 'target/shipping-manager-0.1.0-SNAPSHOT.jar'
$db = Join-Path $run 'postman'
$run
~~~

Continue only after **BUILD SUCCESS**. The reference build runs 444 tests in 42 suites. If the shell stops on an error, fix the prerequisite before starting Java.

### 2. Start the API

Use the same window. The database path is an absolute file stem. H2 adds the file extension and Flyway creates the schema. Keep the path override on every start. Never reuse, change or delete a Phase 9.5 database.

~~~powershell
$port = 8080
java -jar "$jar" "--server.address=127.0.0.1" "--server.port=$port" "--shipping.database.path=$db"
~~~

Wait for the startup log to confirm the port and `Started ShippingManagerApplication`. Leave the process running. If the port is occupied, choose a free port in the second block and change the port in Postman to match. Never proceed against a different process already on that port. [Swagger UI](http://127.0.0.1:8080/swagger-ui.html) is an optional reference. Avoid other writes during the walkthrough.

### 3. Import and select

1. In Postman, choose **Import** and select [ShippingManager.postman_collection.json](ShippingManager.postman_collection.json). Open **Shipping Manager | Guided API walkthrough** in Collections.
2. Import [ShippingManager.postman_environment.json](ShippingManager.postman_environment.json) the same way. In the environment selector, choose **Shipping Manager | Local**. Use a fresh environment for each new database.
3. Check local values in the selected environment. `baseUrl` must be `http://127.0.0.1:8080` or the matching loopback port, without a trailing slash. `nextStep` must be `01`. All other values start empty. Keep values local and retain the original files for future imports.

## Send one request at a time

Open the numbered request, review its method, URL, headers and body, then click **Send** once. Check the response and **Test Results** before proceeding. The collection uses `pm.execution.skipRequest()` to prevent accidental sends. If the Console reports that this function is unavailable, stop and update Postman. Use the individual requests throughout. Running a whole folder or collection cannot supply the per-write confirmations.

- **GET** reads data. Repeating a completed GET cannot advance the sequence, and its original assertions may fail after the state changes.
- **POST and PATCH** require a one-time confirmation. Immediately before sending, set the local environment value of `confirmStep` to the two digits at the start of the request name. For example, enter `05` for the first quote. Keep the leading zero. Do this even for rejection tests 09 and 21. The pre-request script clears the value on each write attempt.
- A skipped request has no HTTP result or passing tests. Check the Postman Console, selected environment, port, previous captures and `nextStep`. The collection never sends a second request from a script.
- After each successful check of the current step, the collection saves any captures and advances `nextStep`. Stop on any failed test or script error. A successful HTTP response alone does not establish a pass.

## Execution order

Use the five folders in order. Every response is checked for status, media type, `Cache-Control: no-store` and `Vary: Accept`. A 201 must give the resource's self link in `Location`. HAL uses `application/hal+json` and omits templates. HAL-FORMS uses `application/prs.hal-forms+json`. Commands use `application/json`. A negative case passes only with the expected `application/problem+json` response, including the RFC 9457 fields and application code.

### A. Discover and check the empty database

| Step | Send | Expected result |
|---|---|---|
| 01 | GET root as HAL | 200. Discover catalog, shipments and registration links. |
| 02 | GET root as HAL-FORMS | 200. Discover the POST target and six quote inputs. |
| 03 | GET catalog | 200. ECONOMY, STANDARD and EXPRESS with a link back to the root. |
| 04 | GET shipments | 200. Empty page 0, size 20, zero elements and pages. Stop if any shipment exists. |

### B. Compare quotes and eligibility

| Step | Send | Expected result |
|---|---|---|
| 05 | POST LOCAL | 201. Same municipality. Volumetric weight raises 1 kg to 4 kg. |
| 06 | POST REGIONAL | 201. Different municipalities in SP. Round 2.41 kg up to 2.5 kg. |
| 07 | POST NATIONAL | 201. SP to DF. Charge 10.4 kg and exclude EXPRESS above 10 kg. |
| 08 | GET LOCAL by Location | 200. Original options, fixed quote ID and creation form. |
| 09 | POST ineligible EXPRESS | 422 `METHOD_UNAVAILABLE`. Deliberately choose an unlisted method on NATIONAL. |
| 10 | GET NATIONAL | 200. Still unused and available with two eligible choices. |

The three examples use origin `01001000`. Each cell below shows **BRL / business days**. The assertions check these terms and the 24-hour validity interval.

| Destination | ECONOMY | STANDARD | EXPRESS |
|---|---:|---:|---:|
| LOCAL · `01001000` | 16.00 / 3 | 24.00 / 2 | 40.00 / 1 |
| REGIONAL · `13010000` | 18.00 / 5 | 27.50 / 3 | 44.50 / 2 |
| NATIONAL · `70150900` | 40.80 / 8 | 61.20 / 5 | Ineligible |

### C. Deliver a shipment

| Step | Send | Expected result |
|---|---|---|
| 11 | POST LOCAL with STANDARD | 201. CREATED at BRL 24.00 for 2 business days. Save the shipment and tracking links. |
| 12 | GET consumed LOCAL | 200. Terms remain visible. Only GET remains and creation is absent. |
| 13 | GET shipment by Location | 200. CREATED allows DISPATCHED and CANCELLED. |
| 14 | PATCH DISPATCHED | 200. Only IN_TRANSIT is offered. |
| 15 | PATCH IN_TRANSIT | 200. Only OUT_FOR_DELIVERY is offered. |
| 16 | PATCH OUT_FOR_DELIVERY | 200. Only DELIVERED is offered. |
| 17 | PATCH DELIVERED | 200. Terminal GET template and no change-status link. |
| 18 | GET delivery tracking | 200. Five events from CREATED through DELIVERED, in order with nondecreasing UTC times. |

### D. Cancel an independent shipment

| Step | Send | Expected result |
|---|---|---|
| 19 | POST REGIONAL with ECONOMY | 201. A separate CREATED shipment at BRL 18.00 for 5 business days. |
| 20 | PATCH CANCELLED | 200. No further transition is advertised. |
| 21 | POST the same REGIONAL selection | 409 `QUOTE_ALREADY_USED`. This single negative test intentionally attempts reuse after cancellation. |
| 22 | GET consumed REGIONAL | 200. The quote is unavailable and its creation control is absent. |
| 23 | GET cancellation tracking | 200. Exactly CREATED then CANCELLED. |

### E. Navigate pages and negotiate errors

| Step | Send | Expected result |
|---|---|---|
| 24 | GET page 0, size 1 | 200. Two shipments on two pages. The newer CANCELLED shipment is first. Save next. |
| 25 | GET the returned next link | 200. DELIVERED on page 1. Previous is present and next is absent. |
| 26 | GET DELIVERED, page 0, size 1 | 200. One terminal item. Self, first and last keep the filter. |
| 27 | GET with size 0 | 400 `INVALID_INPUT`. The invalid page size is rejected. |
| 28 | GET root with HAL excluded and Problem Details accepted | 406 `NOT_ACCEPTABLE`. The server explains why no success format matches. |

**Completion check.** All 28 sends must have the expected results, including the four intentional errors. Expect 123 passing assertions across the sequence, no script errors, `nextStep` equal to `done` and an empty `confirmStep`.

## What the scripts remember

The collection-level scripts use the two-digit request prefixes. Keep those prefixes intact. The supplied environment contains 24 variables. Normally you edit only `confirmStep` and, if necessary, the port in `baseUrl`.

| Variables | Source and use |
|---|---|
| `nextStep`, `confirmStep` | Local sequence and one-use confirmation. The API itself has no authorization layer. |
| `catalogPath`, `shipmentsPath`, `registerPath` | Root links and the HAL-FORMS registration target. |
| `local`, `regional`, `national` prefixes | Each has a `QuoteId`, `QuotePath` and `CreatePath`. The ID is checked against the fixed form input. Location supplies the read path and the form supplies the creation target. |
| `delivery` and `cancel` prefixes | Each has an `Id`, `Path`, `StatusPath` and `TrackingPath`. Each transition uses the current form target. Terminal responses clear the status path. |
| `nextPagePath` | The next link from step 24, including its query parameters. |

Only the API root is an entry point. The collection combines the loopback origin with returned paths. The GitHub URLs in the response keys identify link relations and are never fetched. The client checks the form method, JSON input, choices and target before the next command. Step 21 uses the discovered collection to test server enforcement after the action has disappeared.

## Pause, recover and shut down

- **Normal stop.** Press Ctrl+C once in the Java window and wait for shutdown and the shell prompt. Keep the temporary directory and selected environment together for a pause.
- **Known checkpoint.** If the last step passed and no write is in doubt, restart with the same JAR, port and database stem using the second PowerShell block. If you closed the shell, restore `$run` to the saved directory, set `$jar = Join-Path $run 'source\target\shipping-manager-0.1.0-SNAPSHOT.jar'` and `$db = Join-Path $run 'postman'`. Confirm that `"$db.mv.db"` still exists before restarting. Resume at `nextStep`.
- **Uncertain write.** A timeout or failed assertion can occur after a commit. Do not set another confirmation or manually advance the cursor. Inspect the last response, its Location and the saved links. Use a separate GET with HAL-FORMS for a known shipment, tracking resource or quote. Reconcile the state before continuing. A lost quote response cannot be recovered by listing quotes. There is no such operation.
- **Fresh run.** If state is uncertain, the directory was cleaned up, a required quote expired or captures were lost, stop Java. Repeat the first block for a new directory, start the new instance and import a fresh copy of the environment. Keep the original evidence separate. An environment reset alone does not reset the database.

## Limits and references

The walkthrough assumes one operator, no concurrent writes and the sample postal codes still resolving to the expected municipalities. A provider outage, timeout or changed record can interrupt quoting. Save the response and investigate before retrying. The automated suite uses simulated provider responses and covers cases such as clock boundaries, contention and rollback. This manual walkthrough does not reproduce those tests or certify production readiness.

See the official [Postman import instructions](https://learning.postman.com/docs/getting-started/importing-and-exporting/importing-data/), [environment values](https://learning.postman.com/docs/use/send-requests/variables/environment-variables/), [pre-request controls](https://learning.postman.com/docs/tests-and-scripts/write-scripts/postman-sandbox-reference/pm-execution/), [response tests](https://learning.postman.com/docs/tests-and-scripts/write-scripts/test-scripts/) and [Collection v2.1 schema](https://schema.postman.com/collection/json/v2.1.0/draft-07/collection.json).
