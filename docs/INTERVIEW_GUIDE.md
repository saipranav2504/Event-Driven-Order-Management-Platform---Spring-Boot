# Event-Driven Order Management Platform - Interview Guide

## 30-Second Pitch

This project is a Java 17, Spring Boot 3 microservices system for asynchronous order processing. A client creates an order through the Order Service, and the rest of the workflow runs through Kafka events: inventory is reserved, payment is simulated, the order state is updated, and a notification record is stored. MongoDB is used by each service for its own data, Docker Compose runs the full stack locally, Kubernetes manifests show deployability, and k6 scripts demonstrate load testing.

## What Problem It Solves

In an ecommerce-style system, order creation should not depend on every downstream step finishing inside one synchronous HTTP request. Inventory, payment, and notification work can fail or take time. This project models that using asynchronous events and a saga-style workflow so each service owns one responsibility and communicates through Kafka topics.

## Architecture

```mermaid
flowchart LR
    Client[Client / Postman] -->|POST /api/orders| Order[Order Service]
    Order -->|save PENDING order| OrderDb[(MongoDB: orders)]
    Order -->|order.created| Kafka[(Kafka)]

    Kafka --> Inventory[Inventory Service]
    Inventory -->|read/update stock| InventoryDb[(MongoDB: inventory)]
    Inventory -->|inventory.reserved or inventory.failed| Kafka

    Kafka --> Payment[Payment Service]
    Payment -->|save payment result| PaymentDb[(MongoDB: payments)]
    Payment -->|payment.succeeded or payment.failed| Kafka

    Kafka --> Order
    Order -->|CONFIRMED / CANCELLED| OrderDb

    Kafka --> Notification[Notification Service]
    Notification -->|save notification| NotificationDb[(MongoDB: notifications)]
```

## Modules

| Module | Port | Main Responsibility |
| --- | ---: | --- |
| `common-events` | n/a | Shared Kafka event records and topic constants |
| `order-service` | 8081 | Accept orders, persist order state, publish `order.created`, consume final workflow events |
| `inventory-service` | 8082 | Seed stock, reserve stock, release stock on payment failure |
| `payment-service` | 8083 | Simulate payment approval or failure based on amount threshold |
| `notification-service` | 8084 | Persist user-facing outcome notifications |

## Core Flow To Explain

1. A client calls `POST /api/orders` on the Order Service.
2. `OrderWorkflowService` calculates the total amount, saves an `OrderDocument` with status `PENDING`, creates an `OrderCreatedEvent`, and publishes it to Kafka topic `order.created`.
3. Inventory Service consumes `order.created`.
4. Inventory checks every SKU. If any item is unavailable, it publishes `inventory.failed`.
5. If stock is available, Inventory decrements stock, saves a `ReservationDocument`, and publishes `inventory.reserved`.
6. Payment Service consumes `inventory.reserved`.
7. Payment checks the configured threshold `payment.max-auto-approve-paise`.
8. If the amount is within threshold, Payment saves a successful payment and publishes `payment.succeeded`.
9. If the amount is above threshold, Payment saves a failed payment and publishes `payment.failed`.
10. Order Service listens for inventory and payment result events and updates the order to `INVENTORY_RESERVED`, `CONFIRMED`, or `CANCELLED`.
11. Notification Service listens for success and failure events and stores a notification message.
12. If payment fails after inventory was reserved, Inventory Service consumes `payment.failed` and releases the stock as compensation.

## Important Classes

| Class | What To Say |
| --- | --- |
| `OrderWorkflowService` | Entry point for the order saga. It persists the initial order and publishes the first event. |
| `OrderEventListener` | Reacts to downstream events and updates order state. |
| `InventoryEventListener` | Handles reservation logic, idempotency check, inventory failure, and stock release compensation. |
| `PaymentEventListener` | Simulates payment processing and publishes success or failure events. |
| `NotificationEventListener` | Converts final workflow events into stored user notifications. |
| `Topics` | Centralizes Kafka topic names so services share the same event contract. |

## Saga And Failure Handling

This is a choreography-based saga. There is no central orchestrator. Each service reacts to events and publishes the next event. The main success path is:

`order.created -> inventory.reserved -> payment.succeeded -> order CONFIRMED`

The inventory failure path is:

`order.created -> inventory.failed -> order CANCELLED + notification`

The payment failure path is:

`order.created -> inventory.reserved -> payment.failed -> order CANCELLED + notification + inventory release`

The compensation is implemented in Inventory Service: when `payment.failed` arrives, it looks up the reservation, releases the reserved quantities, marks the reservation as released, and saves it.

## Idempotency Points

Kafka consumers can receive duplicate messages in real systems, so the project includes simple idempotency guards:

| Service | Guard |
| --- | --- |
| Inventory | `reservationRepository.existsById(event.orderId())` prevents double reservation for the same order. |
| Payment | `paymentRepository.findByOrderId(event.orderId())` prevents duplicate payments for the same order. |
| Inventory release | `!reservation.isReleased()` prevents releasing the same reservation twice. |

## Data Model

Order Service stores:

