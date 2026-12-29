# API reference

Base URL: `/api/v1`. JSON in and out (`Content-Type: application/json`, body limit 100 KB),
except image uploads, which are `multipart/form-data` with one field named `image`.

Authenticated endpoints need `Authorization: Bearer <accessToken>`. The **Role** column shows
who may call each endpoint. Any other role gets `403 FORBIDDEN`. Records that belong to
someone else return `404 NOT_FOUND`.

Conventions:

- Money is integer centavos (`totalCentavos: 32000` = ₱320.00).
- Timestamps are ISO 8601 in UTC (the app shows them in Asia/Manila time).
- Ids are UUIDs. A malformed id returns 404.
- Lists return `{ "items": [...] }` and accept `limit` (1–100, default 50) and `offset`.
- Errors: `{ "error": { "code", "message", "details"? } }`. Validation errors are
  `400 VALIDATION_ERROR` with `details.fields` mapping field names to messages.

Other paths outside `/api/v1`: `GET /health` returns `{ "status": "ok" }` when the database
answers (`503` otherwise), and `GET /uploads/...` serves uploaded images.

## Auth

| Method | Path | Role | Body / notes |
|---|---|---|---|
| POST | `/auth/register` | public | `{ fullName, email, phone, password }`. Creates a **customer** only. Password 8–72 chars with letters and digits. Phone `09XXXXXXXXX` or `+639…`. → `201 { user, tokens }`. `409 EMAIL_TAKEN`. Rate limited. |
| POST | `/auth/login` | public | `{ email, password }` → `{ user, tokens: { accessToken, refreshToken, expiresIn } }`. `401 INVALID_CREDENTIALS`, `401 ACCOUNT_DISABLED`. Rate limited. |
| POST | `/auth/refresh` | public | `{ refreshToken }` → `{ tokens }` (rotated). Reusing an old token revokes all of the user's sessions: `401 INVALID_REFRESH_TOKEN`. |
| POST | `/auth/logout` | public | `{ refreshToken }` → `204`. Revokes that token. |
| GET | `/auth/me` | any | Session: user, plus `store` (`id`, `name`, `isOpen`) for store accounts or `rider` (`availability`, `vehicleType`, `plateNumber`) for riders. |
| POST | `/auth/change-password` | any | `{ currentPassword, newPassword }` → `204`. Signs out every session. `400 INVALID_CURRENT_PASSWORD`. |

Access tokens expire in 15 minutes (`401 TOKEN_EXPIRED`). The app refreshes them automatically.

## Catalog (customers browsing)

| Method | Path | Role | Notes |
|---|---|---|---|
| GET | `/service-areas` | public | Active deliverable barangays with their delivery fee. |
| GET | `/catalog/stores?q=` | any | Participating stores with `isOpen`, hours and product count. Optional name search. |
| GET | `/catalog/stores/:storeId` | any | Store details with its non-empty categories. 404 for stores outside the program. |
| GET | `/catalog/stores/:storeId/products` | any | Products (archived ones hidden) with `isAvailable` (false when switched off or out of stock) and `maxQuantity`. |

## Customer

| Method | Path | Notes |
|---|---|---|
| GET | `/customer/me/profile` | Name, phone, default delivery address. |
| PATCH | `/customer/me/profile` | Any of `{ fullName, phone, defaultServiceAreaId, defaultAddressLine, defaultLandmark }`. |
| POST | `/customer/orders/preview` | Checkout body (below). Returns the server's quote (lines, subtotal, fee, total) without creating anything. |
| POST | `/customer/orders` | Checkout body **plus header `Idempotency-Key: <uuid>`** (required, `400 IDEMPOTENCY_KEY_REQUIRED`). → `201` order detail. Retrying with the same key returns the same order with `200`. |
| GET | `/customer/orders?scope=active\|history\|all` | Own orders, newest first. |
| GET | `/customer/orders/:id` | Own order detail (below). |

Checkout body. Only ids and quantities are sent: the server sets every price.

```json
{
  "storeId": "…",
  "items": [{ "productId": "…", "quantity": 2 }],
  "delivery": {
    "serviceAreaId": "…",
    "addressLine": "Purok 5, Mabini Street",
    "landmark": "Blue gate",            // optional
    "instructions": "Please call",      // optional
    "contactName": "Juan Dela Cruz",
    "contactPhone": "09171234567"
  }
}
```

Checkout errors:

| Status | Code | When |
|---|---|---|
| 400 | `OUTSIDE_SERVICE_AREA` | The barangay is inactive or outside the configured municipality and province |
| 400 | `QUANTITY_TOO_LARGE`, `ORDER_TOO_LARGE` | More than 99 of one item, or subtotal over ₱100,000 |
| 404 | `STORE_UNAVAILABLE` | Unknown store, a store that is not participating, or one whose owner account is deactivated |
| 409 | `STORE_CLOSED` | The store is closed |
| 409 | `CART_INVALID` | `details.items[]` lists each problem line with `reason`: `NOT_FOUND`, `UNAVAILABLE` or `INSUFFICIENT_STOCK` (with `available`) |

