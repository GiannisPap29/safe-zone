# API Reference

## user-service (port 8081)

### `POST /api/auth/register`

```json
{ "name": "Alice", "email": "alice@example.com", "password": "secret123", "role": "SELLER" }
```

- Validation: `name` must not be blank; `email` must not be blank and must be a valid email; `password` must not be
  blank and have at least 6 characters; `role` is required (`CLIENT` or `SELLER`).
- `201 Created` → `{ id, name, email, role, avatar }` (the password is never returned).

### `POST /api/auth/login`

```json
{ "email": "alice@example.com", "password": "secret123" }
```

- `200 OK` → `{ token, userId, email, role }`
- Token (HS256, 24 h): `sub` = userId, plus `email` and `role` claims. Send it as `Authorization: Bearer <token>`.

Emails are stored lower-case, so uniqueness ignores case.

### `GET /api/me` (authenticated)

- `200 OK` → `{ id, name, email, role, avatar }` for the user in the token.

### `PUT /api/me` (authenticated)

```json
{ "name": "Alice B", "avatar": "/api/media/images/{id}" }
```

- Both fields are optional; only the ones sent are changed.
- `name`: not blank, max 100 characters.
- `avatar`: must be a `/api/media/images/{id}` URL; **sellers only** (a CLIENT gets `403`).
- Before saving an avatar, User Service forwards the incoming JWT to Media Service's avatar-validation endpoint
  through Eureka. Missing, unowned, legacy-without-uploader or product images return `404`; validation failure or
  unavailability returns `503`. Neither the avatar nor a name sent with it is saved on failure. Name-only updates
  do not call Media Service.
- `200 OK` → the updated `{ id, name, email, role, avatar }`.

### `GET /actuator/health` (public)

### Errors

Every error is JSON: `{ status, message, errors?, timestamp }` (`errors` lists invalid fields on validation failures).

| Code | When |
|---|---|
| 400 | Validation failed, malformed body, unknown role |
| 401 | Wrong email or password; missing, invalid or expired token (the gateway answers with the same JSON shape: `Authentication required` / `Invalid or expired token`) |
| 403 | A CLIENT sets an avatar |
| 404 | Unknown path, missing user, or avatar missing/not owned/not an avatar |
| 405 | Wrong HTTP method |
| 409 | Email already exists |
| 503 | Avatar validation unavailable; profile changes are not saved |

---

## product-service (port 8082)

Database `products_db` (`PRODUCTS_MONGODB_URI` in `.env`). Same setup as user-service: JWT validation, global
exception handler, actuator, Eureka. Kafka at `KAFKA_BOOTSTRAP_SERVERS` (default `localhost:9092`), topic
`product-deleted`, message `{"productId": "..."}` with the product id as key. Also publishes `PRODUCT_CREATED`
(topic `product-created`, `{ productId, userId }`) and consumes `IMAGE_UPLOADED` / `IMAGE_DELETED` from
media-service to keep `imageUrls` in sync (ADR-006).

A product in every response: `{ id, name, description, price, quantity, userId, imageUrls }`. `imageUrls` lists
the product's image URLs (`/api/media/images/{id}`) in upload order, the first being the cover. It is filled a
moment after an upload; clients don't send it (it's ignored in requests).

| Method & path | Access | Result |
|---|---|---|
| `GET /api/products` | public | `200` list; optional `?userId={id}` = one seller's products (seller dashboard) |
| `GET /api/products/{id}` | public | `200`, or `404` if missing |
| `POST /api/products` | SELLER | `201` (`imageUrls` empty); `userId` is taken from the token; publishes `PRODUCT_CREATED` |
| `PUT /api/products/{id}` | SELLER, owner | `200` |
| `DELETE /api/products/{id}` | SELLER, owner | `204`; publishes `PRODUCT_DELETED { productId }` to Kafka |

