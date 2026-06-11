# Syncly API — Frontend Integration Guide V2

> **Đây là tài liệu bổ sung cho [FE_INTEGRATION.md](./FE_INTEGRATION.md).**  
> Chỉ liệt kê những thứ thay đổi hoặc thêm mới. Những gì không đề cập ở đây thì vẫn như V1.

---

## Changelog

| Thay đổi | Ảnh hưởng |
|---|---|
| `GET /api/v1/products` — cursor pagination | Breaking: response có thêm `meta`, không còn trả all |
| `GET /api/v1/users/me` — mới | FE cần dùng để hiện profile |
| `PUT /api/v1/users/me` — mới | Cho phép đổi email |
| Rate limiting — mới | FE phải handle `429` và đọc `Retry-After` |
| Idempotency Key — mới | FE nên gửi khi tạo resource để tránh duplicate |
| 2 error codes mới | `RATE_LIMIT_EXCEEDED`, `IDEMPOTENCY_CONFLICT` |

---

## 1. User Profile (mới)

### 1.1 Xem profile

```
GET /api/v1/users/me
Authorization: Bearer <accessToken>
```

**Response `200`:**
```json
{
  "data": {
    "id": "uuid",
    "email": "seller@example.com",
    "plan": "free",
    "createdAt": "2024-01-15T08:00:00Z"
  }
}
```

**`plan` values:** `free` | `pro` | `enterprise` (gán bởi hệ thống, user không tự sửa được)

---

### 1.2 Cập nhật profile

```
PUT /api/v1/users/me
Authorization: Bearer <accessToken>
```

**Request:**
```json
{
  "email": "newemail@example.com"
}
```

**Response `200`:** cùng format với GET `/users/me`.

**Lỗi:**
| Code | HTTP | Ý nghĩa |
|---|---|---|
| `AUTH_EMAIL_ALREADY_EXISTS` | 409 | Email đã được dùng bởi tài khoản khác |
| `VALIDATION_ERROR` | 400 | Email sai format |

> **Lưu ý:** Nếu gửi email trùng với email hiện tại, server bỏ qua thay đổi và trả về profile không thay đổi (không lỗi).

---

## 2. Product Pagination (thay đổi breaking)

`GET /api/v1/products` **đã thay đổi** — không còn trả toàn bộ danh sách, thay bằng cursor-based pagination.

### Request

```
GET /api/v1/products?limit=20&cursor=<opaque>
Authorization: Bearer <accessToken>
```

**Query params:**

| Param | Type | Default | Max | Mô tả |
|---|---|---|---|---|
| `limit` | int | 20 | 100 | Số sản phẩm mỗi trang |
| `cursor` | string | — | — | Cursor lấy từ response trước, bỏ trống để lấy trang đầu |

### Response `200`

```json
{
  "data": [
    {
      "id": "uuid",
      "name": "Áo thun trắng",
      "internalSku": "AT-TRANG-M",
      "createdAt": "...",
      "updatedAt": "...",
      "inventory": { ... }
    }
  ],
  "meta": {
    "limit": 20,
    "hasNext": true,
    "nextCursor": "MTcwNTI5NjAwMDAwMDp1dWlk..."
  }
}
```

> **Cursor là opaque string** — FE không nên parse hay tự tạo. Chỉ lấy từ `meta.nextCursor` và truyền vào request tiếp theo.  
> Khi `meta.hasNext = false` hoặc `meta.nextCursor = null` thì đã hết dữ liệu.

### Cách phân trang

```typescript
async function fetchAllProducts() {
  const results = [];
  let cursor: string | null = null;

  do {
    const params = new URLSearchParams({ limit: '50' });
    if (cursor) params.set('cursor', cursor);

    const res = await api.get(`/api/v1/products?${params}`);
    results.push(...res.data.data);
    cursor = res.data.meta.hasNext ? res.data.meta.nextCursor : null;
  } while (cursor);

  return results;
}
```

### Cách load-more / infinite scroll

```typescript
const [products, setProducts] = useState([]);
const [cursor, setCursor]     = useState<string | null>(null);
const [hasNext, setHasNext]   = useState(true);

async function loadMore() {
  if (!hasNext) return;
  const params = cursor ? `?limit=20&cursor=${cursor}` : '?limit=20';
  const res = await api.get(`/api/v1/products${params}`);
  setProducts(prev => [...prev, ...res.data.data]);
  setCursor(res.data.meta.nextCursor);
  setHasNext(res.data.meta.hasNext);
}
```

---

## 3. Rate Limiting (mới)

Mọi endpoint đều có rate limit theo IP:

| Nhóm endpoint | Giới hạn |
|---|---|
| `/api/v1/auth/**` | 10 request / phút |
| `/api/v1/webhooks/**` | 100 request / phút |
| Tất cả endpoint khác | 300 request / phút |

### Response headers (có trên mọi response)

