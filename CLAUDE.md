# CLAUDE.md — Syncly API

> File này Claude đọc đầu tiên mỗi session.

---

## 1. Project Overview

| Field | Value |
|---|---|
| **Project name** | Syncly |
| **Description** | SaaS backend giúp seller Việt Nam quản lý đơn hàng từ nhiều sàn TMĐT (Shopee, TikTok Shop) về một nơi |
| **Domain** | E-commerce SaaS |
| **Stage** | MVP |
| **BRD** | `docs/Syncly_BRD_v1.0.pdf` |

---

## 2. Tech Stack

```
Backend:    Java 17 + Spring Boot 4.0.6
Web layer:  Spring WebFlux (reactive REST)
DB driver:  Spring Data R2DBC + PostgreSQL r2dbc-postgresql
Migration:  Flyway (JDBC, chạy lúc startup)
Cache:      Redis (Lettuce reactive)
Queue:      RabbitMQ (Spring AMQP)
Auth:       JWT (jjwt 0.12.6) — stateless, SecurityWebFilterChain
Security:   Spring Security 6 reactive (EnableWebFluxSecurity)
Deploy:     Docker + Docker Compose
```

---

## 3. Project Structure

```
src/main/java/com/syncly/synclyapisource/
├── common/
│   ├── config/          SecurityConfig, WebClientConfig
│   ├── exception/       ErrorCode, AppException, GlobalExceptionHandler
│   ├── response/        ApiResponse<T>
│   └── util/            SignatureUtil (HMAC-SHA256)
├── auth/
│   ├── controller/      AuthController
│   ├── entity/          User (R2DBC)
│   ├── repository/      UserRepository
│   ├── security/        JwtUtil, JwtAuthFilter (WebFilter)
│   └── service/         AuthService + impl
├── platform/
│   ├── Platform.java    enum: SHOPEE | TIKTOK
│   ├── PlatformAdapter.java  interface (OAuth + order methods)
│   ├── dto/             PlatformTokenData, PlatformOrder, PlatformOrderItem, ShopCredentials, OrderSyncFilter
│   ├── shopee/          ShopeeAdapter + dto/ShopeeTokenResponse, ShopeeOrderListResponse, ShopeeOrderDetailResponse
│   └── tiktok/          TiktokAdapter + dto/TiktokTokenResponse, TiktokOrderListResponse
├── shop/
│   ├── config/          ShopeeProperties, TiktokProperties
│   ├── entity/          Shop (R2DBC)
│   ├── repository/      ShopRepository
│   ├── scheduler/       TokenRefreshScheduler
│   ├── controller/      ShopController, OAuthController
│   └── service/         TokenEncryptionService (AES-256-GCM) + ShopService + impls
├── order/
│   ├── controller/      OrderController  GET /api/v1/orders
│   ├── dto/             OrderResponse, OrderItemResponse, OrderListFilter
│   ├── entity/          Order, OrderItem, OrderStatusHistory (R2DBC)
│   ├── enums/           OrderStatus
│   ├── repository/      OrderRepository, OrderItemRepository, OrderStatusHistoryRepository
│   ├── scheduler/       OrderSyncScheduler (poll every 15 min + full sync 2 AM)
│   ├── service/         OrderSyncService, OrderQueryService + impls
│   └── util/            PlatformStatusMapper
├── notification/
│   ├── config/          RabbitMQConfig (exchange, queue, DLQ)
│   ├── consumer/        OrderSyncConsumer (@RabbitListener)
│   ├── controller/      WebhookController  POST /api/v1/webhooks/{shopee,tiktok}
│   ├── dto/             OrderSyncMessage
│   ├── entity/          WebhookEvent (R2DBC)
│   ├── repository/      WebhookEventRepository
│   └── service/         WebhookService + impl (validate sig + dedup + enqueue)
├── inventory/
│   ├── entity/          Inventory, InventoryLog (R2DBC)
│   ├── repository/      InventoryRepository, InventoryLogRepository
│   ├── dto/             InventoryResponse, SetInventoryRequest, AdjustInventoryRequest
│   └── service/         InventoryService + impl, InventoryEventHandler (hook vào order sync)
│   (APIs exposed qua ProductController: GET/PUT /api/v1/products/{id}/inventory)
├── product/
│   ├── entity/          Product, ProductMapping (R2DBC)
│   ├── repository/      ProductRepository, ProductMappingRepository
│   ├── dto/             ProductRequest/Response, ProductMappingRequest/Response
│   ├── controller/      ProductController (CRUD + inventory + mapping endpoints)
│   └── service/         ProductService + impl
└── shipment/
    ├── entity/          Shipment, ShipmentStatusHistory (R2DBC)
    ├── repository/      ShipmentRepository, ShipmentStatusHistoryRepository
    ├── enums/           ShipmentCarrier (GHN, GHTK), ShipmentStatus
    ├── dto/             CreateShipmentRequest, ShipmentResponse, TrackingResponse, ShipmentOrder,
    │                    ShipmentCreationResult, GhnWebhookPayload, GhtkWebhookPayload
    ├── config/          ShipmentProperties (GHN token/shopId/webhookSecret, GHTK token/webhookSecret)
    ├── provider/        ShipmentProvider interface, GhnShipmentProvider, GhtkShipmentProvider
    ├── scheduler/       ShipmentTrackingScheduler (poll mỗi 30 phút)
    ├── controller/      ShipmentController (CRUD + sync + cancel + label)
    │                    ShipmentWebhookController (POST /api/v1/webhooks/shipment/{ghn,ghtk})
    └── service/         ShipmentService + impl

src/main/resources/
├── application.yml
└── db/migration/
    ├── V1__create_core_tables.sql
    └── V2__alter_webhook_payload_to_text.sql
```

