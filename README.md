# Oda

Online ordering for alcoholic drinks. Customers sign in with Google One Tap, browse and search, fill a cart,
pay with Pesapal (M-Pesa or card), and get their order delivered or collected. Staff manage products, stock,
orders and customers from an admin area.

Built on the same stack and patterns as the diner app: Vaadin Flow 25 + Spring Boot 4 + Java 25, JPA,
server-rendered UI with a PWA shell.

## Run it

```bash
cp .env.example .env     # fill in the values, then export them (or set them in your IDE run config)
./mvnw spring-boot:run   # http://localhost:8080
```

Without `GOOGLE_CLIENT_ID` the sign-in button cannot work, and without Pesapal credentials checkout shows a
friendly "payments not configured" message. The app still starts. Sample products are inserted into an empty
database while `SEED_SAMPLE_DATA=true` (the default in dev).

**Google:** create an OAuth *Web* client in Google Cloud Console and add your site's origin (for example
`http://localhost:8080` and your live domain) under *Authorised JavaScript origins*.

**Pesapal:** use the sandbox keys first. `PESAPAL_IPN_URL` and `PESAPAL_CALLBACK_URL` must be public HTTPS
URLs (a tunnel such as ngrok works in development). The paths are `/api/pesapal/ipn` and `/api/pesapal/callback`.

## How an order flows

1. The customer confirms they are 18+ (courtesy gate), signs in, and builds a cart. The cart holds only
   product IDs and quantities; prices and stock are always read from the database.
2. At checkout they enter a date of birth. The server refuses anyone under `SHOP_MIN_AGE`, anyone blocked,
   and any order placed outside trading hours or while ordering is paused.
3. Placing the order **reserves stock** and creates a `PENDING_PAYMENT` order, then sends the customer to Pesapal.
4. An order is marked `PAID` only after the server asks Pesapal for the transaction status and the amount and
   currency match. Redirects and IPN calls never mark anything paid by themselves.
5. Unpaid orders expire after 60 minutes and give their stock back. A payment that arrives after expiry is
   still honoured (the money is real), and the stock count is allowed to go negative so you can see it.
6. Staff move the order through New → Packing → Ready → (On the way) → Delivered/Collected. The final step
   cannot be completed without confirming that the customer's ID was checked, and who confirmed it is recorded.

## Admin

Staff sign in with Google; access is by email and checked on every action. `SHOP_ADMIN_EMAILS` seeds the
first super admin.

| Role | Products, categories, stock | Orders and handover | Customers (view, block) | Sales figures | Staff |
|---|---|---|---|---|---|
| Super admin | yes | yes | yes | yes | yes |
| Admin | yes | yes | yes | yes | no |
| Inventory manager | yes | no | no | no | no |
| Order manager | no | yes | no | no | no |

Stock changes only ever go through one service, atomically, and every change is written to the stock log.
Inventory staff get a notification once when a product first reaches its reorder level.

## Alcohol-specific settings

- `SHOP_MIN_AGE` (default 18), `SHOP_OPEN`, `SHOP_CLOSE`, `SHOP_ENFORCE_HOURS`: Nairobi time. A close time earlier
  than the open time means "after midnight".
- Rules on trading hours, delivery and licences vary by county. These settings are yours to set from your
  licence; the app does not know them.
- Confirm with Pesapal that your business type is allowed to take payments for alcohol before you rely on them.

## Before going live

- Use Postgres: set `DB_URL`, `DB_USER`, `DB_PASSWORD` and run with `--spring.profiles.active=prod`. Add Flyway
  migrations and then set `DDL_AUTO=validate`.
- Back up the database and `data/product-images` together.
- Notifications use in-memory push, so run a single instance (or add a shared broadcaster first).
- Replace the placeholder product images and PWA icons in `src/main/resources/META-INF/resources`.
- Switch `PESAPAL_BASE_URL` to `https://pay.pesapal.com/v3` with live keys, and register the live IPN URL.

## Tests

`./mvnw test` runs unit tests for the age check, trading hours, fulfilment steps, product formatting and role rules.
