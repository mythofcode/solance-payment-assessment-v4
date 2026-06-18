# Payment Service — Technical Assessment

## AI Usage Policy

We assume you will use AI tools (Claude, Cursor, Copilot, etc.), we use them too, and we want to hire engineers who use them well. **There is no penalty for using AI heavily. There is a penalty for shipping AI output you didn't review.**

**As part of your submission, please include your AI session log(s).** Export the chat/transcript from whatever tool you used and attach it to your PR (commit it to your fork under `ai-session/`, or paste it into the PR description if short).

What we look for in the transcript:

- How you framed the problem and provided context to the model
- How you spotted and handled ambiguities or conflicting information in the spec
- How you verified the model's output instead of just accepting it
- How you iterated when something was wrong

If you prefer not to share your transcript for privacy reasons, let us know and we'll arrange a 30-minute live pairing session instead.

## Submission

Submit your work as a pull request to this repository.

---

## Context

You are joining a fintech company that processes payments for business clients. This is a simplified version of our payment processing service built with **Spring Boot 3** and **Java 21**.

The service handles:
- Payment submissions (domestic and cross-currency)
- Fee calculations
- Transaction lifecycle management

## Prerequisites

- **Java 21** (required)
- **Maven 3.8+**
- Your preferred IDE (IntelliJ IDEA, VS Code, etc.)

## Getting Started

```bash
# Verify Java version
java -version   # Must show 21.x.x

# Build the project
mvn clean compile

# Run the tests
mvn test
```

> You should see some tests **failing**. That's expected — fixing them is part of the assessment.

---

## Tasks

### Task 1: Bug Fix (~20 minutes)

The `PaymentService` contains **two bugs**. Several unit tests in `PaymentServiceTest` are currently failing because of them.

1. Run the tests: `mvn test`
2. Read the failing test names — they describe the expected behavior
3. Trace the failures to the bugs in `PaymentService.java`
4. Fix both bugs
5. Verify all `PaymentServiceTest` tests pass

> **Tip:** The tests are correct — the bugs are in the service, not the tests.

---

### Task 2: Implement Fee Calculation (~40 minutes)

Implement the `FeeCalculationService` that calculates payment fees.

**Requirements:**

| Payment Type | Fee Rule | Fields to Return |
|---|---|---|
| **Domestic** (same currency, or `toCurrency` is null/blank) | Flat fee: **500 minor units** (e.g., 5.00 EUR) | `feeAmount`, `totalAmount` |
| **FX** (different currencies) | **0.22%** of the amount | All fields: `feeAmount`, `totalAmount`, `convertedAmount`, `exchangeRate`, `toCurrency`, `feePercentage`, `rateValidForSeconds`, `rateRefreshedAt` |

**Steps:**

1. Add `FxRateProvider` as a constructor dependency (it's already available as a Spring bean)
2. Implement the `calculateFee` method following the Javadoc and inline TODOs
3. Handle edge cases: `amount <= 0`, unsupported currency pairs, arithmetic overflow
4. Write unit tests in `FeeCalculationServiceTest` — mock the `FxRateProvider` using Mockito
5. The controller endpoint (`POST /api/payments/fee-quote`) is already wired — your implementation will make it work

---

### Task 3: Transaction Lifecycle (~30 minutes)

Implement the `progressTransaction` method in `TransactionService`.

**Valid state transitions:**

```
PENDING_APPROVAL  -->  SUBMITTED
PENDING_APPROVAL  -->  CANCELLED
SUBMITTED         -->  PROCESSING
PROCESSING        -->  COMPLETED
PROCESSING        -->  FAILED
```

Any other transition should throw a `PaymentException` with `ErrorCode.INVALID_STATUS_TRANSITION`.

**Steps:**

1. Implement `progressTransaction` following the Javadoc
2. Create a new test class `TransactionServiceTest` with tests for:
   - Each valid transition
   - At least one invalid transition (e.g., `COMPLETED -> SUBMITTED`)
   - Non-existent transaction ID

---

### Discussion (Whiteboard)

Be prepared to discuss:

1. **Data modeling:** How would you design a DynamoDB table schema for transactions that supports efficient time-range queries per client?
2. **Idempotency:** How would you prevent duplicate payment submissions?
3. **FX flow:** How would you extend this to support a 2-step FX quote flow where the rate expires after 30 seconds?

---

## Project Structure

```
src/main/java/com/solance/assessment/
├── api/                    # REST controllers and request/response models
│   ├── PaymentController       ← endpoints for payment submission and fee quotes
│   ├── GlobalExceptionHandler  ← translates exceptions to API error responses
│   └── model/                  ← request and response DTOs
├── service/                # Business logic
│   ├── PaymentService          ← payment submission (has bugs — Task 1)
│   ├── FeeCalculationService   ← fee calculation (to implement — Task 2)
│   ├── TransactionService      ← transaction lifecycle (to implement — Task 3)
│   ├── FxRateProvider          ← interface for exchange rates
│   └── StaticFxRateProvider    ← static rate table implementation
├── domain/                 # Domain entities and enums
│   ├── Transaction, PaymentInstrument
│   └── TransactionStatus, PaymentScheme, SupportedCurrency, etc.
├── repository/             # In-memory repositories (simulate a database)
│   ├── TransactionRepository
│   └── PaymentInstrumentRepository  ← pre-seeded with test data
└── exception/              # Error handling
    ├── PaymentException
    └── ErrorCode
```

## Tech Stack

- Java 21
- Spring Boot 3.3
- Maven
- JUnit 5, Mockito, AssertJ
- Lombok
