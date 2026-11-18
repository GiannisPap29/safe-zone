# Postman

| File | What it is |
|---|---|
| `buy-01.postman_collection.json` | Every endpoint, through the gateway, with tests on each response |
| `local.postman_environment.json` | `baseUrl` = `http://localhost:8080` (services with `./mvnw spring-boot:run`, or Docker with `docker-compose.dev.yml`) |
| `docker.postman_environment.json` | `baseUrl` = `https://localhost` (Docker Compose, through nginx) |
| `files/` | Upload samples: a real PNG, an SVG and a text file renamed to `.png` |

## Import

1. Postman → **Import** → select the three JSON files.
2. Pick the environment (top right): **buy-01 docker** or **buy-01 local**.
3. For **buy-01 docker**: Settings → General → turn off **SSL certificate verification** (the certificate is
   self-signed).
4. For the uploads: Settings → General → **Working directory** = this `postman/` folder, so `files/sample.png` is
   found. (Or pick the file again in a request's Body tab.)

## Run

Run the folders **in order** (or the whole collection with the **Runner**): each request saves what the next ones
need (`sellerToken`, `clientToken`, `productId`, `mediaId`, …) in collection variables.

| Folder | What it shows |
|---|---|
| 1. Auth & profile | Register a seller and a client, login (token saved automatically), `GET/PUT /api/me` |
| 2. Products | Public list/get, create, the seller's own list (`?userId=`), update |
| 3. Media | Upload a product image and an avatar, serve (cache headers, ETag), list, set the avatar, delete; the product lists its `imageUrls` (Kafka `IMAGE_UPLOADED` / `IMAGE_DELETED`) |
| 4. Errors & security | 400 / 401 / 403 / 404 / 409 cases, all with a JSON error body |
| 5. Delete product | Deleting a product removes its images (Kafka `PRODUCT_DELETED`) |

- Every run registers new users (`seller-<time>@example.com`), so it can be run again without conflicts.
- The test password is the collection variable `password`; it is a test value, not a secret. Tokens are only kept
  in the variables of your local Postman, never in these files.
- Each run leaves one small avatar image in the bucket (avatars can't be deleted, by design).
- With **buy-01 docker**, nginx rate-limits login/register (10/min, burst 20). One run uses about 9 of them;
  running the collection more than twice within a minute gives 429 on the auth requests. Wait a minute.

## Command line (Newman)

```bash
npx newman@6.2.1 run postman/buy-01.postman_collection.json \
    -e postman/docker.postman_environment.json --working-dir postman --insecure
```

`--insecure` accepts the self-signed certificate; leave it out with the `local` environment.
