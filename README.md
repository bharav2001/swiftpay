# SwiftPay: Real-Time P2P Payment Ledger

SwiftPay is a modular, high-performance, and resilient peer-to-peer (P2P) money transfer platform built using Java 21, Spring Boot 3.3.x, PostgreSQL, Redis, Apache Kafka, Docker Compose, and Kubernetes.

---

## 1. Project Structure

SwiftPay is organized as a multi-module Maven project:

- **`swiftpay-common`**: Shared event records (`PaymentInitiatedEvent`, `PaymentCompletedEvent`, `PaymentFailedEvent`) transferred over Kafka.
- **`transaction-gateway` (Service A)**: Exposes REST API endpoints (`POST /v1/payments`), handles idempotency via Redis, validates sender balance cached in Redis, stores PENDING payments in PostgreSQL, and produces `PaymentInitiated` events to Kafka.
- **`ledger-service` (Service B)**: Consumes payment events, executes atomic balance transfers (debit/credit) inside a database transaction with pessimistic locking, updates the Redis balance cache, and exposes audit log history and balance endpoints.
- **`analytics-worker` (Service C - Bonus)**: Consumes successful payment events and performs real-time transactional aggregations of payment volumes per currency.

---

## 2. Ports and Configuration

To prevent host port conflicts with existing local databases and brokers, host port mappings have been configured as:

- **PostgreSQL**: `5433` (maps to container port `5432`)
- **Redis**: `6380` (maps to container port `6379`)
- **Kafka Bootstrap**: `9093` (maps to container port `9092` / container communication uses `29092`)
- **Transaction Gateway (Service A)**: `8081`
- **Ledger Service (Service B)**: `8082`
- **Analytics Worker (Service C)**: `8083`

---

## 3. Getting Started

### 1. Start Infrastructure & Microservices
Run the entire ecosystem inside Docker using:
```bash
docker-compose up --build -d
```

### 2. Verify Container Health
Check if all services are started and healthy:
```bash
docker ps
```

### 3. API Endpoints

#### Initiate P2P Payment
- **URL**: `POST http://localhost:8081/v1/payments`
- **Body**:
  ```json
  {
    "transaction_id": "tx-uuid-101",
    "sender_id": "user_1",
    "receiver_id": "user_2",
    "amount": 150.00,
    "currency": "USD"
  }
  ```
- **Response**: `202 Accepted`

#### Get User Balance
- **URL**: `GET http://localhost:8082/v1/ledger/balance/{userId}`
- **Response**: Current balance decimal (e.g. `850.0000`). Default initial balance for new users is `1000.0000`.

#### Get Audit Ledger History
- **URL**: `GET http://localhost:8082/v1/ledger/history/{userId}`
- **Response**: List of debit/credit entries for the user.

#### Get Real-Time Analytics
- **URL**: `GET http://localhost:8083/v1/analytics/volume`
- **Response**: Aggregated payment volume and count per currency.

---

## 4. Documentation & Architectural Details
A detailed walkthrough of the internal components, design decisions (like pessimistic locking deadlock avoidance and Kafka retry resilience), and Mermaid sequence diagrams are available in the [Walkthrough Report](file:///C:/Users/bharg/.gemini/antigravity-ide/brain/268e8769-22c7-4ece-9e73-1ac6e91efe49/walkthrough.md).