```
X-RateLimit-Limit: 300        ← giới hạn của tier này
X-RateLimit-Remaining: 245    ← còn lại trong cửa sổ hiện tại
```

### Khi bị limit (HTTP 429)

```
HTTP/1.1 429 Too Many Requests
Retry-After: 60
X-RateLimit-Limit: 10
X-RateLimit-Remaining: 0
```

```json
{
  "error": {
    "code": "RATE_LIMIT_EXCEEDED",
    "message": "Too many requests, please slow down"
  }
}
```

### Cách handle trong FE

```typescript
// Trong interceptor
if (err.response?.status === 429) {
  const retryAfter = parseInt(err.response.headers['retry-after'] ?? '60', 10);
  await delay(retryAfter * 1000);
  return axios(err.config); // retry 1 lần
}
```

> **Lưu ý thực tế:** Giới hạn 300 req/phút rất rộng rãi cho user thông thường. FE chỉ thực sự gặp 429 nếu có bug loop hoặc nhiều tab cùng poll.

---

## 4. Idempotency Key (mới)

Dùng để tránh duplicate khi mạng không ổn định (FE retry một request đã thành công).

### Áp dụng cho

Tất cả `POST` trên `/api/v1/**` trừ auth và webhooks:
- `POST /api/v1/products`
- `POST /api/v1/products/{id}/mappings`
- `POST /api/v1/products/{id}/inventory/adjust`
- `POST /api/v1/shipments`

### Cách dùng

Gửi header `Idempotency-Key` với giá trị UUID mỗi lần tạo resource:

```
POST /api/v1/products
Authorization: Bearer <accessToken>
Idempotency-Key: 550e8400-e29b-41d4-a716-446655440000
Content-Type: application/json
```

**Nếu gửi lại cùng key (retry):**
- Server trả về response y hệt lần đầu (HTTP status + body giống nhau)
- Thêm header `Idempotency-Replayed: true` để FE biết đây là replay

**Nếu đang có request với cùng key đang xử lý (concurrent):**
```
HTTP/1.1 409 Conflict
```
```json
{
  "error": {
    "code": "IDEMPOTENCY_CONFLICT",
    "message": "A request with this Idempotency-Key is already in progress"
  }
}
```

Key hết hạn sau **24 giờ** — sau đó có thể tái sử dụng.

### Pattern nên dùng

```typescript
import { v4 as uuidv4 } from 'uuid';

// Tạo key khi user bắt đầu action, giữ lại để retry
const idempotencyKey = uuidv4();

async function createProductWithRetry(data: ProductRequest) {
  const MAX_RETRIES = 3;
  for (let i = 0; i < MAX_RETRIES; i++) {
    try {
      const res = await api.post('/api/v1/products', data, {
        headers: { 'Idempotency-Key': idempotencyKey }
      });
      if (res.headers['idempotency-replayed']) {
        console.log('Replayed — product was already created');
      }
      return res.data;
    } catch (err) {
      if (err.response?.status === 409 && 
          err.response.data?.error?.code === 'IDEMPOTENCY_CONFLICT') {
        // Đang có request khác xử lý — đợi rồi retry
        await delay(500);
        continue;
      }
      throw err; // lỗi khác thì không retry
    }
  }
}
```

> **Quan trọng:** Tạo key **một lần** khi user bắt đầu action, **dùng lại key đó** cho mọi lần retry. Không tạo UUID mới mỗi lần retry vì sẽ mất tác dụng.

---

## 5. Error codes mới

Cập nhật vào bảng Error Codes ở Section 9 của FE_INTEGRATION.md:

### General (bổ sung)

| Code | HTTP | Ý nghĩa |
|---|---|---|
| `RATE_LIMIT_EXCEEDED` | 429 | Gửi quá nhiều request |
| `IDEMPOTENCY_CONFLICT` | 409 | Đang có request khác với cùng Idempotency-Key đang xử lý |

---

## 6. Bảng tổng hợp headers quan trọng

### Request headers

| Header | Endpoint | Bắt buộc | Mô tả |
|---|---|---|---|
| `Authorization: Bearer <token>` | Mọi endpoint trừ auth | Có | Access token |
| `X-Refresh-Token: <token>` | `POST /auth/refresh` | Có | Refresh token |
| `Idempotency-Key: <uuid>` | POST tạo resource | Không (khuyến nghị) | Chống duplicate |
| `X-Request-ID: <uuid>` | Mọi endpoint | Không | Correlation ID — server echo lại trong response |

### Response headers

| Header | Ý nghĩa |
|---|---|
| `X-Request-ID` | Correlation ID (server tạo nếu FE không gửi) |
| `X-RateLimit-Limit` | Giới hạn request của tier hiện tại |
| `X-RateLimit-Remaining` | Số request còn lại trong cửa sổ hiện tại |
| `Retry-After` | Số giây cần đợi trước khi retry (chỉ có khi 429) |
| `Idempotency-Replayed` | `true` nếu response được replay từ cache |