---

## 4. Architecture Decisions

- **Reactive end-to-end**: WebFlux + R2DBC, không dùng JPA/Hibernate
- **Không có Spring MVC**: chỉ có WebFlux, không mix hai stack
- **Soft delete**: mọi entity có `deleted_at`, không hard delete
- **Stateless auth**: JWT, không lưu session — `NoOpServerSecurityContextRepository`
- **Token encryption**: access_token và refresh_token của sàn lưu DB dưới dạng AES-256 encrypted
- **API response**: mọi response wrap trong `ApiResponse<T> { data, meta, error }`
- **Keyset pagination**: dùng cursor-based, không dùng OFFSET
- **Timezone**: mọi timestamp store UTC dưới dạng `TIMESTAMPTZ`, Java dùng `OffsetDateTime`
- **PlatformAdapter interface**: mọi call đến Shopee/TikTok đi qua interface này — dễ thêm sàn mới
- **NotificationChannel interface**: (chưa implement) — Telegram, Zalo, Email đều implement chung interface
- **Pessimistic locking inventory**: `SELECT ... FOR UPDATE` để tránh oversell

---

## 5. Naming Conventions

```
Files/classes:  PascalCase       (AuthServiceImpl.java)
Variables:      camelCase        (userId, tokenExpiresAt)
Constants:      UPPER_SNAKE      (MAX_RETRY_COUNT)
DB tables:      snake_case       (order_items, webhook_events)
DB columns:     snake_case       (created_at, platform_shop_id)
Env vars:       UPPER_SNAKE      (JWT_SECRET, DB_PASSWORD)
Error codes:    DOMAIN_ERROR     (AUTH_INVALID_CREDENTIALS, SHOP_NOT_FOUND)
```

---

## 6. API Conventions

```
Base URL:       /api/v1/
Auth:           Authorization: Bearer <access_token>
Refresh:        X-Refresh-Token: <refresh_token>  (header)

Response OK:    { "data": { ... } }
Response list:  { "data": [...], "meta": { "limit", "total", "nextCursor", "hasNext" } }
Response error: { "error": { "code": "AUTH_INVALID_CREDENTIALS", "message": "..." } }
```

---

## 7. Database Conventions

```sql
-- Mọi table có:
id          UUID PRIMARY KEY DEFAULT gen_random_uuid()
created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW()
updated_at  TIMESTAMPTZ NOT NULL DEFAULT NOW()
deleted_at  TIMESTAMPTZ  -- NULL = active

-- Index pattern
CREATE INDEX idx_{table}_{columns} ON {table}({col1}, {col2}) WHERE deleted_at IS NULL;
```

---

## 8. Module Status

| Module | Status | Notes |
|---|---|---|
| build.gradle + dependencies | ✅ | WebFlux + R2DBC + Redis + RabbitMQ + Flyway + JWT |
| Docker Compose | ✅ | PostgreSQL 16 + Redis 7 + RabbitMQ 3 |
| DB Schema (V1 migration) | ✅ | 10 tables, đầy đủ indexes |
| Common layer | ✅ | ApiResponse, ErrorCode, GlobalExceptionHandler, SecurityConfig |
| Auth module | ✅ | Register/Login/Refresh, JWT, JwtAuthFilter |
| Platform adapter interface | ✅ | PlatformAdapter, Platform enum, PlatformTokenData |
| Shop entity + repository | ✅ | R2DBC entity, queries cơ bản |
| OAuth kết nối sàn | ✅ | ShopService, OAuthController, Shopee/TikTok adapters, TokenRefreshScheduler |
| Order sync | ✅ | Webhook (Shopee+TikTok), RabbitMQ consumer, poll scheduler, full sync |
| Order query API | ✅ | GET /api/v1/orders (filter by status/date), GET /api/v1/orders/{id} |
| Inventory management | ✅ | Product CRUD, ProductMapping, Inventory set/adjust, pessimistic lock reserve/release/deduct |
| Notifications (Telegram/Zalo) | ✅ | NotificationChannel interface, Telegram+Zalo+Email channels, low-stock + order event hooks |
| Reports | ✅ | Dashboard, revenue series, order stats, top products, inventory overview |
| Shipment | ✅ | GHN + GHTK providers, create/cancel/track, webhook handler (GHN+GHTK), poll scheduler 30 min |

---

## 9. Environment Variables

```bash
# Xem .env.example để có đầy đủ danh sách
# Dev defaults đã có trong application.yml (chỉ cần override khi cần)
JWT_SECRET, JWT_REFRESH_SECRET   # cần set trong production
ENCRYPTION_KEY                   # AES-256, exactly 32 chars
SHOPEE_PARTNER_ID, SHOPEE_PARTNER_KEY
TIKTOK_APP_KEY, TIKTOK_APP_SECRET
```

---

## 10. Known Issues / Notes

- `application.properties` giữ lại nhưng chỉ có `spring.application.name` — mọi config thực sự ở `application.yml`
- R2DBC không hỗ trợ `@OneToMany` — join/load phải làm thủ công qua separate queries hoặc `DatabaseClient`
- Flyway dùng JDBC (không phải R2DBC), cần có `runtimeOnly 'org.postgresql:postgresql'` trên classpath