### Order detail (shared by all roles)

```json
{
  "id": "…", "orderNumber": "KHD-001001",
  "status": "RIDER_ASSIGNED", "statusLabel": "Rider assigned",
  "createdAt": "…", "acceptedAt": "…", "readyAt": "…", "pickedUpAt": null, "deliveredAt": null,
  "declinedAt": null, "declineReason": null,
  "store":    { "id": "…", "name": "…", "addressLine": "…", "contactPhone": "…" },
  "customer": { "id": "…", "fullName": "…", "phone": "…" },
  "delivery": { "serviceArea": { … }, "addressLine": "…", "landmark": "…", "instructions": "…",
                "contactName": "…", "contactPhone": "…" },
  "items": [{ "productId": "…", "productName": "Chicken Adobo", "unitPriceCentavos": 8500,
              "quantity": 2, "lineTotalCentavos": 17000 }],
  "subtotalCentavos": 29000, "deliveryFeeCentavos": 3000, "totalCentavos": 32000,
  "payment": { "method": "COD", "status": "PENDING", "amountCentavos": 32000,
               "collectedAt": null, "collectedAmountCentavos": null },
  "rider": { "id": "…", "fullName": "…", "phone": "…", "vehicleType": "…", "plateNumber": "…",
             "assignmentStatus": "ACKNOWLEDGED", "assignedAt": "…", "acknowledgedAt": "…" },
  "statusHistory": [{ "fromStatus": null, "toStatus": "PENDING_STORE_CONFIRMATION",
                      "toStatusLabel": "…", "changedByName": "…", "changedByRole": "CUSTOMER",
                      "note": null, "createdAt": "…" }]
}
```

## Store (role STORE, own store only)

| Method | Path | Notes |
|---|---|---|
| GET | `/store/me` | Store profile and status. `403 STORE_NOT_CONFIGURED` if the account has no store. |
| PATCH | `/store/me` | Any of `{ name, isOpen, description, addressLine, contactPhone, operatingHours }`. |
| POST | `/store/me/logo` | multipart `image`. |
| GET | `/store/dashboard` | Active order counts by status; today's delivered and declined counts and delivered sales (Asia/Manila day). |
| GET / POST | `/store/categories` | List with product counts / create `{ name, sortOrder? }` (`409 CATEGORY_EXISTS`). |
| PATCH / DELETE | `/store/categories/:id` | Rename or reorder / delete (its products become uncategorized). |
| GET / POST | `/store/products` | List (not archived) / create `{ name, description?, priceCentavos, categoryId?, isAvailable?, stockQuantity? }`. `stockQuantity: null` = not tracked. |
| GET / PATCH | `/store/products/:id` | Read / partial update (the same fields). |
| DELETE | `/store/products/:id` | Archives the product (past orders keep it). |
| POST | `/store/products/:id/image` | multipart `image`: JPEG, PNG or WebP up to 2 MB (`413 FILE_TOO_LARGE`, `400` for non-images). |
| GET | `/store/orders?scope=active\|history\|all&status=` | Own store's orders. Active ones are oldest first. |
| GET | `/store/orders/:id` | Detail. |
| POST | `/store/orders/:id/accept` | Pending → Preparing. |
| POST | `/store/orders/:id/decline` | `{ reason }` (3–300 chars). Pending → Declined. Restores reserved stock, voids the payment, notifies the customer. |
| POST | `/store/orders/:id/ready` | Preparing → Ready for pickup. Notifies dispatchers and the customer. |

## Dispatcher (role DISPATCHER)

| Method | Path | Notes |
|---|---|---|
| GET | `/dispatch/dashboard` | Active counts by status; riders available / busy / off duty; today's delivered, declined and cash-pending counts. |
| GET | `/dispatch/orders?scope=active\|history\|all&status=` | All orders. |
| GET | `/dispatch/orders/:id` | Detail. |
| GET | `/dispatch/riders` | Riders with `availability`, `isBusy`, `isAssignable`, `activeOrder`, `completedToday`. |
| PATCH | `/dispatch/riders/:id/availability` | `{ availability: "AVAILABLE" \| "OFF_DUTY" }`. |
| POST | `/dispatch/orders/:id/assign` | `{ riderId, reassign?: false }`. Ready for pickup → Rider assigned. To replace the rider of an order that has not been picked up, send `reassign: true`. |

Assignment errors (`409` unless noted):

| Code | When |
|---|---|
| `ORDER_NOT_ASSIGNABLE` | The order is not ready yet, or is already on the way or finished |
| `ORDER_ALREADY_ASSIGNED` | It already has a rider and `reassign` was not set (for example, another dispatcher got there first) |
| `NOTHING_TO_REASSIGN` | `reassign: true` on an order with no rider |
| `ALREADY_ASSIGNED` | Reassigning to the same rider |
| `RIDER_NOT_FOUND` (404) | Unknown or deactivated rider |
| `RIDER_UNAVAILABLE` | The rider is off duty |
| `RIDER_BUSY` | The rider already has an active delivery |

