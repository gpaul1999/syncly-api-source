# Syncly API — Frontend Integration Guide

> Base URL: `http://localhost:8080` (dev) — override với biến `NEXT_PUBLIC_API_URL`  
> Tất cả request/response dùng `Content-Type: application/json`  
> Tất cả timestamp là **ISO 8601 UTC** (`2024-01-15T10:30:00Z`)

---

## 1. Response envelope

Mọi response đều bọc trong envelope sau:

```json
// Thành công (object)
{ "data": { ... } }

// Thành công (list)
{ "data": [...], "meta": { "limit": 50, "total": 120, "nextCursor": null, "hasNext": false } }

// Lỗi
{ "error": { "code": "AUTH_INVALID_CREDENTIALS", "message": "Invalid email or password" } }
```

FE nên đọc `error.code` (không phải `error.message`) để handle logic vì message có thể thay đổi.

---

## 2. Authentication

### 2.1 Đăng ký

```
POST /api/v1/auth/register
```

**Request:**
```json
{
  "email": "seller@example.com",
  "password": "mypassword123"
}
```

**Response `201`:**
```json
{
  "data": {
    "accessToken": "eyJhbGci...",
    "refreshToken": "eyJhbGci...",
    "expiresIn": 900,
    "tokenType": "Bearer"
  }
}
```

**Lỗi:**
| Code | HTTP | Ý nghĩa |
|---|---|---|
| `AUTH_EMAIL_ALREADY_EXISTS` | 409 | Email đã được đăng ký |
| `VALIDATION_ERROR` | 400 | Email sai format hoặc password < 8 ký tự |

---

### 2.2 Đăng nhập

```
POST /api/v1/auth/login
```

**Request:**
```json
{
  "email": "seller@example.com",
  "password": "mypassword123"
}
```

**Response `200`:** cùng format với register.

**Lỗi:**
| Code | HTTP | Ý nghĩa |
|---|---|---|
| `AUTH_INVALID_CREDENTIALS` | 401 | Email hoặc password sai |

---

### 2.3 Refresh token

```
POST /api/v1/auth/refresh
Header: X-Refresh-Token: <refreshToken>
```

**Response `200`:** token mới (cả access và refresh đều được cấp mới).

**Lỗi:**
| Code | HTTP | Ý nghĩa |
|---|---|---|
| `AUTH_TOKEN_INVALID` | 401 | Refresh token hết hạn hoặc không hợp lệ |

> **Lưu ý:** Access token hết hạn sau **15 phút**. Khi nhận `401` từ bất kỳ endpoint nào, thử refresh. Nếu refresh cũng `401` thì đẩy user về màn login.

---

### 2.4 Đổi mật khẩu

```
PUT /api/v1/auth/password
Authorization: Bearer <accessToken>
```

**Request:**
```json
{
  "currentPassword": "mypassword123",
  "newPassword": "newpassword456"
}
```

**Response `204 No Content`**

**Lỗi:**
| Code | HTTP | Ý nghĩa |
|---|---|---|
| `AUTH_WRONG_CURRENT_PASSWORD` | 422 | Mật khẩu hiện tại không đúng |
| `AUTH_SAME_PASSWORD` | 422 | Mật khẩu mới trùng với mật khẩu cũ |
| `VALIDATION_ERROR` | 400 | Mật khẩu mới < 8 ký tự |

---

### 2.5 Gắn token vào mọi request

Mọi endpoint (trừ register/login/refresh) cần header:

```
Authorization: Bearer <accessToken>
```

---

## 3. Shop — Kết nối sàn TMĐT

### 3.1 Lấy danh sách shop đã kết nối

```
GET /api/v1/shops
Authorization: Bearer <accessToken>
```

**Response `200`:**
```json
{
  "data": [
    {
      "id": "uuid",
      "platform": "SHOPEE",
      "platformShopId": "123456789",
      "shopName": "Shop của Tôi",
      "status": "ACTIVE",
      "tokenExpiresAt": "2024-02-15T10:00:00Z",
      "createdAt": "2024-01-15T08:00:00Z"
    }
  ]
}
```

