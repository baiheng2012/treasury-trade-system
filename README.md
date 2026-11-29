# Treasury Trade System

![CI](https://github.com/baiheng2012/treasury-trade-system/actions/workflows/ci.yml/badge.svg)

A small treasury trade lifecycle system (T-Bills and Repos) built with test-driven development, plus an independent BDD API test framework. It models the core of a trading back office: deal capture, a controlled status lifecycle, a tamper-evident audit trail, and cash-flow valuation.

The project was built as a hands-on study of the practices used around large, highly customized trading platforms: layered Java services on an Oracle backend, TDD, API-level test automation, concurrency safety, and CI. It is a learning project, not production software (see [Known limitations](#known-limitations)).

| | |
|---|---|
| Language / framework | Java 17, Spring Boot 3.5 (Web, Data JPA, Validation, Actuator) |
| Database | Oracle Database Free (Docker), schema managed by Flyway |
| Unit / integration tests | JUnit 5, Mockito, AssertJ, Spring MockMvc |
| API test automation | Cucumber (BDD), REST Assured, JSON Schema validation |
| Quality gates | JaCoCo coverage check, GitHub Actions CI |

## Contents

- [Repository layout](#repository-layout)
- [Quick start](#quick-start)
- [Domain model](#domain-model)
- [REST API](#rest-api)
- [Architecture and design decisions](#architecture-and-design-decisions)
- [Testing strategy](#testing-strategy)
- [Concurrency verification](#concurrency-verification)
- [Performance](#performance)
- [Continuous integration](#continuous-integration)
- [AI-assisted development log](#ai-assisted-development-log)
- [Known limitations](#known-limitations)
- [Possible next steps](#possible-next-steps)

## Repository layout

```
treasury-trade-system/
├── app/                       Spring Boot application
│   └── src/
│       ├── main/java/ca/demo/treasury/
│       │   ├── domain/        Entities, enums, state machine, valuation result
│       │   ├── repository/    Spring Data JPA repositories
│       │   ├── service/       Business logic, valuation formulas, audit writing
│       │   ├── web/           REST controller, DTOs, global exception handler
│       │   └── config/        Clock bean
│       ├── main/resources/
│       │   ├── application.yml
│       │   └── db/migration/  Flyway scripts (V1__create_trade_tables.sql)
│       └── test/              Unit, web-layer and database integration tests
├── api-tests/                 Standalone BDD API test framework
│   └── src/test/
│       ├── java/.../apitests/ client/ config/ context/ steps/
│       └── resources/         features/ (Gherkin) and schemas/ (JSON Schema)
├── docker-compose.yml         Local Oracle database
└── .github/workflows/ci.yml   CI pipeline
```

## Quick start

Prerequisites: JDK 17, Maven 3.9+, Docker (with Compose).

```bash
# 1. Start Oracle and wait until the log shows "DATABASE IS READY TO USE!"
docker compose up -d
docker compose logs -f

# 2. Run the application tests (unit, web layer and database integration) with coverage
cd app
mvn verify

# 3. Start the application (Flyway creates the tables on first start)
mvn spring-boot:run
curl http://localhost:8080/actuator/health        # {"status":"UP"}
```

In a second terminal, run the API test suite against the running application:

```bash
cd api-tests
mvn test -Dcucumber.filter.tags="@trade"                      # trade system scenarios
mvn test -Dcucumber.filter.tags="@trade and not @performance" # without the load test
mvn test -Dcucumber.filter.tags="@valet"                      # Bank of Canada contract tests
```

The Cucumber HTML report is written to `api-tests/target/cucumber-reports/report.html`, the coverage report to `app/target/site/jacoco/index.html`.

Configuration: the trade system URL can be changed with `-Dtrade.baseUri=http://host:port`. Database settings live in `app/src/main/resources/application.yml`; the credentials in this repository are for local development and CI only.

### Try it with curl

```bash
BASE=http://localhost:8080/api/trades
TODAY=$(date +%F); MATURITY=$(date -d "+90 days" +%F); REF="TB-DEMO-$(date +%s)"

# Create a trade (201 + Location header)
curl -i -X POST $BASE -H 'Content-Type: application/json' -H 'X-User: alice' -d "{
  \"tradeRef\":\"$REF\",\"tradeType\":\"T_BILL\",\"counterparty\":\"RBC Capital Markets\",
  \"currency\":\"CAD\",\"notional\":1000000.00,\"ratePct\":2.75,
  \"tradeDate\":\"$TODAY\",\"settlementDate\":\"$TODAY\",\"maturityDate\":\"$MATURITY\"}"

# Move it through the lifecycle
for s in VALIDATED CONFIRMED SETTLED; do
  curl -s -X POST $BASE/$REF/transitions -H 'Content-Type: application/json' -H 'X-User: bob' \
    -d "{\"targetStatus\":\"$s\",\"comment\":\"demo\"}" > /dev/null
done

curl -s $BASE/$REF/history      # four audit records
curl -s $BASE/$REF/valuation    # cash flows
```

## Domain model

### Lifecycle (state machine)

```mermaid
stateDiagram-v2
    [*] --> NEW
    NEW --> VALIDATED
    VALIDATED --> CONFIRMED
    CONFIRMED --> SETTLED
    NEW --> CANCELLED
    VALIDATED --> CANCELLED
    CONFIRMED --> CANCELLED
    SETTLED --> [*]
    CANCELLED --> [*]
```

`SETTLED` and `CANCELLED` are terminal. The transition rules live in the `TradeStatus` enum, the single source of truth. A trade also cannot be settled before its settlement date (a business rule enforced in the service, using an injected `Clock`).

### Data model

| Table | Purpose |
|---|---|
| `trade` | One row per trade. Business reference is unique. Trade terms are immutable after insert; only `status`, `version` and `updated_at` change. |
| `trade_audit` | Append-only history of status changes: old status, new status, user, timestamp, comment. |

Database constraints back up the application rules: unique reference, allowed status and type values, positive notional, and date ordering (`settlement >= trade date`, `maturity > settlement`).

### Valuation

A simplified ACT/365 simple-interest convention, with rates stored as percentages:

| Instrument | Settlement cash | Maturity cash | Interest |
|---|---|---|---|
| T-Bill (discount security) | `face / (1 + rate × days / 365)` | `face` | `face − settlement cash` |
| Repo | `notional` | `notional + interest` | `notional × rate × days / 365` |

All amounts use `BigDecimal` rounded half-up to two decimals; rounding happens once at the end. Example: a 1,000,000 T-Bill at 2.75% for 90 days settles for 993,264.85. The expected values in the tests were calculated by hand independently of the implementation. Real markets use instrument-specific conventions (holidays, day-count variants, price/yield formulas); this is a teaching simplification.

## REST API

The acting user is passed in the `X-User` header (a placeholder for real authentication, see limitations).

| Method and path | Description | Success |
|---|---|---|
| `POST /api/trades` | Create a trade | 201 + `Location` header |
| `GET /api/trades/{ref}` | Get one trade | 200 |
| `GET /api/trades?status=NEW` | List trades, optionally by status | 200 |
| `POST /api/trades/{ref}/transitions` | Move to another status (`targetStatus`, optional `comment`) | 200 |
| `GET /api/trades/{ref}/history` | Audit trail, oldest first | 200 |
| `GET /api/trades/{ref}/valuation` | Cash flows | 200 |
| `GET /actuator/health` | Health check | 200 |

Errors use one JSON shape: `{ "status", "error", "message", "details": [] }`.

| Status | Meaning | Examples |
|---|---|---|
| 400 | The request itself is malformed | Field validation (with one detail per field), invalid JSON, unknown enum value, missing `X-User` |
| 404 | Resource not found | Unknown trade reference |
| 409 | Conflicts with current state | Duplicate reference, illegal transition, concurrent modification |
| 422 | Well-formed but violates a business rule | Settling before the settlement date, maturity not after settlement |
| 500 | Unexpected | Generic message only; the stack trace goes to the log, never to the client |

## Architecture and design decisions

1. **Business rules live in the domain.** `Trade` has no setters; status changes only through `transitionTo`, which asks the state machine. The constructor validates its arguments, so an invalid trade cannot exist in memory. Trade terms are mapped `updatable = false`.
2. **State change and audit record are atomic.** `TradeService.transition` writes both in one `@Transactional` method. An integration test proves it: an audit insert that violates a column length makes the database reject it, and the trade's status update (already flushed) is rolled back.
3. **Layered validation, each layer with its own job.** DTO annotations check format and size (400), the domain checks business rules (422), database constraints are the last line of defence. A concurrent duplicate create that slips past the existence check is stopped by the unique constraint and returned as 409.
4. **Optimistic locking (`@Version`)** protects concurrent updates without holding database locks; a conflict becomes a 409 telling the client to reload and retry. See [Concurrency verification](#concurrency-verification).
5. **DTOs instead of exposing entities.** The API contract can evolve independently of the table structure, clients cannot set `status` or `version`, and the internal database id is never exposed.
6. **Time is injected.** The service takes a `Clock`, so the settlement-date rule is tested deterministically.
7. **Schema changes only through Flyway.** Hibernate runs with `ddl-auto: validate`, so a mismatch between entities and tables fails at startup.
8. **Money is `BigDecimal` everywhere**, including the exact-number assertions in the API tests.
9. **Errors do not leak internals.** Parser messages and stack traces are not returned to clients; Spring MVC's own errors (404 for unknown paths, 405, 415) keep their correct status instead of becoming 500.

## Testing strategy

### Application tests: 66 tests

| Level | Tests | What they cover |
|---|---|---|
| Domain unit | 24 | State machine (parameterized over every transition), trade invariants |
| Valuation unit | 5 | Formulas against hand-calculated values, rounding, day count |
| Service unit (Mockito) | 11 | Orchestration with mocked repositories, audit content, fixed clock |
| Web layer (`@WebMvcTest`) | 20 | HTTP mapping, JSON, validation, every error status |
| Repository (real Oracle) | 4 | Persistence, unique constraint, query methods, audit ordering |
| Service integration (real Oracle) | 2 | Full lifecycle persisted; transaction rollback proof |

Development followed red-green-refactor: each unit started as a failing test.

### API test framework: 30 Cucumber scenarios

`api-tests` is a separate Maven module with a layered design:

```
.feature files (business language)
      ↓
Step definitions (assertions and orchestration only)
      ↓
Clients: TradeApiClient, ValetClient (URLs, headers, bodies)
      ↓
TestConfig (environment settings)
```

| Feature | Scenarios | Focus |
|---|---|---|
| Trade lifecycle and valuation | 6 | Full lifecycle with audit trail, location header, valuation by data table, list filter |
| Trade error handling | 12 | Illegal transitions, early settlement, duplicates, 404, missing header, field validation; failed requests are re-read to prove stored data did not change |
| Concurrency and load | 3 | Parallel transitions, parallel creates, load run |
| Bank of Canada Valet API | 9 | Contract tests (JSON Schema), data-driven series check, date ranges, negative case |

The Valet scenarios exercise the public Bank of Canada Valet API (exchange-rate series) as an external contract test. Two real behaviours were found by running against the live service and are asserted explicitly: `recent=N` returns the newest observation first, while a start/end date range returns the oldest first; numeric values are returned as JSON strings.

### Coverage

JaCoCo, measured on the application module by `mvn verify`:

| Metric | Result |
|---|---|
| Lines | 98% (205 of 209) |
| Instructions | 98% (1,095 of 1,114) |
| Branches | 91% (31 of 34) |
| Methods | 98% (89 of 91) |
| Classes | 100% (22 of 22) |

The build fails if line coverage drops below a configurable minimum (`jacoco.min.line.coverage` in `app/pom.xml`). Coverage shows what the tests execute, not how good the assertions are, which is why the next section exists.

## Concurrency verification

The concurrency scenarios fire 8 simultaneous requests (threads released together by a start latch) at the same trade and assert the business guarantee: exactly one request succeeds, all others get 409, the stored version is 1 and the audit trail contains a single `VALIDATED` entry.

To check that the test can actually detect the problem, the `@Version` annotation was removed temporarily (the field kept with a default of 0) and the suite was run repeatedly against the application:

| Run | Status codes with 8 simultaneous requests | Result |
|---|---|---|
| Optimistic locking removed | `200 × 8` | Fails: all 8 "succeeded" |
| Optimistic locking removed | `200 × 3, 409 × 5` | Fails |
| Optimistic locking removed | `200 × 6, 409 × 2` | Fails |
| Optimistic locking removed | `200 × 3, 409 × 5` | Fails |
| Restored | `200 × 1, 409 × 7` ("modified by another user") | Passes |

Without versioning the outcome is a race: several users are told they succeeded, and the only rejections come from requests that happened to read the already-committed state. With versioning, exactly one wins every time. The same test with duplicate creations passes in both configurations, because that guarantee comes from the database unique constraint, not from `@Version`. Different mechanisms protect different things.

## Performance

A lightweight load harness (thread pool, 20 discarded warm-up cycles, nearest-rank percentiles) runs 200 create-and-read cycles (400 requests) with 10 parallel users against a local application and a Dockerised Oracle:

| Run | Throughput | p50 | p95 | max | Failures |
|---|---|---|---|---|---|
| 1 | 208 req/s | 40 ms | 72 ms | 111 ms | 0 |
| 2 | 240 req/s | 31 ms | 59 ms | 89 ms | 0 |

Measured on a developer laptop under WSL2; treat the numbers as a regression baseline for that environment, not as a capacity claim. The scenario asserts only p95 below 1,000 ms. It is excluded from CI because shared runners are too noisy for latency thresholds.

## Continuous integration

`.github/workflows/ci.yml` runs on every push and pull request:

1. Start Oracle as a service container (same image as local development)
2. `mvn verify` for the application: 66 tests, JaCoCo report, coverage gate
3. Start the packaged jar and wait for `/actuator/health`
4. Run the trade API scenarios (without the performance scenario)
5. Upload surefire, JaCoCo and Cucumber reports and the application log as artifacts

A separate job runs the Valet contract tests with `continue-on-error`, so an outage of the external service cannot fail the pipeline.

## AI-assisted development log

This project was built with an AI assistant (Claude) generating most of the code step by step, with me running everything, reading the failures and deciding what to keep. The working rule: nothing the assistant produces counts until a test or a real request has verified it, and expected values for tests come from independent calculation, not from the system's own output.

What I verified and what turned up:

| Area | What the AI produced | How it was checked | Outcome |
|---|---|---|---|
| Request validation | A currency regex written as `[A-Z]{3}*`, which would accept almost anything | Reviewing the code; requests with `cad` and `CADD` in the API scenarios | Corrected to `[A-Z]{3}` |
| Valet API assumptions | Assertions assuming ascending date order and a response shape from memory | Ran `curl` against the real API first, then the test suite | `recent=N` is newest-first; date ranges are oldest-first. Steps were made direction-aware |
| Concurrency experiment | Instructions to "comment out" the version field, which would not compile; removing only the annotation would also violate the `NOT NULL` column | Compiler error, then reasoning about the Hibernate insert | Corrected: remove the annotation and initialise the field to `0` |
| Valuation tests | Expected numbers for T-Bill and Repo cash flows | Recomputed by hand (e.g. 1,000,000 / 1.006780822 = 993,264.85) | Matched the implementation |
| Test bookkeeping | Several quoted test counts that were wrong | Actual `mvn test` output | Counts in this README come from real runs |
| Feature and step drift | Renamed steps while old sentences stayed in feature files | Cucumber `UndefinedStepException` and a failed ordering assertion | Feature files updated to match the step definitions |

Things the assistant was useful for: scaffolding, explaining Spring/JPA/Cucumber concepts, proposing edge cases, and suggesting the mutation-style experiment above. Things that stayed my responsibility: reading real API responses before asserting, choosing what a test should prove (outcomes rather than mechanisms), and running every command.

## Known limitations

- **No authentication.** The `X-User` header is a placeholder. A real system would use Spring Security with SSO/OAuth2 and role checks.
- **No maker-checker control.** Nothing prevents the creator of a trade from also confirming it.
- **Timestamps use server-local time** (`LocalDateTime`) rather than UTC.
- **Simplified valuation.** ACT/365 simple interest only; no holiday calendars, price/yield conversions or other day-count conventions.
- **No pagination** on the list endpoint, and no delete or amend operations (trades are immutable apart from status).
- **Test data accumulates** in the database because the API has no delete; test trades are prefixed `BDD-` and `PERF-` so they can be cleaned up with SQL.
- **Load testing is a simple in-process harness**, not a dedicated tool, and runs locally rather than in CI.
- **Database credentials in the repository** are for local development and CI only. Production would use a secrets manager.

## Possible next steps

- Spring Security with role-based maker-checker separation
- UTC timestamps and an explicit business-day calendar
- Containerise the application and deploy to a cloud container service
- Market data integration (for example, loading Valet rates through an integration layer)
- Gatling for load profiles, and a data-warehouse/reporting layer on top of the trade tables