- Body: `{ name, description, price, quantity }`. Validation in [DATA-MODEL.md](DATA-MODEL.md#product--product-service).
- A CLIENT writing → `403`. A seller touching **another seller's** product → `404` (the brief: "404 when not
  owned"; other sellers' products aren't revealed).
- Kafka down → the delete still succeeds; the publish failure is logged ([ADR-006](DECISIONS.md#adr-006--asynchronous-events-kafka)).
- Gateway: route `/api/products/**` → product-service; `GET /api/products/**` public.

---

## media-service (port 8083)

Database `media_db` (`MEDIA_MONGODB_URI`). Image files in Cloudflare R2 through the S3 API (`R2_*` in `.env`).
Kafka (ADR-006): publishes `IMAGE_UPLOADED` (topic `image-uploaded`) after every upload and `IMAGE_DELETED`
(topic `image-deleted`) after a delete, `{ mediaId, productId, userId, url }`, keyed by the product id; consumes
`PRODUCT_DELETED` (delete that product's images) and `PRODUCT_CREATED` (audit log).

| Method & path | Access | Result |
|---|---|---|
| `POST /api/media/images` | SELLER | `201 { id, url, productId }` |
| `GET /api/media/images?productId={id}` | public | `200` list of `{ id, url, productId }` for that product |
| `GET /api/media/images/{id}` | public | `200` the image bytes; `304` when `If-None-Match` matches; `404` if missing |
| `GET /api/media/images/{id}/validate-avatar` | SELLER, uploader | `204` if it is the caller's avatar; `404` otherwise |
| `DELETE /api/media/images/{id}` | SELLER, owner | `204` |

**Upload** (`multipart/form-data`):

- `file` (required): JPEG, PNG, GIF or WEBP, max 2 MB.
- `productId` (optional): the seller must own that product, otherwise `404 Product not found`. Without
  `productId` the image is an **avatar**; save its `url` with `PUT /api/me { "avatar": url }`.
- `uploadedBy` is saved internally from the validated JWT subject, not from a request parameter. The public
  upload/list response remains `{ id, url, productId }`.

**Avatar validation:** A seller token is required (`401` without one; `403` for a client). The endpoint checks
metadata only; it accepts existing avatar records with a matching uploader and never authorizes product images
or older records without `uploadedBy`. Existing old images remain readable; re-upload before linking them again.

Checks (ADR-011), each failure → `400` with a message:

| Case | Message |
|---|---|
| Empty file | `File is empty` |
| Declared type not JPEG/PNG/GIF/WEBP (e.g. SVG) | `Only JPEG, PNG, GIF and WEBP images are allowed` |
| Content doesn't match the declared type (e.g. text renamed `.png`) | `File content is not a valid PNG image` |
| Over 2 MB | `File too large (max 2 MB)` |
| No `file` part / not multipart | `Required part 'file' is not present.` / `Expected a multipart/form-data upload…` |

The file is stored under a random name (`images/<uuid>.<ext>`), never the client's file name.

**Serving:** `Content-Type` of the image, `Cache-Control: max-age=31536000, public, immutable` (an image never
changes; a new upload gets a new id), `ETag: "<id>"`, `X-Content-Type-Options: nosniff`.

**Delete:** another seller's image → `404`; an avatar → `403` (avatars are replaced, not deleted); a CLIENT → `403`.

**When a product is deleted**, all its images and files are removed through the `PRODUCT_DELETED` event.

**Dependencies down:** storage or product-service unreachable → `503` (`Image storage unavailable` /
`Product service unavailable`).

---

## Required by the brief (overview)

The table below quotes the brief's paths. **Actual paths** add `/api` in front (e.g. `/me` → `/api/me`,
`/products` → `/api/products`); the full list is in [ADR-007](DECISIONS.md#adr-007--api-path-convention).
Uploads accept JPEG/PNG/GIF/WEBP only ([ADR-011](DECISIONS.md#adr-011--image-upload-validation)).

| Service | Method & path | Access |
|---|---|---|
| User | ~~`POST /auth/register`~~ ✅ | public |
| User | ~~`POST /auth/login`~~ ✅ | public |
| User | ~~`GET /me`, `PUT /me`~~ ✅ implemented above | authenticated |
| Product | ~~`GET /products`, `GET /products/{id}`~~ ✅ | public |
| Product | ~~`POST /products`, `PUT /products/{id}`, `DELETE /products/{id}`~~ ✅ | SELLER, owner only |
| Media | ~~`POST /media/images` (image/* only, ≤ 2 MB)~~ ✅ | SELLER |
| Media | ~~`GET /media/images/{id}` (with caching headers)~~ ✅ | public |
| Media | ~~`DELETE /media/images/{id}` (optional)~~ ✅ | SELLER, owner only |
| All | `GET /actuator/health` | – |

### Status codes required by the brief

| Code | When |
|---|---|
| 400 | Invalid input, wrong file type, file too large |
| 401 / 403 | Unauthenticated / unauthorized |
| 404 | Product or media missing, or not owned |
| 5xx | Must not happen unhandled (global exception handlers) |