**`status` values:** `ACTIVE` | `EXPIRED` | `REVOKED`

---

### 3.2 Khởi tạo OAuth — lấy link kết nối

```
GET /api/v1/shops/connect/{platform}
Authorization: Bearer <accessToken>
```

`platform`: `shopee` hoặc `tiktok` (case-insensitive)

**Response `200`:**
```json
{
  "data": {
    "authorizationUrl": "https://partner.shopeemobile.com/api/v2/shop/auth_partner?..."
  }
}
```

**Flow FE:** redirect user đến `authorizationUrl`. Sau khi user authorize, sàn redirect về:
- Shopee: `GET /api/v1/oauth/shopee/callback?code=...&shop_id=...&state=...`
- TikTok: `GET /api/v1/oauth/tiktok/callback?code=...&shop_id=...&state=...`

Backend xử lý callback và redirect về `{FRONTEND_URL}/shops?connected=true` hoặc `?error=...`.

---

### 3.3 Ngắt kết nối shop

```
DELETE /api/v1/shops/{shopId}
Authorization: Bearer <accessToken>
```

**Response `204 No Content`**

---

## 4. Orders

### 4.1 Danh sách đơn hàng

```
GET /api/v1/orders
Authorization: Bearer <accessToken>
```

**Query params (tất cả optional):**

| Param | Type | Mô tả |
|---|---|---|
| `status` | string | Lọc theo trạng thái (xem bảng bên dưới) |
| `from` | ISO 8601 | Từ ngày tạo |
| `to` | ISO 8601 | Đến ngày tạo |
| `limit` | int | Số kết quả (mặc định 50, tối đa 200) |

**Ví dụ:** `GET /api/v1/orders?status=PENDING&limit=20&from=2024-01-01T00:00:00Z`

**`status` values:**
`PENDING` | `CONFIRMED` | `PROCESSING` | `SHIPPED` | `DELIVERED` | `CANCELLED` | `RETURN_REQUESTED` | `RETURNED`

**Response `200`:**
```json
{
  "data": [
    {
      "id": "uuid",
      "shopId": "uuid",
      "platformOrderId": "240115ABCD1234",
      "status": "CONFIRMED",
      "totalAmount": 350000,
      "currency": "VND",
      "buyerName": "Nguyen Van A",
      "buyerPhone": "0901234567",
      "shippingAddress": "123 Nguyen Hue, Q1, TP.HCM",
      "paymentMethod": "COD",
      "note": null,
      "platformCreatedAt": "2024-01-15T10:00:00Z",
      "createdAt": "2024-01-15T10:05:00Z",
      "updatedAt": "2024-01-15T10:05:00Z",
      "items": [
        {
          "id": "uuid",
          "platformSku": "SKU-001",
          "productName": "Áo thun trắng size M",
          "quantity": 2,
          "unitPrice": 150000,
          "totalPrice": 300000
        }
      ]
    }
  ]
}
```

---

### 4.2 Chi tiết đơn hàng

```
GET /api/v1/orders/{orderId}
Authorization: Bearer <accessToken>
```

**Response `200`:** cùng format với 1 phần tử trong danh sách.

**Lỗi:**
| Code | HTTP |
|---|---|
| `ORDER_NOT_FOUND` | 404 |

---

## 5. Products & Inventory

### 5.1 Danh sách sản phẩm

```
GET /api/v1/products
Authorization: Bearer <accessToken>
```

**Response `200`:**
```json
{
  "data": [
    {
      "id": "uuid",
      "name": "Áo thun trắng",
      "internalSku": "AT-TRANG-M",
      "createdAt": "...",
      "updatedAt": "...",
      "inventory": {
        "quantity": 100,
        "reservedQuantity": 5,
        "lowStockThreshold": 10,
        "updatedAt": "..."
      }
    }
  ]
}
```

`inventory` là `null` nếu chưa thiết lập tồn kho.

---

### 5.2 Tạo / Cập nhật / Xóa sản phẩm

```
POST   /api/v1/products
PUT    /api/v1/products/{id}
DELETE /api/v1/products/{id}
```

