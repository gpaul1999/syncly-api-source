# Syncly API — Deployment Environment Variables

All variables are read from environment at startup. Defaults shown are dev-only — always override the **Required** ones in production.

---

## Infrastructure

| Variable | Required | Default (dev) | Description |
|---|---|---|---|
| `DB_HOST` | Yes | `localhost` | PostgreSQL host |
| `DB_PORT` | Yes | `5432` | PostgreSQL port |
| `DB_NAME` | Yes | `syncly_dev` | Database name |
| `DB_USER` | Yes | `syncly` | Database username |
| `DB_PASSWORD` | Yes | `syncly_pass` | Database password |
| `REDIS_HOST` | Yes | `localhost` | Redis host |
| `REDIS_PORT` | Yes | `6379` | Redis port |
| `REDIS_PASSWORD` | No | *(empty)* | Redis password (leave empty if no auth) |
| `RABBITMQ_HOST` | Yes | `localhost` | RabbitMQ host |
| `RABBITMQ_PORT` | Yes | `5672` | RabbitMQ AMQP port |
| `RABBITMQ_USER` | Yes | `syncly` | RabbitMQ username |
| `RABBITMQ_PASSWORD` | Yes | `syncly_pass` | RabbitMQ password |

---

## Security (must change in production)

| Variable | Required | Min length | Description |
|---|---|---|---|
| `JWT_SECRET` | **Yes** | 32 chars | HMAC secret for access tokens. Dev default is insecure — never use in prod. |
| `JWT_REFRESH_SECRET` | **Yes** | 32 chars | HMAC secret for refresh tokens. Same warning. |
| `ENCRYPTION_KEY` | **Yes** | Exactly 32 chars | AES-256-GCM key for encrypting platform OAuth tokens at rest. |

---

## Application

| Variable | Required | Default | Description |
|---|---|---|---|
| `PORT` | No | `8080` | HTTP port the server listens on |
| `FRONTEND_URL` | Yes | `http://localhost:3000` | Base URL of the frontend app. Used in password-reset emails. |
| `JWT_EXPIRES_IN` | No | `900` | Access token TTL in seconds (default: 15 min) |
| `JWT_REFRESH_EXPIRES_IN` | No | `604800` | Refresh token TTL in seconds (default: 7 days) |

---

## E-commerce Platform Integrations

Set both Shopee and TikTok blocks only if you connect those platforms. Leaving them empty disables the integration without errors.

| Variable | Required | Description |
|---|---|---|
| `SHOPEE_PARTNER_ID` | If using Shopee | Partner ID from Shopee Open Platform |
| `SHOPEE_PARTNER_KEY` | If using Shopee | Partner Key for HMAC signature |
| `SHOPEE_REDIRECT_URL` | If using Shopee | OAuth callback URL (e.g. `https://api.yourdomain.com/api/v1/oauth/shopee/callback`) |
| `SHOPEE_BASE_URL` | No | `https://partner.shopeemobile.com` | Shopee API base URL. Override with `https://partner.uat.shopeemobile.com` for sandbox testing. |
| `TIKTOK_APP_KEY` | If using TikTok | App Key from TikTok Shop Partner Center |
| `TIKTOK_APP_SECRET` | If using TikTok | App Secret |
| `TIKTOK_REDIRECT_URL` | If using TikTok | OAuth callback URL (e.g. `https://api.yourdomain.com/api/v1/oauth/tiktok/callback`) |
| `TIKTOK_AUTH_BASE_URL` | No | `https://partner.tiktokshop.com` | TikTok OAuth base URL. Override for sandbox. |
| `TIKTOK_API_BASE_URL` | No | `https://auth.tiktok-shops.com` | TikTok API base URL. Override for sandbox. |

---

## Shipping Providers

### GHN (Giao Hàng Nhanh)

| Variable | Required | Default | Description |
|---|---|---|---|
| `GHN_TOKEN` | If using GHN | *(empty)* | GHN API token |
| `GHN_SHOP_ID` | If using GHN | *(empty)* | GHN Shop ID |
| `GHN_WEBHOOK_SECRET` | If using GHN | *(empty)* | Secret for validating GHN webhook signatures |
| `GHN_BASE_URL` | No | `https://online-gateway.ghn.vn/shiip/public-api` | GHN API base URL. Override with `https://dev-online-gateway.ghn.vn/shiip/public-api` for sandbox testing. |

### GHTK (Giao Hàng Tiết Kiệm)

| Variable | Required | Description |
|---|---|---|
| `GHTK_TOKEN` | If using GHTK | GHTK API token |
| `GHTK_WEBHOOK_SECRET` | If using GHTK | Secret for validating GHTK webhook signatures |
| `GHTK_PICK_NAME` | If using GHTK | Pickup contact name |
| `GHTK_PICK_ADDRESS` | If using GHTK | Pickup street address |
| `GHTK_PICK_PROVINCE` | If using GHTK | Pickup province |
| `GHTK_PICK_DISTRICT` | If using GHTK | Pickup district |
| `GHTK_PICK_PHONE` | If using GHTK | Pickup phone number |

---

## Email

| Variable | Required | Default | Description |
|---|---|---|---|
| `RESEND_API_KEY` | No | *(empty)* | Resend API key. If empty, reset links are printed to stdout (dev mode). |
| `RESEND_FROM` | No | `Syncly <noreply@syncly.app>` | Sender address for transactional emails. Must be a verified domain in Resend. |

---

## Notifications

Leave empty to disable the channel.

| Variable | Required | Description |
|---|---|---|
| `TELEGRAM_BOT_TOKEN` | No | Bot token from @BotFather. Enables Telegram order/stock notifications. |
| `ZALO_ACCESS_TOKEN` | No | Zalo OA access token. Enables Zalo notifications. |

---

## Quick checklist for a new production deployment

```
[ ] DB_HOST / DB_PORT / DB_NAME / DB_USER / DB_PASSWORD
[ ] REDIS_HOST / REDIS_PORT
[ ] RABBITMQ_HOST / RABBITMQ_PORT / RABBITMQ_USER / RABBITMQ_PASSWORD
[ ] JWT_SECRET               (32+ random chars)
[ ] JWT_REFRESH_SECRET       (32+ random chars, different from JWT_SECRET)
[ ] ENCRYPTION_KEY           (exactly 32 chars)
[ ] FRONTEND_URL             (https://yourdomain.com)
[ ] SHOPEE_PARTNER_ID / SHOPEE_PARTNER_KEY / SHOPEE_REDIRECT_URL
[ ] TIKTOK_APP_KEY / TIKTOK_APP_SECRET / TIKTOK_REDIRECT_URL
[ ] GHN_TOKEN / GHN_SHOP_ID / GHN_WEBHOOK_SECRET
[ ] GHTK_TOKEN / GHTK_WEBHOOK_SECRET / GHTK_PICK_*
[ ] RESEND_API_KEY
```

---

## Generating secrets

```bash
# JWT secrets (Linux/Mac)
openssl rand -hex 32

# ENCRYPTION_KEY (must be exactly 32 ASCII chars)
openssl rand -base64 24 | tr -d '=+/' | head -c 32
```
