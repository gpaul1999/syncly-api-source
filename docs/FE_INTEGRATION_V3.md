# Syncly API — Frontend Integration Guide V3

> **Đây là tài liệu bổ sung cho [FE_INTEGRATION_V2.md](./FE_INTEGRATION_V2.md).**  
> Chỉ liệt kê những thứ thay đổi hoặc thêm mới. Những gì không đề cập ở đây thì vẫn như V1/V2.

---

## Changelog

| Thay đổi | Ảnh hưởng |
|---|---|
| `PUT /api/v1/auth/password` — mới | Đổi mật khẩu khi đã đăng nhập |
| `POST /api/v1/auth/forgot-password` — mới | Gửi email đặt lại mật khẩu |
| `POST /api/v1/auth/reset-password` — mới | Xác nhận đặt lại mật khẩu bằng token |
| 4 error codes mới | `AUTH_SAME_PASSWORD`, `AUTH_WRONG_CURRENT_PASSWORD`, `AUTH_USER_NOT_FOUND`, `AUTH_RESET_TOKEN_INVALID` |

---

## 1. Đổi mật khẩu (đã đăng nhập)

```
PUT /api/v1/auth/password
Authorization: Bearer <accessToken>
```

**Request:**
```json
{
  "currentPassword": "matkhaucu123",
  "newPassword": "matkhaumoi456"
}
```

| Field | Rule |
|---|---|
| `currentPassword` | Bắt buộc |
| `newPassword` | Bắt buộc, tối thiểu 8 ký tự |

**Response `204 No Content`** — thành công, không có body.

**Lỗi:**

| Code | HTTP | Ý nghĩa |
|---|---|---|
| `AUTH_WRONG_CURRENT_PASSWORD` | 400 | Mật khẩu hiện tại không đúng |
| `AUTH_SAME_PASSWORD` | 400 | Mật khẩu mới trùng với mật khẩu cũ |
| `VALIDATION_ERROR` | 400 | `newPassword` dưới 8 ký tự |

> Sau khi đổi mật khẩu thành công, **không cần logout** — access token hiện tại vẫn còn hiệu lực cho đến khi hết hạn.

---

## 2. Quên mật khẩu — flow 2 bước

### Bước 1: Yêu cầu gửi email

```
POST /api/v1/auth/forgot-password
Content-Type: application/json
```

**Request:**
```json
{
  "email": "seller@example.com"
}
```

**Response `204 No Content`** — luôn trả về 204, **kể cả khi email không tồn tại** (để tránh leak thông tin).

> **Không cần Authorization header** — endpoint public.

**Flow từ phía người dùng:**
1. User nhập email → FE gọi endpoint này
2. FE hiện thông báo: *"Nếu email tồn tại trong hệ thống, bạn sẽ nhận được hướng dẫn trong vài phút"*
3. User nhận email → click link → FE mở trang reset password với `token` trên URL

**Format link trong email:**
```
https://yourdomain.com/reset-password?token=<uuid>
```
> Domain được cấu hình qua env `FRONTEND_URL`. FE cần route `/reset-password` để bắt token này.

**Token hết hạn sau 15 phút.**

---

### Bước 2: Đặt lại mật khẩu bằng token

```
POST /api/v1/auth/reset-password
Content-Type: application/json
```

**Request:**
```json
{
  "token": "550e8400-e29b-41d4-a716-446655440000",
  "newPassword": "matkhaumoi456"
}
```

| Field | Rule |
|---|---|
| `token` | Lấy từ query param `?token=` trên URL |
| `newPassword` | Bắt buộc, tối thiểu 8 ký tự |

**Response `204 No Content`** — thành công.

**Lỗi:**

| Code | HTTP | Ý nghĩa |
|---|---|---|
| `AUTH_RESET_TOKEN_INVALID` | 400 | Token không tồn tại, đã dùng rồi, hoặc đã hết hạn (> 15 phút) |
| `VALIDATION_ERROR` | 400 | `newPassword` dưới 8 ký tự |

> Token **chỉ dùng được một lần** — sau khi reset thành công, token bị xoá ngay lập tức.  
> Sau khi reset, FE nên redirect user đến trang đăng nhập.

---

## 3. Sơ đồ forgot-password flow (tóm tắt)

```
[Trang login]
    │
    ▼ click "Quên mật khẩu"
[FE] POST /auth/forgot-password { email }
    │
    ▼ 204 (luôn)
[FE] Hiện thông báo "Check email của bạn"
    │
    ▼ User click link trong email
[FE] Route /reset-password?token=<uuid>
    │
    ▼ User nhập mật khẩu mới, submit
[FE] POST /auth/reset-password { token, newPassword }
    │
    ├─ 204 ──→ [FE] Thông báo thành công → redirect đến /login
    └─ 400 (AUTH_RESET_TOKEN_INVALID) ──→ [FE] "Link đã hết hạn hoặc không hợp lệ. Vui lòng thử lại."
```

---

## 4. Error codes mới

Cập nhật vào bảng Error Codes ở Section 9 của FE_INTEGRATION.md:

### Auth (bổ sung)

| Code | HTTP | Ý nghĩa |
|---|---|---|
| `AUTH_WRONG_CURRENT_PASSWORD` | 400 | Mật khẩu hiện tại sai khi đổi password |
| `AUTH_SAME_PASSWORD` | 400 | Mật khẩu mới trùng mật khẩu cũ |
| `AUTH_USER_NOT_FOUND` | 404 | Không tìm thấy user (edge case) |
| `AUTH_RESET_TOKEN_INVALID` | 400 | Token reset không hợp lệ hoặc đã hết hạn |