**Request (POST/PUT):**
```json
{
  "name": "Áo thun trắng",
  "internalSku": "AT-TRANG-M"
}
```

`internalSku` là optional — mã SKU nội bộ của seller, không liên quan đến SKU sàn.

---

### 5.3 Thiết lập tồn kho

```
PUT /api/v1/products/{id}/inventory
```

**Request:**
```json
{
  "quantity": 100,
  "lowStockThreshold": 10
}
```

`lowStockThreshold`: khi tồn kho xuống đến hoặc dưới giá trị này, hệ thống gửi thông báo. Mặc định 5.

---

### 5.4 Điều chỉnh tồn kho

```
POST /api/v1/products/{id}/inventory/adjust
```

**Request:**
```json
{
  "delta": 50,
  "note": "Nhập hàng đợt tháng 1"
}
```

`delta` dương = nhập thêm hàng, âm = xuất/trừ thủ công.

---

### 5.5 Mapping sản phẩm với SKU sàn

Mỗi sản phẩm nội bộ có thể được map với một hoặc nhiều SKU từ các sàn khác nhau. Đây là cơ sở để hệ thống tự động trừ tồn kho khi có đơn mới.

```
GET    /api/v1/products/{id}/mappings
POST   /api/v1/products/{id}/mappings
DELETE /api/v1/products/{id}/mappings/{mappingId}
```

**Request (POST):**
```json
{
  "shopId": "uuid-of-shop",
  "platformItemId": "item-id-tren-san",
  "platformSku": "SKU-tren-san"
}
```

---

## 6. Shipments — Vận đơn

### 6.1 Tạo vận đơn

```
POST /api/v1/shipments
Authorization: Bearer <accessToken>
```

**Request:**
```json
{
  "orderId": "uuid",
  "carrier": "GHN",
  "weight": 500,
  "length": 20,
  "width": 15,
  "height": 10,
  "codAmount": 350000,
  "recipientName": "Nguyen Van A",
  "recipientPhone": "0901234567",
  "recipientAddress": "123 Nguyen Hue",
  "recipientWard": "Bến Nghé",
  "recipientDistrict": "Quận 1",
  "recipientProvince": "TP. Hồ Chí Minh",
  "ghnServiceTypeId": 2,
  "ghnPaymentTypeId": 1,
  "note": "Giao giờ hành chính"
}
```

**`carrier` values:** `GHN` | `GHTK`

Trường recipient là optional — nếu không điền, backend lấy từ thông tin người mua trong đơn hàng.

`ghnServiceTypeId`: `2` = E-Commerce (mặc định), `5` = Express, `53` = Standard  
`ghnPaymentTypeId`: `1` = seller trả phí (mặc định), `2` = buyer trả phí

**Response `201`:**
```json
{
  "data": {
    "id": "uuid",
    "orderId": "uuid",
    "carrier": "GHN",
    "status": "CREATED",
    "trackingCode": "GHN-1234567",
    "labelUrl": null,
    "fee": 35000,
    "estimatedDelivery": "2024-01-17T18:00:00Z",
    "createdAt": "..."
  }
}
```

**Lỗi:**
| Code | HTTP | Ý nghĩa |
|---|---|---|
| `ORDER_NOT_FOUND` | 404 | Đơn hàng không tồn tại |
| `SHIPMENT_ALREADY_EXISTS` | 409 | Đơn đã có vận đơn rồi |
| `SHIPMENT_CARRIER_NOT_CONFIGURED` | 400 | Chưa cấu hình GHN/GHTK token |
| `SHIPMENT_CARRIER_ERROR` | 502 | Lỗi từ API của hãng vận chuyển |

---

### 6.2 Xem vận đơn

```
GET /api/v1/shipments                    — danh sách
GET /api/v1/shipments/{id}               — chi tiết
GET /api/v1/shipments/by-order/{orderId} — theo đơn hàng
```

**`status` values:**
`CREATED` | `PICKED_UP` | `IN_TRANSIT` | `OUT_FOR_DELIVERY` | `DELIVERED` | `FAILED_DELIVERY` | `RETURNING` | `RETURNED` | `CANCELLED`

