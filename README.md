# Event-Driven Order Management Platform

A production-style Java portfolio project that demonstrates Spring Boot microservices, Kafka-based asynchronous workflows, MongoDB persistence, Dockerized deployment, and Kubernetes manifests.

This is intentionally scoped like a strong final-year CSE project: practical, defensible in interviews, and deep enough to discuss real backend tradeoffs without pretending to be a full enterprise commerce platform.

## Architecture

```text
Client / Postman
      |
      v
Order Service  --order.created-->  Kafka
      ^                              |
      |                              v
      |                       Inventory Service
      |                    inventory.reserved / failed
      |                              |
      |                              v
      |                         Payment Service
      |                    payment.succeeded / failed
      |                              |
      v                              v
Order state updates           Notification Service
```

## Services

| Service | Port | Responsibility |
| --- | ---: | --- |
| `order-service` | 8081 | Accepts orders, publishes `order.created`, updates final order state from downstream events |
| `inventory-service` | 8082 | Seeds stock, reserves inventory, publishes reservation success/failure, releases stock on payment failure |
| `payment-service` | 8083 | Simulates payment authorization after inventory reservation |
| `notification-service` | 8084 | Stores user-facing notifications from success/failure events |
| `common-events` | - | Shared Kafka event contracts |

## Tech Stack

- Java 17
- Spring Boot 3
- Spring Web
- Spring Kafka
- Spring Data MongoDB
- Spring Boot Actuator
- OpenAPI/Swagger on the order and inventory services
- Docker and Docker Compose
- Kubernetes manifests

## Event Flow

1. Client creates an order through `order-service`.
2. `order-service` stores the order as `PENDING` and publishes `order.created`.
3. `inventory-service` consumes the event and checks stock.
4. If stock is available, it reserves inventory and publishes `inventory.reserved`.
5. `payment-service` consumes the reservation event and simulates payment approval.
6. `order-service` consumes payment result events and marks the order `CONFIRMED` or `CANCELLED`.
7. `notification-service` stores notification records for the final user-facing outcome.

## Run Locally

This repo uses Docker-based builds, so you do not need Maven or Java installed locally.

```bash
docker compose up --build
```

Useful endpoints:

```text
POST http://localhost:8081/api/orders
GET  http://localhost:8081/api/orders
GET  http://localhost:8082/api/stock
GET  http://localhost:8083/api/payments
GET  http://localhost:8084/api/notifications
```

Create a successful order:

```bash
curl -X POST http://localhost:8081/api/orders \
  -H "Content-Type: application/json" \
  -d '{
    "customerId": "cust-101",
    "items": [
      { "sku": "LAPTOP-14", "quantity": 1, "unitPricePaise": 8500000 },
      { "sku": "MOUSE-WL", "quantity": 1, "unitPricePaise": 120000 }
    ]
  }'
```

Create an inventory failure:

```bash
curl -X POST http://localhost:8081/api/orders \
  -H "Content-Type: application/json" \
  -d '{
    "customerId": "cust-102",
    "items": [
      { "sku": "LAPTOP-14", "quantity": 99, "unitPricePaise": 8500000 }
    ]
  }'
```

Create a payment failure by crossing the approval threshold:

```bash
curl -X POST http://localhost:8081/api/orders \
  -H "Content-Type: application/json" \
  -d '{
    "customerId": "cust-103",
    "items": [
      { "sku": "LAPTOP-14", "quantity": 3, "unitPricePaise": 8500000 }
    ]
  }'
```

## Kubernetes

The manifests are in `k8s/`.

For a local cluster such as Docker Desktop Kubernetes or Minikube:

```bash
kubectl apply -f k8s/mongo.yaml
kubectl apply -f k8s/kafka.yaml
kubectl apply -f k8s/services.yaml
```

Before applying service manifests, build and load images using your local cluster workflow. For example:

```bash
docker build --build-arg SERVICE=order-service -t event-driven-order-management/order-service:latest .
docker build --build-arg SERVICE=inventory-service -t event-driven-order-management/inventory-service:latest .
docker build --build-arg SERVICE=payment-service -t event-driven-order-management/payment-service:latest .
docker build --build-arg SERVICE=notification-service -t event-driven-order-management/notification-service:latest .
```

## Interview Talking Points

- Event-driven microservices using Kafka topics as integration contracts.
- Saga-style order workflow with compensating inventory release on payment failure.
- Idempotent consumers for inventory reservation and payment processing.
- MongoDB document modeling for orders, stock, reservations, payments, and notifications.
- Independent deployability through separate Spring Boot services.
- Containerized local development with Docker Compose.
- Kubernetes readiness probes and replicated service deployments.
- Failure paths are first-class: inventory failure and payment failure both update order state.

## Resume Line

Built an event-driven order management platform using Java, Spring Boot, Kafka, MongoDB, Docker, and Kubernetes, implementing asynchronous order processing, inventory reservation, payment simulation, notification handling, and Saga-style compensation for failed payments.
