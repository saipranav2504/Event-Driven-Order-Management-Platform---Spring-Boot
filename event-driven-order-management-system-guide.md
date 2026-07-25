# Event-Driven Order Management System

## Complete End-to-End Guide for Juniors and Interview Preparation

This document explains an event-driven order management system from the ground up. It is written for junior engineers who need to understand the system end to end: business flow, architecture, services, database design, event design, failure handling, scaling, deployment, testing, observability, and interview questions.

The goal is not only to know what the system does, but also why it is designed this way and how to defend those design choices in interviews.

---

## Table of Contents

1. [What Is an Order Management System?](#what-is-an-order-management-system)
2. [Why Event-Driven Architecture?](#why-event-driven-architecture)
3. [Core Business Requirements](#core-business-requirements)
4. [High-Level System Overview](#high-level-system-overview)
5. [Main Services](#main-services)
6. [Order Lifecycle](#order-lifecycle)
7. [Event-Driven Flow](#event-driven-flow)
8. [Synchronous vs Asynchronous Communication](#synchronous-vs-asynchronous-communication)
9. [Core Domain Entities](#core-domain-entities)
10. [Important Events](#important-events)
11. [Event Schema Design](#event-schema-design)
12. [API Design](#api-design)
13. [Database Design](#database-design)
14. [Kafka or Message Broker Design](#kafka-or-message-broker-design)
15. [Transaction Handling](#transaction-handling)
16. [Outbox Pattern](#outbox-pattern)
17. [Inbox Pattern and Idempotency](#inbox-pattern-and-idempotency)
18. [Saga Pattern](#saga-pattern)
19. [CQRS and Read Models](#cqrs-and-read-models)
20. [Inventory Handling](#inventory-handling)
21. [Payment Handling](#payment-handling)
22. [Shipping and Fulfillment](#shipping-and-fulfillment)
23. [Notifications](#notifications)
24. [Failure Scenarios](#failure-scenarios)
25. [Retry, Dead Letter Queue, and Poison Messages](#retry-dead-letter-queue-and-poison-messages)
26. [Event Ordering and Duplicate Events](#event-ordering-and-duplicate-events)
27. [Consistency Model](#consistency-model)
28. [Scalability](#scalability)
29. [Security](#security)
30. [Observability](#observability)
31. [Testing Strategy](#testing-strategy)
32. [Deployment and DevOps](#deployment-and-devops)
33. [Common Mistakes](#common-mistakes)
34. [Sample End-to-End Scenario](#sample-end-to-end-scenario)
35. [Interview Questions and Answers](#interview-questions-and-answers)
36. [Quick Revision Cheat Sheet](#quick-revision-cheat-sheet)

---

## What Is an Order Management System?

An Order Management System, usually called OMS, manages the complete lifecycle of a customer order.

In an ecommerce or marketplace system, a customer places an order. After that, many things must happen:

- The order must be created.
- Inventory must be reserved.
- Payment must be authorized or captured.
- The warehouse must fulfill the order.
- Shipping must be arranged.
- The customer must receive notifications.
- The order status must be updated at every stage.
- Failures must be handled correctly.
- Refunds, cancellations, and returns may need to be supported.

An OMS coordinates this complete business process.

Simple order systems can be built as one monolithic application. But real-world systems often become complicated because multiple teams, services, and external systems are involved. That is where event-driven architecture becomes useful.

---

## Why Event-Driven Architecture?

Event-driven architecture means services communicate by publishing and consuming events.

An event is a fact that something has happened.

Examples:

- `OrderCreated`
- `InventoryReserved`
- `PaymentAuthorized`
- `OrderConfirmed`
- `OrderCancelled`
- `ShipmentCreated`

Instead of one service directly calling every other service, it publishes an event. Other services that care about that event consume it and react.

### Traditional Synchronous Flow

In a synchronous design, the Order Service might call:

1. Inventory Service
2. Payment Service
3. Shipping Service
4. Notification Service

If any service is slow or down, the order request may fail or become very slow.

### Event-Driven Flow

In an event-driven design:

1. Order Service creates the order.
2. Order Service publishes `OrderCreated`.
3. Inventory Service consumes `OrderCreated`.
4. Inventory Service reserves stock and publishes `InventoryReserved`.
5. Payment Service consumes `InventoryReserved`.
6. Payment Service authorizes payment and publishes `PaymentAuthorized`.
7. Order Service consumes `PaymentAuthorized` and marks the order confirmed.
8. Fulfillment, shipping, analytics, and notifications react independently.

### Benefits

- Services are loosely coupled.
- Each service can scale independently.
- Failures are isolated.
- New consumers can be added without changing the producer.
- The system can handle high traffic better.
- Events provide a useful audit trail.

### Tradeoffs

- More complex debugging.
- Eventual consistency instead of immediate consistency.
- Duplicate events must be handled.
- Event ordering needs careful design.
- Schema evolution becomes important.
- More infrastructure is required.

---

## Core Business Requirements

A typical order management system should support these requirements.

### Functional Requirements

- Create an order.
- Validate cart items.
- Reserve inventory.
- Process payment.
- Confirm order.
- Cancel order.
- Release inventory if order fails.
- Refund payment if needed.
- Create shipment.
- Track order status.
- Notify customer by email, SMS, push notification, or in-app notification.
- Support returns and refunds.
- Provide order history.
- Provide admin/customer support views.

### Non-Functional Requirements

- High availability.
- Scalability.
- Reliability.
- Fault tolerance.
- Idempotency.
- Auditability.
- Secure payment handling.
- Observability through logs, metrics, and tracing.
- Low latency for customer-facing APIs.
- Eventual consistency across services.

---

## High-Level System Overview

```mermaid
flowchart LR
    Customer["Customer App / Website"] --> API["API Gateway"]
    API --> OrderSvc["Order Service"]

    OrderSvc --> OrderDB[("Order DB")]
    OrderSvc --> Broker["Event Broker"]

    Broker --> InventorySvc["Inventory Service"]
    Broker --> PaymentSvc["Payment Service"]
    Broker --> FulfillmentSvc["Fulfillment Service"]
    Broker --> ShippingSvc["Shipping Service"]
    Broker --> NotificationSvc["Notification Service"]
    Broker --> AnalyticsSvc["Analytics Service"]

    InventorySvc --> InventoryDB[("Inventory DB")]
    PaymentSvc --> PaymentDB[("Payment DB")]
    FulfillmentSvc --> FulfillmentDB[("Fulfillment DB")]
    ShippingSvc --> ShippingDB[("Shipping DB")]
```

### Main Idea

The customer interacts with the system through APIs. Internally, services communicate mostly through events.

The Order Service owns the order state. Other services own their own domains:

- Inventory Service owns stock and reservations.
- Payment Service owns payment authorization, capture, refund, and payment state.
- Fulfillment Service owns picking and packing.
- Shipping Service owns carrier shipment creation and tracking.
- Notification Service owns user communication.

Each service has its own database. This prevents tight database coupling between services.

---

## Main Services

## 1. API Gateway

The API Gateway is the entry point for client applications.

Responsibilities:

- Route requests to internal services.
- Authenticate users.
- Rate limit traffic.
- Validate request format.
- Add correlation IDs.
- Handle request logging.

Example APIs:

- `POST /orders`
- `GET /orders/{orderId}`
- `POST /orders/{orderId}/cancel`

## 2. Order Service

The Order Service is the central owner of the order lifecycle.

Responsibilities:

- Create orders.
- Store order state.
- Publish order events.
- Consume events from payment, inventory, fulfillment, and shipping.
- Update order status.
- Handle cancellation and timeout logic.

Important statuses:

- `PENDING`
- `INVENTORY_RESERVED`
- `PAYMENT_AUTHORIZED`
- `CONFIRMED`
- `FULFILLING`
- `SHIPPED`
- `DELIVERED`
- `CANCELLED`
- `FAILED`

## 3. Inventory Service

Responsibilities:

- Maintain available stock.
- Reserve stock for orders.
- Release stock when order fails or is cancelled.
- Deduct stock after order is confirmed or shipped.
- Publish inventory events.

Important events:

- `InventoryReserved`
- `InventoryReservationFailed`
- `InventoryReleased`
- `InventoryDeducted`

## 4. Payment Service

Responsibilities:

- Authorize payment.
- Capture payment.
- Refund payment.
- Handle payment provider callbacks.
- Publish payment events.

Important events:

- `PaymentAuthorized`
- `PaymentAuthorizationFailed`
- `PaymentCaptured`
- `PaymentRefunded`

## 5. Fulfillment Service

Responsibilities:

- Send order to warehouse.
- Manage picking and packing.
- Handle fulfillment status.
- Publish fulfillment events.

Important events:

- `FulfillmentStarted`
- `OrderPacked`
- `FulfillmentFailed`

## 6. Shipping Service

Responsibilities:

- Create shipment with carrier.
- Generate tracking number.
- Track shipment status.
- Publish shipping events.

Important events:

- `ShipmentCreated`
- `OrderShipped`
- `OrderDelivered`

## 7. Notification Service

Responsibilities:

- Send order confirmation emails.
- Send payment failure messages.
- Send shipping updates.
- Send delivery messages.

The Notification Service usually consumes events and does not affect the core order transaction.

## 8. Analytics Service

Responsibilities:

- Track order metrics.
- Track conversion.
- Feed dashboards.
- Support business reporting.

Analytics should not block the order flow.

---

## Order Lifecycle

The order lifecycle describes how an order moves from creation to completion.

```mermaid
stateDiagram-v2
    [*] --> PENDING
    PENDING --> INVENTORY_RESERVED
    PENDING --> CANCELLED
    PENDING --> FAILED

    INVENTORY_RESERVED --> PAYMENT_AUTHORIZED
    INVENTORY_RESERVED --> CANCELLED
    INVENTORY_RESERVED --> FAILED

    PAYMENT_AUTHORIZED --> CONFIRMED
    PAYMENT_AUTHORIZED --> CANCELLED
    PAYMENT_AUTHORIZED --> FAILED

    CONFIRMED --> FULFILLING
    FULFILLING --> SHIPPED
    SHIPPED --> DELIVERED

    FAILED --> [*]
    CANCELLED --> [*]
    DELIVERED --> [*]
```

### Typical Happy Path

1. Customer places order.
2. Order is created with status `PENDING`.
3. `OrderCreated` event is published.
4. Inventory Service reserves stock.
5. `InventoryReserved` event is published.
6. Payment Service authorizes payment.
7. `PaymentAuthorized` event is published.
8. Order Service marks order as `CONFIRMED`.
9. Fulfillment Service starts warehouse processing.
10. Shipping Service creates shipment.
11. Customer receives tracking updates.
12. Order is delivered.

### Failure Path Examples

Inventory failure:

1. Order created.
2. Inventory reservation fails.
3. `InventoryReservationFailed` event is published.
4. Order Service marks order as `FAILED` or `CANCELLED`.
5. Customer is notified.

Payment failure:

1. Inventory is reserved.
2. Payment authorization fails.
3. Payment Service publishes `PaymentAuthorizationFailed`.
4. Order Service cancels order.
5. Inventory Service releases reserved stock.
6. Customer is notified.

---

## Event-Driven Flow

```mermaid
sequenceDiagram
    participant C as Customer
    participant API as API Gateway
    participant OS as Order Service
    participant EB as Event Broker
    participant IS as Inventory Service
    participant PS as Payment Service
    participant FS as Fulfillment Service
    participant NS as Notification Service

    C->>API: POST /orders
    API->>OS: Create order
    OS->>OS: Save order as PENDING
    OS->>EB: Publish OrderCreated
    OS-->>API: 202 Accepted / Order Created
    API-->>C: Order received

    EB->>IS: OrderCreated
    IS->>IS: Reserve stock
    IS->>EB: InventoryReserved

    EB->>PS: InventoryReserved
    PS->>PS: Authorize payment
    PS->>EB: PaymentAuthorized

    EB->>OS: PaymentAuthorized
    OS->>OS: Mark order CONFIRMED
    OS->>EB: OrderConfirmed

    EB->>FS: OrderConfirmed
    FS->>FS: Start fulfillment
    FS->>EB: FulfillmentStarted

    EB->>NS: OrderConfirmed
    NS->>C: Send confirmation
```

### Why Return Early to the Customer?

The API can return once the order is accepted and stored, instead of waiting for all downstream steps.

Possible responses:

- `201 Created`: Order created immediately.
- `202 Accepted`: Order request accepted and processing will continue asynchronously.

For an event-driven OMS, `202 Accepted` is often more honest when inventory and payment are processed asynchronously.

---

## Synchronous vs Asynchronous Communication

Both styles can be used in the same system.

### Synchronous Communication

Examples:

- REST
- gRPC
- GraphQL

Use synchronous calls when:

- The user needs an immediate response.
- The caller needs data right now.
- The operation is simple and low risk.

Examples:

- Get order details.
- Validate user authentication.
- Fetch product details.

### Asynchronous Communication

Examples:

- Kafka
- RabbitMQ
- AWS SNS/SQS
- Azure Service Bus
- Google Pub/Sub

Use asynchronous events when:

- Multiple services need to react.
- Processing can happen in the background.
- You want loose coupling.
- You need high throughput.
- A downstream service may be temporarily unavailable.

Examples:

- Order created.
- Payment authorized.
- Inventory reserved.
- Shipment delivered.

### Interview Answer

A strong answer is:

> In a real OMS, I would use both synchronous and asynchronous communication. Customer-facing reads and simple validations can be synchronous. Long-running business workflows such as inventory reservation, payment, fulfillment, shipping, and notifications are better handled asynchronously using events.

---

## Core Domain Entities

## Order

Represents the customer's order.

Important fields:

- `order_id`
- `customer_id`
- `status`
- `total_amount`
- `currency`
- `created_at`
- `updated_at`
- `version`

Example:

```json
{
  "order_id": "ord_123",
  "customer_id": "cust_456",
  "status": "PENDING",
  "total_amount": 2499.00,
  "currency": "INR",
  "created_at": "2026-07-20T10:30:00Z"
}
```

## Order Item

Represents one product inside an order.

Important fields:

- `order_item_id`
- `order_id`
- `product_id`
- `sku`
- `quantity`
- `unit_price`
- `total_price`

## Inventory Reservation

Represents stock reserved for an order.

Important fields:

- `reservation_id`
- `order_id`
- `sku`
- `quantity`
- `status`
- `expires_at`

## Payment

Represents payment state.

Important fields:

- `payment_id`
- `order_id`
- `amount`
- `currency`
- `payment_status`
- `provider`
- `provider_transaction_id`

## Shipment

Represents shipping details.

Important fields:

- `shipment_id`
- `order_id`
- `carrier`
- `tracking_number`
- `status`
- `estimated_delivery_date`

---

## Important Events

Events should describe facts that already happened. Use past tense names.

Good event names:

- `OrderCreated`
- `InventoryReserved`
- `PaymentAuthorized`
- `OrderConfirmed`
- `ShipmentCreated`

Avoid command-like names:

- `CreateOrder`
- `ReserveInventory`
- `AuthorizePayment`

Commands request something. Events say something happened.

### Order Events

- `OrderCreated`
- `OrderConfirmed`
- `OrderCancelled`
- `OrderFailed`
- `OrderFulfillmentStarted`
- `OrderShipped`
- `OrderDelivered`

### Inventory Events

- `InventoryReserved`
- `InventoryReservationFailed`
- `InventoryReleased`
- `InventoryDeducted`

### Payment Events

- `PaymentAuthorized`
- `PaymentAuthorizationFailed`
- `PaymentCaptured`
- `PaymentCaptureFailed`
- `PaymentRefunded`

### Shipping Events

- `ShipmentCreated`
- `ShipmentCreationFailed`
- `ShipmentPickedUp`
- `ShipmentDelivered`

---

## Event Schema Design

A good event schema has metadata and payload.

Example:

```json
{
  "event_id": "evt_789",
  "event_type": "OrderCreated",
  "event_version": 1,
  "occurred_at": "2026-07-20T10:30:00Z",
  "producer": "order-service",
  "correlation_id": "corr_abc",
  "causation_id": "req_xyz",
  "payload": {
    "order_id": "ord_123",
    "customer_id": "cust_456",
    "items": [
      {
        "sku": "SKU-001",
        "quantity": 2,
        "unit_price": 999.00
      }
    ],
    "total_amount": 1998.00,
    "currency": "INR"
  }
}
```

### Important Metadata

`event_id`

Unique ID for the event. Used for idempotency and debugging.

`event_type`

Name of the event, such as `OrderCreated`.

`event_version`

Version of the event schema.

`occurred_at`

Time when the event happened.

`producer`

Service that published the event.

`correlation_id`

ID used to trace a full business flow across services.

`causation_id`

ID of the request or event that caused this event.

### Event Schema Best Practices

- Use past tense names.
- Include event version.
- Include correlation ID.
- Avoid exposing internal database structure.
- Keep payload stable.
- Avoid putting sensitive payment data in events.
- Make consumers tolerant of extra fields.
- Use a schema registry if using Kafka at scale.

---

## API Design

## Create Order

Endpoint:

```http
POST /orders
```

Request:

```json
{
  "customer_id": "cust_456",
  "items": [
    {
      "sku": "SKU-001",
      "quantity": 2
    }
  ],
  "shipping_address_id": "addr_001",
  "payment_method_id": "pm_001"
}
```

Response:

```json
{
  "order_id": "ord_123",
  "status": "PENDING",
  "message": "Order accepted for processing"
}
```

HTTP status:

- Use `201 Created` if order creation is complete.
- Use `202 Accepted` if asynchronous processing continues after the response.

## Get Order

Endpoint:

```http
GET /orders/{order_id}
```

Response:

```json
{
  "order_id": "ord_123",
  "status": "CONFIRMED",
  "items": [
    {
      "sku": "SKU-001",
      "quantity": 2,
      "unit_price": 999.00
    }
  ],
  "total_amount": 1998.00,
  "currency": "INR"
}
```

## Cancel Order

Endpoint:

```http
POST /orders/{order_id}/cancel
```

Request:

```json
{
  "reason": "Customer requested cancellation"
}
```

Response:

```json
{
  "order_id": "ord_123",
  "status": "CANCELLATION_REQUESTED"
}
```

Cancellation may also be asynchronous because inventory, payment, and fulfillment must be coordinated.

---

## Database Design

Each service should own its own database.

Do not allow one service to directly read or write another service's tables. That creates tight coupling and makes independent deployments difficult.

## Order Service Tables

### `orders`

| Column | Type | Notes |
|---|---|---|
| `order_id` | UUID/string | Primary key |
| `customer_id` | UUID/string | Customer who placed order |
| `status` | string | Current order status |
| `total_amount` | decimal | Total amount |
| `currency` | string | Example: INR, USD |
| `created_at` | timestamp | Created time |
| `updated_at` | timestamp | Updated time |
| `version` | integer | Optimistic locking |

### `order_items`

| Column | Type | Notes |
|---|---|---|
| `order_item_id` | UUID/string | Primary key |
| `order_id` | UUID/string | Foreign key |
| `sku` | string | Product SKU |
| `quantity` | integer | Quantity ordered |
| `unit_price` | decimal | Price per unit |
| `total_price` | decimal | Quantity times unit price |

### `outbox_events`

| Column | Type | Notes |
|---|---|---|
| `id` | UUID/string | Primary key |
| `aggregate_id` | string | Usually order ID |
| `event_type` | string | Example: OrderCreated |
| `payload` | JSON | Event body |
| `status` | string | PENDING, PUBLISHED, FAILED |
| `created_at` | timestamp | Created time |
| `published_at` | timestamp | Published time |

### `processed_events`

| Column | Type | Notes |
|---|---|---|
| `event_id` | UUID/string | Primary key |
| `event_type` | string | Event type |
| `processed_at` | timestamp | Processing time |

The `processed_events` table supports idempotency for consumers.

---

## Kafka or Message Broker Design

An event broker stores and delivers events between services.

Popular options:

- Apache Kafka
- RabbitMQ
- AWS SNS/SQS
- Azure Service Bus
- Google Pub/Sub
- NATS

### Kafka Concepts

Topic:

A named stream of events. Example: `orders.events`.

Partition:

A topic is divided into partitions for scalability and parallel processing.

Producer:

Service that publishes events.

Consumer:

Service that reads events.

Consumer group:

A group of service instances that share work.

Offset:

Position of a message in a partition.

### Suggested Topics

Option 1: Domain-based topics

- `order.events`
- `inventory.events`
- `payment.events`
- `shipping.events`

Option 2: Event-specific topics

- `order.created`
- `inventory.reserved`
- `payment.authorized`

For most systems, domain-based topics are easier to manage.

### Partition Key

Use `order_id` as the partition key for order-related events.

Why?

- Events for the same order go to the same partition.
- Ordering is preserved for events of the same order.
- Different orders can still be processed in parallel.

### Interview Answer

> I would partition order-related topics by `order_id` so all events for a single order are processed in order, while different orders can be processed concurrently.

---

## Transaction Handling

One of the hardest problems in event-driven systems is this:

What if the service saves data to the database but fails before publishing the event?

Example:

1. Order Service saves order in database.
2. Service crashes before publishing `OrderCreated`.

Now the order exists, but no downstream service knows about it.

The reverse can also happen:

1. Service publishes event.
2. Service fails before saving database update.

Now other services act on an event for data that was not committed.

This is why we need the outbox pattern.

---

## Outbox Pattern

The outbox pattern guarantees that database updates and event creation happen in the same local transaction.

### How It Works

Instead of directly publishing an event to Kafka inside the request flow:

1. Start database transaction.
2. Save business data, such as order row.
3. Save event in `outbox_events` table.
4. Commit transaction.
5. Separate publisher process reads pending outbox events.
6. Publisher sends events to broker.
7. Mark outbox event as published.

```mermaid
flowchart TD
    A["Create Order Request"] --> B["Begin DB Transaction"]
    B --> C["Insert Order"]
    C --> D["Insert OrderCreated into Outbox"]
    D --> E["Commit Transaction"]
    E --> F["Outbox Publisher Polls Pending Events"]
    F --> G["Publish Event to Broker"]
    G --> H["Mark Outbox Event Published"]
```

### Why It Is Important

The outbox pattern prevents losing events when a service crashes.

### Important Detail

The outbox publisher may publish the same event more than once if it crashes after publishing but before marking the event as published.

That means consumers must be idempotent.

---

## Inbox Pattern and Idempotency

Idempotency means processing the same request or event multiple times has the same effect as processing it once.

In event-driven systems, duplicate events are normal. They can happen because of retries, broker redelivery, or producer failures.

### Inbox Pattern

Each consumer keeps a `processed_events` table.

When a service receives an event:

1. Check if `event_id` already exists in `processed_events`.
2. If yes, skip processing.
3. If no, process event.
4. Save `event_id` in `processed_events`.
5. Commit transaction.

Pseudo-code:

```text
begin transaction

if processed_events contains event_id:
    commit
    return

perform business update
insert event_id into processed_events

commit transaction
```

### Example

If Payment Service receives `InventoryReserved` twice, it should not charge the customer twice.

How to prevent duplicate charge:

- Use `event_id` for idempotency.
- Use `order_id` as payment idempotency key with payment provider.
- Store payment attempt status.
- Ensure unique constraint on `order_id` for active payment authorization.

---

## Saga Pattern

A saga manages a business transaction that spans multiple services.

In a monolith, you might use one database transaction. In microservices, each service has its own database, so one global transaction is not practical.

Saga solves this using local transactions and compensating actions.

### Example Saga

Order placement saga:

1. Create order.
2. Reserve inventory.
3. Authorize payment.
4. Confirm order.
5. Start fulfillment.

If payment fails after inventory is reserved:

1. Mark order failed.
2. Release inventory.
3. Notify customer.

Release inventory is a compensating action.

### Choreography Saga

Each service listens to events and reacts.

```mermaid
flowchart LR
    A["OrderCreated"] --> B["Inventory Service"]
    B --> C["InventoryReserved"]
    C --> D["Payment Service"]
    D --> E["PaymentAuthorized"]
    E --> F["Order Service"]
    F --> G["OrderConfirmed"]
```

Pros:

- Loose coupling.
- No central coordinator.
- Easy for simple flows.

Cons:

- Hard to understand as the flow grows.
- Business process is spread across services.
- Debugging can be harder.

### Orchestration Saga

A central orchestrator tells services what to do.

```mermaid
flowchart TD
    A["Order Saga Orchestrator"] --> B["Reserve Inventory Command"]
    B --> C["Inventory Reserved Reply"]
    C --> D["Authorize Payment Command"]
    D --> E["Payment Authorized Reply"]
    E --> F["Confirm Order Command"]
```

Pros:

- Easier to understand complex workflows.
- Central place for business process.
- Easier timeout and retry management.

Cons:

- Orchestrator can become complex.
- More direct coupling to workflow commands.

### Which Should We Use?

For a simple OMS, choreography is acceptable.

For a complex OMS with many steps, timeouts, retries, and compensations, orchestration is usually better.

### Interview Answer

> I would use a saga because order placement spans multiple services like inventory, payment, and shipping. Since distributed transactions are not ideal, each service performs a local transaction and publishes an event. If a later step fails, we trigger compensating actions such as releasing inventory or refunding payment.

---

## CQRS and Read Models

CQRS means Command Query Responsibility Segregation.

The idea:

- Commands change state.
- Queries read state.

In an OMS, writes may go through domain services, while reads may use optimized read models.

### Why Use CQRS?

Order details may require data from many services:

- Order status from Order Service.
- Payment status from Payment Service.
- Shipment status from Shipping Service.
- Product details from Catalog Service.

Calling all services every time the customer opens an order page can be slow and unreliable.

Instead, a read model can consume events and build a denormalized view.

Example table: `order_summary_view`

| Field | Source |
|---|---|
| `order_id` | Order Service |
| `customer_id` | Order Service |
| `order_status` | Order Service |
| `payment_status` | Payment Service |
| `shipment_status` | Shipping Service |
| `tracking_number` | Shipping Service |

This makes reads fast.

### Tradeoff

The read model is eventually consistent. It may be a few seconds behind the write side.

---

## Inventory Handling

Inventory is one of the most important parts of an OMS.

### Available, Reserved, and Sold Stock

Inventory can be modeled with:

- `available_quantity`
- `reserved_quantity`
- `sold_quantity`

Example:

If total stock is 100 and 5 items are reserved:

- Available: 95
- Reserved: 5

When payment succeeds:

- Reserved decreases.
- Sold increases.

When payment fails:

- Reserved decreases.
- Available increases.

### Reservation Expiry

Inventory reservations should expire.

Example:

If customer creates an order but does not complete payment within 15 minutes, the reservation should be released.

### Preventing Overselling

Use one or more of these:

- Database row locking.
- Optimistic locking with version column.
- Atomic update queries.
- Partition inventory updates by SKU.
- Use reservation records.

Example atomic SQL:

```sql
UPDATE inventory
SET available_quantity = available_quantity - :qty,
    reserved_quantity = reserved_quantity + :qty
WHERE sku = :sku
  AND available_quantity >= :qty;
```

If affected rows = 1, reservation succeeded.

If affected rows = 0, insufficient stock.

---

## Payment Handling

Payment must be handled carefully because duplicate charging is a serious bug.

### Authorization vs Capture

Authorization:

The payment provider checks and holds the amount.

Capture:

The merchant actually collects the money.

Many ecommerce systems authorize payment during order placement and capture it when fulfillment starts or shipment happens.

### Idempotency with Payment Provider

When calling a payment provider, always send an idempotency key.

Good idempotency key:

```text
payment_authorization:{order_id}
```

If the request is retried, the provider should return the same result instead of creating another charge.

### Payment Failure Handling

If payment authorization fails:

- Publish `PaymentAuthorizationFailed`.
- Mark order as failed or payment failed.
- Release inventory.
- Notify customer.

If payment capture fails after authorization:

- Retry capture if safe.
- Alert operations if repeated failure.
- Do not ship order until payment state is clear.

---

## Shipping and Fulfillment

Fulfillment and shipping may be separate services.

Fulfillment means warehouse processing:

- Pick items.
- Pack items.
- Print label.
- Handover to carrier.

Shipping means carrier movement:

- Shipment created.
- Picked up.
- In transit.
- Out for delivery.
- Delivered.

### Fulfillment Flow

1. Consume `OrderConfirmed`.
2. Create fulfillment request.
3. Send order to warehouse management system.
4. Publish `FulfillmentStarted`.
5. Publish `OrderPacked` after packing.
6. Trigger shipment creation.

### Shipping Flow

1. Consume `OrderPacked`.
2. Create shipment with carrier.
3. Store tracking number.
4. Publish `ShipmentCreated`.
5. Track carrier updates.
6. Publish `OrderDelivered`.

---

## Notifications

Notification Service should consume events and send messages.

Examples:

- `OrderCreated`: "We received your order."
- `OrderConfirmed`: "Your order is confirmed."
- `PaymentAuthorizationFailed`: "Payment failed."
- `ShipmentCreated`: "Your order has shipped."
- `OrderDelivered`: "Your order was delivered."

Notification failures should usually not fail the order.

If email sending fails:

- Retry.
- Move to dead letter queue after repeated failures.
- Alert if failure rate is high.

---

## Failure Scenarios

## 1. Inventory Service Is Down

What happens:

- `OrderCreated` remains in broker.
- Inventory Service consumes it when it recovers.
- Order stays `PENDING` or `WAITING_FOR_INVENTORY`.

Mitigation:

- Retry consumption.
- Monitor consumer lag.
- Use order timeout.
- Notify customer if processing takes too long.

## 2. Payment Service Is Down

What happens:

- Inventory may be reserved.
- Payment authorization is delayed.

Mitigation:

- Use reservation expiry.
- Retry payment processing.
- Release inventory if timeout occurs.

## 3. Payment Provider Times Out

This is tricky.

The provider may have processed payment even if our service timed out.

Mitigation:

- Use idempotency key.
- Query provider by transaction ID or idempotency key.
- Do not blindly retry without idempotency.
- Keep payment status as `UNKNOWN` or `PENDING_VERIFICATION`.

## 4. Event Published Twice

Mitigation:

- Consumers must be idempotent.
- Use `event_id`.
- Use unique constraints.
- Use provider idempotency keys.

## 5. Consumer Fails During Processing

Mitigation:

- Process event inside transaction.
- Commit offset only after successful processing.
- Use inbox table.
- Retry failed events.

## 6. Poison Message

A poison message always fails because it is invalid or exposes a bug.

Mitigation:

- Retry limited number of times.
- Move to dead letter queue.
- Alert engineering.
- Provide replay tooling after fix.

---

## Retry, Dead Letter Queue, and Poison Messages

### Retry Strategy

Use retries for temporary failures.

Examples:

- Network timeout.
- Payment provider unavailable.
- Database deadlock.
- Temporary rate limit.

Avoid infinite immediate retries. They can overload the system.

Better approach:

- Retry with exponential backoff.
- Add jitter.
- Set maximum retry attempts.
- Move to DLQ after limit.

### Dead Letter Queue

DLQ stores messages that could not be processed.

Reasons:

- Invalid payload.
- Business rule failure.
- Repeated external API failure.
- Consumer bug.

DLQ messages should be monitored. A DLQ is not a trash bin. It is an operational signal.

### Replay

After fixing the issue, messages can be replayed from DLQ.

Replay must be safe, so consumers still need idempotency.

---

## Event Ordering and Duplicate Events

### Ordering

Kafka preserves order only within a partition.

If events for the same order go to different partitions, order may not be preserved.

Solution:

- Use `order_id` as partition key.

### Duplicate Events

Most brokers provide at-least-once delivery. This means an event can be delivered more than once.

Solution:

- Design idempotent consumers.
- Store processed event IDs.
- Use unique constraints.

### Out-of-Order Events

Sometimes a consumer may receive events in unexpected order, especially if different topics are involved.

Example:

- `PaymentAuthorized` arrives before `InventoryReserved` in a read model.

Mitigation:

- Use event version or aggregate version.
- Keep state machines tolerant.
- Ignore invalid transitions.
- Store pending events temporarily.
- Rebuild read models from event stream if needed.

---

## Consistency Model

Event-driven OMS usually uses eventual consistency.

This means all services will become consistent eventually, but not necessarily immediately.

Example:

- Order Service shows `PENDING`.
- Payment Service has just authorized payment.
- Order Service has not consumed `PaymentAuthorized` yet.
- A few seconds later, Order Service updates status to `CONFIRMED`.

### How to Explain to Users

Do not show confusing internal statuses.

Better UI messages:

- "Order is being processed."
- "Payment is being verified."
- "Preparing shipment."

### Interview Answer

> In this architecture, we accept eventual consistency because the order workflow spans multiple services. We make it reliable using events, retries, idempotent consumers, outbox pattern, and compensating actions.

---

## Scalability

### Scale API Layer

- Run multiple API Gateway instances.
- Use load balancer.
- Keep services stateless where possible.

### Scale Order Service

- Multiple service instances.
- Database indexing.
- Partition by customer or order ID if needed.
- Use caching for frequent reads.

### Scale Kafka Consumers

- Increase partitions.
- Increase consumer instances in the same consumer group.
- Use proper partition key.

Important:

The number of active consumers in one consumer group cannot exceed the number of partitions for parallel processing.

### Scale Database

- Index common queries.
- Use read replicas.
- Archive old orders.
- Partition large tables.
- Use separate read models.

### Hot Partition Problem

If one key receives too much traffic, one partition becomes overloaded.

Example:

- A flash sale for one SKU may overload inventory updates for that SKU.

Mitigation:

- Pre-allocate inventory buckets.
- Use queues per SKU group.
- Apply rate limiting.
- Use careful locking.

---

## Security

### Authentication

Verify user identity using:

- JWT
- OAuth 2.0
- Session tokens

### Authorization

Customers should only access their own orders.

Admin users should have role-based permissions.

### Payment Security

Do not store raw card details.

Use payment provider tokens.

Follow PCI DSS requirements if handling payment data.

### Event Security

Avoid publishing sensitive data in events.

Do not include:

- Raw card numbers.
- CVV.
- Passwords.
- Full personal data unless required.

### Service-to-Service Security

Use:

- mTLS where appropriate.
- Signed tokens.
- Network policies.
- Least privilege access.

---

## Observability

Observability helps understand what the system is doing.

### Logs

Log important business events:

- Order created.
- Inventory reservation failed.
- Payment failed.
- Order confirmed.

Include:

- `order_id`
- `event_id`
- `correlation_id`
- `customer_id` where safe
- error code

Do not log sensitive payment details.

### Metrics

Important metrics:

- Orders created per minute.
- Order confirmation rate.
- Payment failure rate.
- Inventory reservation failure rate.
- Event consumer lag.
- DLQ message count.
- Average order processing time.
- API latency.
- Error rate.

### Distributed Tracing

Use correlation IDs and tracing tools to follow one order across services.

Example tools:

- OpenTelemetry
- Jaeger
- Zipkin
- Grafana Tempo

### Alerts

Alert on:

- High payment failure rate.
- High inventory failure rate.
- Consumer lag above threshold.
- DLQ messages increasing.
- Order stuck in `PENDING` for too long.
- External provider failures.

---

## Testing Strategy

## Unit Tests

Test business logic in each service.

Examples:

- Order total calculation.
- Valid status transitions.
- Inventory reservation logic.
- Payment retry decision logic.

## Integration Tests

Test service with database and broker.

Examples:

- Order Service writes order and outbox event.
- Inventory Service consumes `OrderCreated`.
- Payment Service handles duplicate events.

## Contract Tests

Ensure producers and consumers agree on event schemas.

Example:

- If Order Service publishes `OrderCreated`, Inventory Service should still understand it after schema changes.

## End-to-End Tests

Test full business flows:

- Successful order.
- Inventory failure.
- Payment failure.
- Cancellation.
- Refund.

## Chaos Testing

Test failures:

- Kill consumer while processing.
- Delay payment provider response.
- Duplicate events.
- Broker restart.
- Database temporary failure.

## Load Testing

Test:

- High order creation rate.
- Flash sale traffic.
- Consumer lag.
- Payment provider throttling.

---

## Deployment and DevOps

### Containerization

Each service can be containerized using Docker.

### Orchestration

Use Kubernetes or another orchestration platform.

### CI/CD

Pipeline should:

1. Run unit tests.
2. Run linting.
3. Run integration tests.
4. Build Docker image.
5. Scan for vulnerabilities.
6. Deploy to staging.
7. Run smoke tests.
8. Deploy to production.

### Database Migrations

Use migration tools such as:

- Flyway
- Liquibase
- Alembic
- Prisma migrations

Rules:

- Backward-compatible migrations first.
- Deploy code that supports old and new schema.
- Remove old columns later.

### Event Schema Deployment

Event schemas should be evolved carefully.

Safe changes:

- Add optional fields.
- Add new event version.

Risky changes:

- Remove fields.
- Rename fields.
- Change field type.

---

## Common Mistakes

### Mistake 1: Direct Database Access Across Services

Bad:

Payment Service directly reads Order Service database.

Why bad:

- Tight coupling.
- Schema changes break other services.
- Ownership becomes unclear.

Better:

Use APIs or events.

### Mistake 2: No Idempotency

Bad:

Payment Service charges customer every time it receives `InventoryReserved`.

Better:

Use event ID, order ID, unique constraints, and provider idempotency keys.

### Mistake 3: Publishing Events Outside Transaction

Bad:

Save order, then publish event separately without outbox.

Better:

Use outbox pattern.

### Mistake 4: Putting Sensitive Data in Events

Bad:

Publishing card number in `PaymentAuthorized`.

Better:

Publish only safe references and status.

### Mistake 5: Infinite Retries

Bad:

Retry failed event forever with no delay.

Better:

Use bounded retries, backoff, DLQ, and alerts.

### Mistake 6: No Monitoring of Stuck Orders

Bad:

Orders stay `PENDING` forever.

Better:

Use timeout jobs and alerts.

---

## Sample End-to-End Scenario

### Scenario: Successful Order

Customer places an order for two units of SKU-001.

1. Customer calls `POST /orders`.
2. API Gateway authenticates customer.
3. Order Service validates request.
4. Order Service creates order with status `PENDING`.
5. Order Service writes `OrderCreated` to outbox.
6. Outbox publisher publishes `OrderCreated`.
7. Inventory Service consumes `OrderCreated`.
8. Inventory Service atomically reserves two units.
9. Inventory Service publishes `InventoryReserved`.
10. Payment Service consumes `InventoryReserved`.
11. Payment Service authorizes payment with provider using idempotency key.
12. Payment Service publishes `PaymentAuthorized`.
13. Order Service consumes `PaymentAuthorized`.
14. Order Service marks order `CONFIRMED`.
15. Order Service publishes `OrderConfirmed`.
16. Notification Service sends confirmation.
17. Fulfillment Service starts picking and packing.
18. Shipping Service creates shipment.
19. Customer receives tracking number.
20. Carrier delivers package.
21. Shipping Service publishes `OrderDelivered`.
22. Order Service marks order `DELIVERED`.

### Data State at End

Order:

- Status: `DELIVERED`

Inventory:

- Available quantity reduced.
- Reserved quantity cleared.
- Sold quantity increased.

Payment:

- Payment captured or authorized depending on business policy.

Shipment:

- Shipment status delivered.

---

## Interview Questions and Answers

## 1. What is an event-driven order management system?

An event-driven order management system manages order lifecycle using events for communication between services. When something important happens, such as order creation, inventory reservation, or payment authorization, the responsible service publishes an event. Other services consume that event and perform their own work asynchronously.

## 2. Why use event-driven architecture for OMS?

Because order processing involves multiple independent steps and services. Event-driven architecture gives loose coupling, better scalability, fault isolation, and easier extension. For example, adding analytics or notification consumers does not require changing the Order Service.

## 3. What are the main services in an OMS?

Common services are:

- Order Service
- Inventory Service
- Payment Service
- Fulfillment Service
- Shipping Service
- Notification Service
- Analytics Service
- API Gateway

## 4. What is the order lifecycle?

Typical order lifecycle:

`PENDING -> INVENTORY_RESERVED -> PAYMENT_AUTHORIZED -> CONFIRMED -> FULFILLING -> SHIPPED -> DELIVERED`

Failure states include:

`FAILED`, `CANCELLED`, `PAYMENT_FAILED`, `INVENTORY_FAILED`.

## 5. What is the difference between a command and an event?

A command is a request to do something.

Example:

- `ReserveInventory`

An event is a fact that something already happened.

Example:

- `InventoryReserved`

Commands are usually imperative. Events are usually past tense.

## 6. What is eventual consistency?

Eventual consistency means different services may not have the same state immediately, but they will become consistent after events are processed.

In OMS, payment may be authorized before Order Service updates the order to `CONFIRMED`. This small delay is normal in event-driven systems.

## 7. How do you prevent duplicate payment charges?

Use multiple protections:

- Idempotent event processing.
- `processed_events` table.
- Unique payment record per order.
- Payment provider idempotency key.
- Store and check payment status before retry.

## 8. What is the outbox pattern?

The outbox pattern stores events in the same database transaction as the business update. A separate publisher later reads the outbox table and publishes events to the broker. This prevents losing events if the service crashes after saving data.

## 9. Why do we need idempotency?

Brokers often provide at-least-once delivery, meaning the same event can be delivered more than once. Without idempotency, duplicate events can cause duplicate payments, duplicate shipments, or wrong stock updates.

## 10. What is the inbox pattern?

The inbox pattern stores IDs of processed events. Before processing an event, the consumer checks if the event was already processed. If yes, it skips. If no, it processes and records the event ID.

## 11. What is a saga?

A saga is a way to manage a transaction across multiple services without using a distributed database transaction. Each service performs a local transaction and publishes an event. If a step fails, compensating actions are triggered.

## 12. What is a compensating action?

A compensating action reverses or corrects a previous step.

Examples:

- Release inventory after payment failure.
- Refund payment after fulfillment cancellation.
- Cancel shipment if order is cancelled before dispatch.

## 13. Choreography vs orchestration saga?

Choreography means services react to each other's events without a central coordinator.

Orchestration means a central orchestrator controls the workflow by sending commands and waiting for replies.

Choreography is simple and loosely coupled. Orchestration is better for complex workflows.

## 14. How do you handle inventory overselling?

Use atomic database updates or locking.

Example:

```sql
UPDATE inventory
SET available_quantity = available_quantity - :qty,
    reserved_quantity = reserved_quantity + :qty
WHERE sku = :sku
  AND available_quantity >= :qty;
```

If no row is updated, stock is insufficient.

## 15. What happens if inventory is reserved but payment fails?

Payment Service publishes `PaymentAuthorizationFailed`. Order Service marks order failed or cancelled. Inventory Service consumes cancellation or payment failure event and releases reserved stock. Notification Service informs the customer.

## 16. What happens if payment succeeds but order confirmation fails?

The event should remain in the broker until successfully processed, or the consumer should retry. If the failure is permanent, the message goes to DLQ and alerts are raised. The system should not lose the payment event. The order can be reconciled using payment records and event replay.

## 17. How do you choose Kafka partition key?

Use `order_id` for order-related events. This keeps all events for the same order in the same partition and preserves order for that order.

## 18. Does Kafka guarantee ordering?

Kafka guarantees ordering only within a partition. It does not guarantee global ordering across partitions.

## 19. What delivery guarantee do brokers provide?

Common guarantees:

- At-most-once: message may be lost but not redelivered.
- At-least-once: message is not lost but may be duplicated.
- Exactly-once: very hard end to end; usually limited to specific broker operations.

Most practical systems use at-least-once delivery plus idempotent consumers.

## 20. What is a dead letter queue?

A dead letter queue stores messages that could not be processed after retries. Engineers inspect, fix, and replay them if appropriate.

## 21. How do you handle poison messages?

Use validation, bounded retries, DLQ, alerts, and replay tooling. Do not keep retrying poison messages forever.

## 22. How do you trace one order across services?

Use a `correlation_id` that is passed through APIs, logs, events, and traces. Use distributed tracing tools such as OpenTelemetry.

## 23. How do you monitor the system?

Monitor:

- API latency
- Error rate
- Consumer lag
- DLQ size
- Order success rate
- Payment failure rate
- Inventory failure rate
- Orders stuck in pending state

## 24. What is CQRS?

CQRS separates writes and reads. Commands update the system. Queries read from optimized read models. In OMS, a read model can combine order, payment, and shipping status for fast customer order history pages.

## 25. Why should each service have its own database?

Each service owns its own data and schema. This improves independence, reduces coupling, and allows teams to deploy services separately. Sharing databases across services creates hidden dependencies.

## 26. Can one service directly call another service?

Yes, but use it carefully. Synchronous calls are useful for immediate reads or validations. Asynchronous events are better for long-running workflows and notifications.

## 27. How do you handle order cancellation?

Cancellation depends on current order state.

If order is pending:

- Cancel order.
- Release inventory if reserved.

If payment authorized:

- Void authorization or refund payment.
- Release inventory.

If shipped:

- Cancellation may not be allowed.
- Return process may be started instead.

## 28. How do you handle stuck orders?

Use scheduled jobs or workflow timeouts to find orders stuck in states like `PENDING` or `PAYMENT_PENDING`. Then retry, cancel, or send to manual review. Alerts should notify the operations team.

## 29. What is event schema evolution?

Event schema evolution means changing event structure over time without breaking consumers.

Safe changes:

- Add optional fields.
- Create new event version.

Unsafe changes:

- Remove required fields.
- Rename fields.
- Change field type.

## 30. What is a schema registry?

A schema registry stores event schemas and validates compatibility between producers and consumers. It is commonly used with Kafka and formats like Avro, Protobuf, or JSON Schema.

## 31. What should not be included in events?

Avoid:

- Passwords.
- CVV.
- Raw card numbers.
- Full sensitive personal information unless required.
- Large unnecessary payloads.

## 32. How does Notification Service fit in?

Notification Service consumes events and sends emails, SMS, push, or in-app notifications. It should not block core order processing.

## 33. How do you test duplicate event handling?

Publish the same event twice and verify the service processes it only once. For example, send the same `InventoryReserved` event twice and confirm Payment Service creates only one payment authorization.

## 34. What happens if the broker is down?

If using outbox, services can still save business changes and outbox records. Event publishing resumes when broker recovers. If the broker is unavailable for too long, consumer lag and pending outbox count will increase, and alerts should fire.

## 35. What is consumer lag?

Consumer lag is the difference between the latest message in a topic partition and the last message processed by a consumer. High lag means consumers are falling behind.

## 36. How do you reduce consumer lag?

Options:

- Add more consumer instances.
- Increase topic partitions.
- Optimize processing logic.
- Batch processing.
- Improve database performance.
- Avoid slow external calls inside consumers.

## 37. How do you ensure events are not lost?

Use:

- Durable broker.
- Producer acknowledgements.
- Outbox pattern.
- Retries.
- Monitoring.
- DLQ.
- Idempotent consumers.

## 38. What is optimistic locking?

Optimistic locking uses a version column to prevent conflicting updates. When updating a row, the query checks the expected version. If another transaction changed the row, the update fails and can be retried.

## 39. What is pessimistic locking?

Pessimistic locking locks a row during transaction so other transactions cannot modify it until the lock is released. It can prevent conflicts but may reduce throughput.

## 40. Which locking is better for inventory?

It depends. For high contention SKUs, atomic updates are often better. Optimistic locking can work when conflicts are less frequent. Pessimistic locking can be useful but may reduce performance during flash sales.

## 41. How do you handle external payment provider webhooks?

Payment Service receives webhooks, validates signatures, maps provider status to internal status, updates payment state idempotently, and publishes internal payment events.

## 42. Why not use two-phase commit?

Two-phase commit across microservices is complex, slow, and reduces availability. In modern distributed systems, sagas with local transactions and compensating actions are usually preferred.

## 43. What is exactly-once processing?

Exactly-once processing means each message affects the system exactly one time. End-to-end exactly-once is very difficult because databases, brokers, and external APIs are involved. Most systems use at-least-once delivery with idempotent processing.

## 44. How do you design order status transitions?

Use a state machine. Allow only valid transitions.

Example:

- `PENDING -> CONFIRMED` allowed.
- `DELIVERED -> PAYMENT_FAILED` not allowed.

Invalid transitions should be ignored, rejected, or sent to manual review depending on context.

## 45. How do you handle read-your-write behavior?

After creating an order, the user expects to see it immediately. The Order Service can return the created order directly, and the read model can be updated quickly. If read model lag exists, the UI can show "processing" status using the write-side response.

## 46. What is a correlation ID?

A correlation ID is a unique ID used to connect logs, traces, and events from the same business flow. For example, all logs related to one order placement request can share the same correlation ID.

## 47. How do you handle event replay?

Replay means processing historical events again. Consumers must be idempotent. Read models should be rebuildable. Replays should be controlled to avoid triggering external side effects like sending duplicate emails or charging payment again.

## 48. How do you avoid duplicate notifications during replay?

Separate side-effect consumers from rebuildable read-model consumers. Notification Service should store sent notification records and use idempotency keys. During replay, disable external side effects or use a replay mode.

## 49. How do you handle partial shipment?

Partial shipment means some items ship before others.

The order model should support item-level fulfillment status:

- `PENDING`
- `ALLOCATED`
- `PACKED`
- `SHIPPED`
- `DELIVERED`

Order-level status can be derived:

- `PARTIALLY_SHIPPED`
- `SHIPPED`
- `DELIVERED`

## 50. How do you handle returns?

Return flow:

1. Customer requests return.
2. Return Service validates eligibility.
3. Return authorization is created.
4. Customer ships item back.
5. Warehouse receives item.
6. Refund is processed.
7. Inventory may be restocked if item is sellable.

Events:

- `ReturnRequested`
- `ReturnApproved`
- `ReturnReceived`
- `RefundIssued`

## 51. How do you handle refunds?

Refunds are processed by Payment Service. Refund must be idempotent and linked to the original payment. Payment Service publishes `PaymentRefunded` after successful refund.

## 52. What is the difference between order status and payment status?

Order status represents the overall business lifecycle of the order. Payment status only represents payment state.

Example:

- Order status: `CONFIRMED`
- Payment status: `AUTHORIZED`

They are related but not the same.

## 53. How do you design for high availability?

Use:

- Multiple service instances.
- Load balancing.
- Broker replication.
- Database replication.
- Health checks.
- Graceful degradation.
- Retries and circuit breakers.

## 54. What is a circuit breaker?

A circuit breaker prevents repeated calls to a failing dependency. If a payment provider is failing, the circuit opens and calls fail fast or use fallback. After a cooldown, the system tries again.

## 55. What is backpressure?

Backpressure means slowing down producers or request intake when downstream systems cannot keep up. It prevents overload and cascading failures.

## 56. How do you handle flash sale traffic?

Use:

- Queue-based order intake.
- Rate limiting.
- Inventory atomic updates.
- Pre-reserved stock buckets.
- Caching for product reads.
- Horizontal scaling.
- Async processing.
- Clear customer messaging.

## 57. What is the role of API Gateway?

API Gateway handles routing, authentication, rate limiting, request validation, logging, and correlation IDs before forwarding requests to internal services.

## 58. What should happen if notification fails?

Notification failures should not normally fail the order. Notification Service should retry, use DLQ after repeated failure, and alert if failure rate is high.

## 59. How do you protect customer data?

Use encryption in transit and at rest, access control, least privilege, tokenized payment data, secure logs, and avoid unnecessary personal data in events.

## 60. Explain the whole system in two minutes.

An event-driven OMS manages order lifecycle through independent services. The Order Service creates an order and publishes `OrderCreated` using the outbox pattern. Inventory Service reserves stock and publishes `InventoryReserved`. Payment Service authorizes payment and publishes `PaymentAuthorized`. Order Service confirms the order and publishes `OrderConfirmed`. Fulfillment and Shipping Services process delivery, while Notification Service informs the customer. The system uses Kafka or another broker for asynchronous communication, local databases per service, sagas for distributed workflows, idempotent consumers to handle duplicate events, retries and DLQs for failures, and observability through logs, metrics, and tracing. It accepts eventual consistency in exchange for scalability, resilience, and loose coupling.

---

## Quick Revision Cheat Sheet

### Most Important Concepts

- OMS manages full order lifecycle.
- Event-driven architecture uses events to communicate between services.
- Events are facts and should be named in past tense.
- Each service owns its own database.
- Use outbox pattern to avoid losing events.
- Use inbox pattern/idempotency to handle duplicate events.
- Use saga pattern for workflows across services.
- Use compensating actions when later steps fail.
- Use `order_id` as Kafka partition key for order-related events.
- Accept eventual consistency.
- Monitor consumer lag, DLQ, payment failure, and stuck orders.

### Must-Know Events

- `OrderCreated`
- `InventoryReserved`
- `InventoryReservationFailed`
- `PaymentAuthorized`
- `PaymentAuthorizationFailed`
- `OrderConfirmed`
- `OrderCancelled`
- `ShipmentCreated`
- `OrderDelivered`

### Must-Know Patterns

- Outbox pattern
- Inbox pattern
- Idempotent consumer
- Saga
- CQRS
- Retry with backoff
- Dead letter queue
- Circuit breaker

### Strong Interview Line

> I would design the OMS as an event-driven system where each service owns its data and publishes domain events after local transactions. I would use the outbox pattern for reliable publishing, idempotent consumers for duplicate handling, sagas for cross-service workflows, and retries plus DLQs for failure handling. The system would be eventually consistent, observable through correlation IDs and metrics, and scalable by partitioning events using `order_id`.

---

## Suggested Junior Learning Path

1. Understand the business order lifecycle.
2. Learn basic REST APIs for order creation and lookup.
3. Learn message broker basics.
4. Understand events, commands, topics, partitions, producers, and consumers.
5. Study the outbox pattern.
6. Study idempotency and duplicate event handling.
7. Study saga and compensating actions.
8. Implement a simple version with three services: Order, Inventory, Payment.
9. Add failure handling.
10. Add observability and tests.

---

## Minimal Project Version for Juniors

If juniors need to build a small demo project, start with this scope:

Services:

- Order Service
- Inventory Service
- Payment Service
- Notification Service

Broker:

- Kafka, RabbitMQ, or even an in-memory queue for learning.

Databases:

- PostgreSQL for each service, or separate schemas for local development.

Basic flow:

1. `POST /orders`
2. Publish `OrderCreated`
3. Inventory reserves stock
4. Publish `InventoryReserved`
5. Payment authorizes payment
6. Publish `PaymentAuthorized`
7. Order becomes `CONFIRMED`
8. Notification is sent

Failure flows:

- Inventory unavailable.
- Payment failed.
- Duplicate event.
- Consumer retry.

This small version is enough to teach most important concepts.

---

## Final Summary

An event-driven order management system is a practical example of distributed system design. It teaches service boundaries, asynchronous communication, data ownership, eventual consistency, reliability patterns, failure recovery, and observability.

The most important thing to remember is that event-driven design is not just about publishing messages. It requires careful thinking about business state, transactions, duplicate events, retries, failures, and customer experience.

If your juniors understand this document deeply, they will be able to explain the system end to end and answer most interview questions confidently.