---

### 6.3 Sync trạng thái thủ công

```
POST /api/v1/shipments/{id}/sync
```

Gọi API của hãng vận chuyển để lấy trạng thái mới nhất. Thường không cần thiết vì hệ thống tự poll mỗi 30 phút.

---

### 6.4 Lấy link in nhãn

```
GET /api/v1/shipments/{id}/label
```

**Response `200`:**
```json
{ "data": "https://online-gateway.ghn.vn/a5/public-api/printA5?token=..." }
```

---

### 6.5 Hủy vận đơn

```
POST /api/v1/shipments/{id}/cancel
```

Chỉ hủy được khi status là `CREATED` hoặc `PICKED_UP`.

**Lỗi:**
| Code | HTTP |
|---|---|
| `SHIPMENT_CANNOT_CANCEL` | 409 |

---

## 7. Notifications — Cấu hình thông báo

Hệ thống gửi thông báo khi: đơn mới, đổi trạng thái đơn, tồn kho thấp.  
FE cần cho user cấu hình kênh nhận thông báo.

**`channel` values:** `TELEGRAM` | `ZALO` | `EMAIL`

### 7.1 Xem / Cập nhật / Xóa cấu hình

```
GET    /api/v1/notifications/settings
GET    /api/v1/notifications/settings/{channel}
PUT    /api/v1/notifications/settings/{channel}
DELETE /api/v1/notifications/settings/{channel}
```

**Request (PUT):**
```json
{
  "recipient": "123456789",
  "enabled": true
}
```

`recipient`:
- TELEGRAM: Chat ID (dạng số, lấy từ `@userinfobot`)
- ZALO: Zalo User ID
- EMAIL: địa chỉ email

---

### 7.2 Gửi test notification

```
POST /api/v1/notifications/settings/{channel}/test
```

Gửi một tin nhắn thử để user xác nhận cấu hình đúng.

**Response `200`:**
```json
{ "data": "Test notification sent" }
```

---

## 8. Reports

Tất cả report endpoint đều cần `Authorization: Bearer`.

### 8.1 Dashboard tổng quan

```
GET /api/v1/reports/dashboard
```

**Response `200`:**
```json
{
  "data": {
    "revenueToday": 1500000,
    "revenueThisWeek": 8500000,
    "revenueThisMonth": 32000000,
    "ordersToday": 12,
    "ordersThisWeek": 67,
    "ordersThisMonth": 245,
    "totalProducts": 48,
    "lowStockCount": 3,
    "outOfStockCount": 1,
    "ordersByStatus": { "DELIVERED": 200, "CANCELLED": 15, "PENDING": 30 },
    "ordersByPlatform": { "SHOPEE": 180, "TIKTOK": 65 }
  }
}
```

---

### 8.2 Báo cáo doanh thu

```
GET /api/v1/reports/revenue?from=...&to=...&groupBy=DAY
```

`groupBy`: `DAY` | `WEEK` | `MONTH`

**Response `200`:**
```json
{
  "data": {
    "totalRevenue": 32000000,
    "totalOrders": 245,
    "series": [
      { "period": "2024-01-15T00:00:00Z", "revenue": 1500000, "orderCount": 12 }
    ]
  }
}
```

---

### 8.3 Thống kê đơn hàng

```
GET /api/v1/reports/orders?from=...&to=...
```

**Response `200`:**
```json
{
  "data": {
    "total": 245,
    "byStatus": { "DELIVERED": 200, "CANCELLED": 15 },
    "byPlatform": { "SHOPEE": 180, "TIKTOK": 65 }
  }
}
```

---

### 8.4 Top sản phẩm bán chạy

```
GET /api/v1/reports/top-products?from=...&to=...&limit=10
```

**Response `200`:**
```json
{
  "data": [
    {
      "platformSku": "SKU-001",
      "productName": "Áo thun trắng",
      "totalQuantity": 150,
      "totalRevenue": 22500000
    }
  ]
}
```

---