- `OrderDocument`: customer, items, total, status, failure reason, timestamps.
- Status values: `PENDING`, `INVENTORY_RESERVED`, `CONFIRMED`, `CANCELLED`.

Inventory Service stores:

- `StockItem`: SKU, name, available quantity.
- `ReservationDocument`: order ID, reserved items, released flag.

Payment Service stores:

- `PaymentDocument`: payment ID, order ID, amount, status, failure reason.

Notification Service stores:

- `NotificationDocument`: order ID, type, message, timestamp.

## Why Kafka Here

Kafka decouples the services. Order Service does not call Inventory, Payment, or Notification directly. That means each service can scale, fail, and recover independently. Kafka also gives durable event history and consumer groups, which is useful for async workflows and load spikes.

## Why MongoDB Here

The data is document-shaped and service-owned. Orders contain embedded line items, reservations contain item snapshots, and notifications are simple append-only records. MongoDB keeps the persistence model simple for a portfolio-scale microservice project.

## Deployment Story

Local development uses Docker Compose with Kafka, MongoDB, and all four services. The shared Dockerfile builds one selected service using the `SERVICE` build argument. Kubernetes manifests define deployments, services, environment variables, and readiness probes through `/actuator/health`.

## Testing And Performance Story

The `stress-test` folder contains a k6 script with smoke, load, stress, spike, and endurance scenarios. It creates orders, reads orders, reads inventory, payments, and notifications, then checks how many generated orders reached terminal states.

Useful metrics to mention:

- Order creation error rate.
- p95 order creation latency.
- Inventory read latency.
- Saga completion rate after the test.

## Tradeoffs And Honest Limitations

This project is intentionally portfolio-sized. In a production system, I would add:

- Transactional outbox pattern so database writes and event publishing are atomic.
- Dead-letter topics and retry policies for poison messages.
- Stronger concurrency control for stock updates, such as optimistic locking or atomic Mongo updates.
- Event versioning for backward-compatible schema evolution.
- Distributed tracing with correlation IDs.
- Integration tests with Testcontainers for Kafka and MongoDB.
- Authentication, authorization, and API rate limiting.
- Observability dashboards and alerting.

## Interview Answer: "Explain Your Project"

I built an event-driven order management platform using Java 17, Spring Boot 3, Kafka, MongoDB, Docker, and Kubernetes. The goal was to model a real backend workflow where placing an order triggers multiple independent steps: inventory reservation, payment processing, order status updates, and notifications.

The system has four main services plus a shared event module. The Order Service accepts the HTTP request and stores the order as `PENDING`. Instead of synchronously calling other services, it publishes an `order.created` event to Kafka. Inventory Service consumes that event, checks stock, and either publishes `inventory.reserved` or `inventory.failed`. Payment Service consumes the reservation event and publishes `payment.succeeded` or `payment.failed` based on a configurable approval threshold. Order Service listens to those result events and moves the order to `CONFIRMED` or `CANCELLED`. Notification Service listens to the final events and stores notification records.

The architecture demonstrates a choreography-based saga. A successful order flows through order creation, inventory reservation, payment success, and order confirmation. A failure can happen at inventory or payment. If payment fails after stock was reserved, Inventory Service compensates by releasing the reserved stock.

I also added Docker Compose for local execution, Kubernetes manifests for deployment, actuator health checks, OpenAPI support on the main APIs, and k6 stress-test scripts to validate behavior under load. The main engineering ideas I wanted to demonstrate are service ownership, asynchronous integration, event contracts, idempotent consumers, saga compensation, and deployability.

## Likely Interview Questions

**Why did you choose event-driven architecture?**

Because order processing has multiple independent steps and not all of them need to complete inside the initial HTTP request. Events reduce coupling and let services process work asynchronously.

**What happens if inventory fails?**

Inventory Service publishes `inventory.failed`. Order Service consumes it and cancels the order with a failure reason. Notification Service stores an inventory failure notification.

**What happens if payment fails after inventory is reserved?**

Payment Service publishes `payment.failed`. Order Service cancels the order, Notification Service records the failure, and Inventory Service releases the reserved stock as a compensating action.

**How do you avoid duplicate processing?**

Inventory uses the order ID as the reservation ID and skips processing if a reservation already exists. Payment checks whether a payment already exists for the order. Inventory release also checks whether the reservation was already released.

**Where is the saga logic?**

It is distributed across Kafka listeners. This is choreography, not orchestration. Each service owns its local decision and publishes the next event.

**What is the biggest production gap?**

The biggest gap is atomicity between database save and Kafka publish. I would solve that with the transactional outbox pattern and a reliable publisher.

**How would you scale it?**

Increase service replicas and Kafka partitions. The topics are configured with three partitions, and each service has its own consumer group. Kubernetes manifests already show two replicas per service.

**How would you improve stock correctness under high concurrency?**

Use atomic conditional updates in MongoDB or optimistic locking so two consumers cannot reserve the same stock simultaneously.

**Why use a shared `common-events` module?**

It keeps event schemas consistent across services. In a larger system, I would move toward schema registry and versioned events.

**How do you run the project?**

Use `docker compose up --build`, then call `POST http://localhost:8081/api/orders`. The services run on ports 8081 to 8084.

