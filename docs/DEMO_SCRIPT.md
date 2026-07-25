# Event-Driven Order Management Platform - Demo Script

## Start The System

```bash
docker compose up --build
```

Wait until Kafka, MongoDB, and the four services are running.

## Check Seeded Inventory

```bash
curl http://localhost:8082/api/stock
```

Expected: stock records for `LAPTOP-14`, `KEYBOARD-MECH`, and `MOUSE-WL`.

## Demo 1: Successful Order

```bash
curl -X POST http://localhost:8081/api/orders \
  -H "Content-Type: application/json" \
  -d '{
    "customerId": "demo-success",
    "items": [
      { "sku": "LAPTOP-14", "quantity": 1, "unitPricePaise": 8500000 },
      { "sku": "MOUSE-WL", "quantity": 1, "unitPricePaise": 120000 }
    ]
  }'
```

What to say:

- The HTTP response is `202 Accepted` because the order is accepted, not fully completed synchronously.
- Initial status is `PENDING`.
- Kafka continues the workflow in the background.

Then query orders:

```bash
curl http://localhost:8081/api/orders
```

Expected final state: `CONFIRMED`.

Check payment and notification:

```bash
curl http://localhost:8083/api/payments
curl http://localhost:8084/api/notifications
```

Expected: a successful payment and an `ORDER_CONFIRMED` notification.

## Demo 2: Inventory Failure

```bash
curl -X POST http://localhost:8081/api/orders \
  -H "Content-Type: application/json" \
  -d '{
    "customerId": "demo-inventory-failure",
    "items": [
      { "sku": "LAPTOP-14", "quantity": 99, "unitPricePaise": 8500000 }
    ]
  }'
```

What to say:

- The order is still accepted initially.
- Inventory Service later rejects it because stock is insufficient.
- Order Service consumes `inventory.failed` and marks the order `CANCELLED`.

Check:

```bash
curl http://localhost:8081/api/orders
curl http://localhost:8084/api/notifications
```

Expected: cancelled order with reason `Insufficient stock for SKU LAPTOP-14`, plus an `INVENTORY_FAILED` notification.

## Demo 3: Payment Failure And Compensation

```bash
curl -X POST http://localhost:8081/api/orders \
  -H "Content-Type: application/json" \
  -d '{
    "customerId": "demo-payment-failure",
    "items": [
      { "sku": "LAPTOP-14", "quantity": 3, "unitPricePaise": 8500000 }
    ]
  }'
```

What to say:

- Inventory can reserve the stock.
- Payment fails because the total is above `PAYMENT_MAX_AUTO_APPROVE_PAISE`.
- Order is cancelled.
- Inventory receives `payment.failed` and releases the reserved stock.

Check:

```bash
curl http://localhost:8081/api/orders
curl http://localhost:8083/api/payments
curl http://localhost:8082/api/stock
curl http://localhost:8084/api/notifications
```

Expected: failed payment, cancelled order, stock released, and `PAYMENT_FAILED` notification.

## Run k6 Load Test

```bash
k6 run stress-test/k6-stress-test.js
```

Optional scenarios:

```bash
$env:SCENARIO="smoke"; k6 run stress-test/k6-stress-test.js
$env:SCENARIO="load"; k6 run stress-test/k6-stress-test.js
$env:SCENARIO="stress"; k6 run stress-test/k6-stress-test.js
$env:SCENARIO="spike"; k6 run stress-test/k6-stress-test.js
```

What to say:

- The test measures API latency and order creation errors.
- The teardown waits for asynchronous processing and reports how many orders reached terminal states.
- This validates both HTTP behavior and eventual saga completion.

## Interview Demo Order

Use this sequence in a live interview:

1. Show `OrderWorkflowService` and explain why the first API returns before downstream work finishes.
2. Show `Topics` and the event records in `common-events`.
3. Show `InventoryEventListener` for reservation and compensation.
4. Show `PaymentEventListener` for the configurable payment decision.
5. Show `OrderEventListener` for final state transitions.
6. Run one successful order and one failure scenario.
7. End with production improvements: outbox, retries, DLQ, tracing, stronger stock concurrency control.