### 8.5 Tổng quan tồn kho

```
GET /api/v1/reports/inventory?limit=50
```

**Response `200`:**
```json
{
  "data": {
    "totalProducts": 48,
    "lowStockCount": 3,
    "outOfStockCount": 1,
    "alertItems": [
      {
        "productId": "uuid",
        "productName": "Áo thun đen size S",
        "available": 2,
        "lowStockThreshold": 10,
        "stockStatus": "LOW"
      }
    ]
  }
}
```

`stockStatus`: `LOW` (còn hàng nhưng dưới ngưỡng) | `OUT` (hết hàng)

---

## 9. Error handling — Tổng hợp error codes

### Auth

| Code | HTTP |
|---|---|
| `AUTH_INVALID_CREDENTIALS` | 401 |
| `AUTH_TOKEN_EXPIRED` | 401 |
| `AUTH_TOKEN_INVALID` | 401 |
| `AUTH_EMAIL_ALREADY_EXISTS` | 409 |
| `AUTH_USER_NOT_FOUND` | 404 |
| `AUTH_WRONG_CURRENT_PASSWORD` | 422 |
| `AUTH_SAME_PASSWORD` | 422 |

### Shop / OAuth

| Code | HTTP |
|---|---|
| `SHOP_NOT_FOUND` | 404 |
| `SHOP_ALREADY_CONNECTED` | 409 |
| `SHOP_TOKEN_EXPIRED` | 401 |
| `OAUTH_STATE_INVALID` | 400 |

### Order / Product / Inventory

| Code | HTTP |
|---|---|
| `ORDER_NOT_FOUND` | 404 |
| `PRODUCT_NOT_FOUND` | 404 |
| `INVENTORY_NOT_FOUND` | 404 |
| `INVENTORY_INSUFFICIENT` | 409 |

### Shipment

| Code | HTTP |
|---|---|
| `SHIPMENT_NOT_FOUND` | 404 |
| `SHIPMENT_ALREADY_EXISTS` | 409 |
| `SHIPMENT_CANNOT_CANCEL` | 409 |
| `SHIPMENT_CARRIER_NOT_CONFIGURED` | 400 |
| `SHIPMENT_CARRIER_ERROR` | 502 |

### General

| Code | HTTP |
|---|---|
| `VALIDATION_ERROR` | 400 |
| `FORBIDDEN` | 403 |
| `INTERNAL_ERROR` | 500 |

---

## 10. Gợi ý triển khai FE

### Token management

```typescript
// Interceptor axios/fetch — auto refresh on 401
async function request(config) {
  try {
    return await axios(config);
  } catch (err) {
    if (err.response?.status === 401) {
      const refreshToken = localStorage.getItem('refreshToken');
      const { data } = await axios.post('/api/v1/auth/refresh', null, {
        headers: { 'X-Refresh-Token': refreshToken }
      });
      saveTokens(data.data);
      return axios({ ...config, headers: { Authorization: `Bearer ${data.data.accessToken}` } });
    }
    throw err;
  }
}
```

### OAuth flow

```
1. FE gọi GET /api/v1/shops/connect/shopee
2. Redirect user đến authorizationUrl
3. Shopee redirect về FRONTEND_URL/shops?connected=true
4. FE hiện toast "Kết nối thành công" + reload danh sách shop
```

### Polling đơn hàng mới

Không cần FE poll — backend đã tự sync mỗi 15 phút và qua webhook. FE chỉ cần refresh khi user vào màn danh sách đơn hàng.

### Hiển thị trạng thái vận đơn

```typescript
const SHIPMENT_STATUS_LABEL = {
  CREATED:          'Chờ lấy hàng',
  PICKED_UP:        'Đã lấy hàng',
  IN_TRANSIT:       'Đang vận chuyển',
  OUT_FOR_DELIVERY: 'Đang giao',
  DELIVERED:        'Đã giao',
  FAILED_DELIVERY:  'Giao thất bại',
  RETURNING:        'Đang hoàn',
  RETURNED:         'Đã hoàn',
  CANCELLED:        'Đã hủy',
};
```