## Rider (role RIDER, assigned deliveries only)

| Method | Path | Notes |
|---|---|---|
| GET | `/rider/me` | Profile, duty status, active and completed counts. |
| PATCH | `/rider/me/availability` | `{ availability }`. |
| GET | `/rider/deliveries?scope=active\|history` | Active = current assignment plus delivered orders whose cash is not yet confirmed. History = completed deliveries. |
| GET | `/rider/deliveries/:orderId` | Detail with the store pickup and customer delivery information. 404 if the order is not, or is no longer, assigned to this rider. |
| POST | `/rider/deliveries/:orderId/acknowledge` | Accept the assignment (safe to repeat). |
| POST | `/rider/deliveries/:orderId/pickup` | Rider assigned → On the way. |
| POST | `/rider/deliveries/:orderId/deliver` | `{ note? }`. On the way → Delivered. |
| POST | `/rider/deliveries/:orderId/fail` | `{ reason, callAttempts? }`. On the way → Delivery failed (voids COD payment, counts as a customer strike, compensates rider if enabled). |
| POST | `/rider/deliveries/:orderId/collect-payment` | `{ amountCentavos }`, which must equal the order total (`400 AMOUNT_MISMATCH`). Only after delivery (`409 NOT_DELIVERED`), only once (`409 PAYMENT_ALREADY_COLLECTED`). |
| GET | `/rider/earnings?from=&to=` | Period summary (`YYYY-MM-DD`, defaults to today), current cash balance owed to Kuhadala, and recent remittances/payouts. |

`409 ASSIGNMENT_NOT_ACTIVE` means the delivery was reassigned or already completed.

## Partner applications (public)

| Method | Path | Notes |
|---|---|---|
| POST | `/partners/apply` | `{ storeName, ownerName, email, phone, serviceAreaId?, addressLine, description?, message? }`. Rate limited. Notifies admins in-app and via email (`ADMIN_NOTIFICATION_EMAIL`). |

## Admin (role ADMIN)

| Method | Path | Notes |
|---|---|---|
| GET | `/admin/dashboard` | Today's revenue, commission, platform fees, active orders, stores, riders, pending partner requests, and total cash owed by riders. |
| GET / PATCH | `/admin/settings` | Read or update default commission bps, minimum order, platform delivery cut, new-customer COD limit, max failed deliveries, and failed delivery compensation. |
| GET / POST / PATCH | `/admin/service-areas` (`/:id`) | Manage deliverable barangays and flat delivery fees. |
| GET / POST / PATCH | `/admin/stores` (`/:id`) | List, create (returns temporary password), edit, suspend/activate stores, and set per-store commission, minimum order, or promo dates. |
| GET / POST / PATCH | `/admin/users` (`/:id`) | List users (`?role=`), create riders/dispatchers/admins, disable/enable accounts, reset passwords, or clear customer COD strikes (`clearStrikes: true`). |
| GET | `/admin/partner-applications` | List partner applications (`?status=`). |
| POST | `/admin/partner-applications/:id/approve` | Creates the store and owner account, emails credentials if configured, returns temporary password. |
| POST | `/admin/partner-applications/:id/reject` | `{ reviewNote }`. Marks rejected and emails the applicant if configured. |
| GET / POST | `/admin/orders`, `/admin/orders/:id/cancel` | View all orders with full settlement split, or cancel an order before pickup. |
| GET / POST | `/admin/riders/cash`, `/admin/riders/:id/cash` | View rider balances and record `REMITTANCE` (rider → Kuhadala) or `PAYOUT` (Kuhadala → rider). |
| GET | `/admin/reports/summary?from=&to=` | Financial totals plus per-store and per-rider breakdowns. |

Additional cancellation endpoints:
- `POST /customer/orders/:id/cancel` — customer cancels while still `PENDING_STORE_CONFIRMATION`.
- `POST /dispatch/orders/:id/cancel` — dispatcher cancels before pickup (`{ reason }`).

## Notifications (any role, own only)

| Method | Path | Notes |
|---|---|---|
| GET | `/notifications?unreadOnly=&since=&limit=` | Newest first. `since` is an ISO timestamp; only newer items are returned. |
| GET | `/notifications/unread-count` | `{ count }`. |
| POST | `/notifications/:id/read` | `204`. |
| POST | `/notifications/read-all` | `204`. |

## Status codes used for status changes

| Status | Code | Meaning |
|---|---|---|
| 409 | `INVALID_STATUS_TRANSITION` | The order is not in a state that allows this action (`details.currentStatus`) |
| 409 | `ORDER_CHANGED` | Someone else changed the order at the same moment. Refresh and retry. |
