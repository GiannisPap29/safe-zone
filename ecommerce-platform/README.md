# ecommerce-platform (backend)

Maven multi-module backend for buy-01. Project-wide documentation lives in [`../docs`](../docs) and starts at
the [root README](../README.md).

| Module | Type | Port |
|---|---|---|
| `discovery` | Eureka server | 8761 |
| `gateway` | Spring Cloud Gateway | 8080 |
| `user-service` | Spring Boot service | 8081 |
| `product-service` | Spring Boot service | 8082 |
| `media-service` | Spring Boot service | 8083 |

Build and run instructions: [docs/DEVELOPMENT.md](../docs/DEVELOPMENT.md).
