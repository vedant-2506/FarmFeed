# FarmFeed Implementation Plan

## 1. Project Overview

FarmFeed is an existing fertilizer e-commerce application for farmers and fertilizer vendors. The current repository is a single Spring Boot application that serves static web pages and JSON APIs from the same origin. This plan preserves the existing application and its data model while correcting the farmer shopping flow and strengthening vendor order handling.

## 2. Existing Architecture

- **Frontend:** Static HTML/CSS/JavaScript served from `farmFeed/src/main/resources/static`. The catalog in `Home.html` uses React 18 via browser CDN scripts and `HomeReact.js`; the cart, checkout, farmer account, and vendor dashboard use browser JavaScript.
- **Backend:** Spring Boot 3.5.16, Java 25 target in the working tree, Spring MVC, Spring Data JPA, Spring JDBC, Spring Security, Bean Validation, and Maven.
- **Persistence:** MySQL is configured through environment-backed Spring properties. JPA entities map `products`, `farmer`, `shopkeeper`, `cart_items`, `orders`, and `vendor_inventory`; JDBC also reads the product catalog and related legacy tables.
- **Business logic:** REST controllers delegate to service classes and repositories, although some order endpoints currently trust request-supplied values.
- **Authentication:** Farmer and vendor login endpoints check BCrypt passwords. The frontend stores role and IDs in `localStorage`; the current security filter chain permits all requests and owner IDs are accepted from the client. This is not server-side authorization.
- **Tests:** The checked-in test suite currently contains a Spring application-context test. Existing database/API behavior can be checked against the already-running local application without writing test orders or changing inventory.

## 3. Current Feature Status

| Module | Existing implementation | Problems/gaps found | Proposed changes |
|---|---|---|---|
| Farmer authentication | Phone/password registration and login; profile and password-reset endpoints; BCrypt encoding in the service | Login identity is stored only in browser storage; APIs do not enforce it. Password reset is not authenticated. | Preserve existing login contract and establish a server-side session for authenticated role and ID; protect farmer-owned operations. |
| Vendor authentication | Email/password registration and login; vendor profile and password reset | Vendor APIs trust a caller-supplied vendor ID; security is not enforced by Spring Security. | Preserve login and dashboard behavior; use the authenticated vendor identity for inventory and order operations. |
| Home catalog | React catalog loads actual products, supports categories/search, and has a clickable detail modal | Product cards contain a quantity stepper; product offers use a hard-coded vendor ID; detail modal lacks complete seller/offer data and keyboard dismissal. | Remove card quantity controls, retain Add to Cart, use real vendor inventory offers, and improve accessible detail interactions. |
| Product details | Modal shows image, name, description, category, stock, price, and rating from product data | Price and stock currently come from `products`, not necessarily the vendor's actual offer. No vendor details are shown. | Display the selected `vendor_inventory` offer and vendor identity without replacing the existing product API. |
| Cart | `cart_items` persists farmer/product/vendor/quantity; backend has quantity validation and product stock checks | Client-provided farmer/vendor IDs are not authorized; cart-by-ID mutations do not verify ownership; offer price/stock are not authoritative. | Enforce cart ownership, validate seller offers and stock on the server, and display vendor price/stock. |
| Checkout/payment | Checkout page gathers delivery information, lists cart items, and offers COD, card, and online selections | Order endpoint trusts submitted cart items, vendor IDs, prices, and quantities; cart is cleared in a separate request. Card/online options have no payment integration; totals are browser-calculated. | Place orders from the persisted cart in a transaction, calculate prices on the server, clear cart only on success, validate delivery fields, and offer COD only. |
| Farmer orders/tracking | Farmer account page and order history script display persisted orders and status progress | Order queries accept a farmer ID without authentication; existing status transition validation is incomplete. | Restrict order history to the signed-in farmer and preserve the existing `pending`, `shifting`, `delivered`, `rejected`, and `cancelled` vocabulary. |
| Vendor inventory | Vendor dashboard uses `vendor_inventory` for seller-specific price and stock; updates and soft removal exist | Inventory endpoints trust the vendor ID; input constraints and order reservation/restoration are inconsistent. | Authorize inventory by session identity, validate nonnegative quantities/prices, and use the same inventory records for catalog and checkout. |
| Vendor orders | Vendor dashboard lists pending and shifting orders and includes accept/reject/ship/deliver actions | The accept UI can update status without assigning the vendor; most actions accept any order ID; valid state transitions and stock restoration are not enforced. | Bind order actions to the signed-in vendor, validate transitions, assign the selected seller, and restore reserved stock once when an order is rejected/cancelled. |
| Admin | Admin login, user/vendor management, statistics, notifications, and order dashboard endpoints/pages exist | The current application security configuration permits all requests; admin actions are not consistently tied to a server-side admin identity. | Preserve all admin pages/endpoints; avoid destructive changes. Clearly flag any authorization behavior not covered by this focused implementation. |

## 4. Requirements

1. Keep the existing Spring Boot/static-page architecture and preserve existing pages, APIs, tables, and records.
2. Keep the home product card informational: image, name, category, rating, description, offer price/stock, seller, and an action; no quantity stepper.
3. Use vendor inventory as the authoritative seller offer and do not assume a vendor ID.
4. Keep a database-backed cart, enforce valid quantity and ownership on the backend, and show current seller pricing.
5. Accept only the implemented payment method (Cash on Delivery); do not imply a payment gateway exists.
6. Create checkout orders from persisted cart rows, calculate totals on the server, reserve stock transactionally, and clear the cart only when order creation succeeds.
7. Limit farmer and vendor access to their own data and validate vendor order transitions.
8. Retain the current order status vocabulary and admin functionality.
9. Update the root README with only verified architecture, features, routes, setup, and test evidence.
10. Do not drop tables, delete records, or apply destructive migrations.

## 5. Identified Defects

- `HomeReact.js` still renders a quantity selector inside every product card and assigns `vendorId = 1`.
- The existing checkout sends client-built prices and cart rows to `/api/orders/place`.
- `OrderService.createOrdersFromCart` trusts those values, clamps stock at zero rather than rejecting oversell, and does not decrement seller inventory.
- Checkout clears the database cart in a second request after order creation, so a failed clear leaves duplicate cart contents.
- Cart reads and writes accept caller-supplied farmer IDs, and cart-ID updates/deletes do not check the owning farmer.
- Vendor inventory and order APIs accept arbitrary vendor IDs. The accept path may change status without assigning the vendor.
- The checkout advertises card and online payment without a configured payment gateway.
- Existing README technology, endpoint, security, and setup claims do not consistently match the current project configuration.

## 6. Proposed Technical Changes

### Backend

- Add role/identity data to the existing login session while preserving response fields used by the current pages.
- Add authorization checks for farmer cart/order operations and vendor inventory/order operations.
- Add an additive catalog/offer response backed by active `vendor_inventory` rows and existing products/vendors.
- Use repository-level transactional stock reservation for order placement; validate the seller offer and quantity before saving any order.
- Restore a rejected/cancelled reservation once, and validate vendor status transitions.
- Keep existing database tables and order record shape; no schema migration is planned.

### Frontend

- Remove the product-card stepper and render seller/offer price and stock from the backend.
- Keep product details accessible by click, keyboard, and close controls.
- Keep cart quantity controls, display seller stock/price, and refresh the cart count after updates.
- Submit delivery details and selected COD method only; never submit authoritative prices or cart quantities.
- Keep existing farmer, vendor, and admin pages and workflows.

### Documentation

- Add this analysis and implementation plan before source changes.
- Replace unsupported README claims with facts verified from the repository and executed checks.
- Use existing screenshot files only as existing project assets; do not describe them as newly captured unless captured from this run.

## 7. Database Impact

No schema change is planned. The implementation uses the existing `vendor_inventory` seller-offer rows, `cart_items` rows, and `orders` rows. Any database-backed verification will be read-only unless a test explicitly creates and cleans up isolated test data; the current local application has a live MySQL connection and production-like data, so no order or inventory mutations will be made during QA without a safe isolated test environment.

## 8. API Impact

- Existing product, cart, order, vendor-inventory, and authentication routes remain available.
- A new read-only catalog-offer endpoint may be added for seller-specific catalog data.
- Existing checkout input remains backward-compatible where practical, but server-calculated cart/order values become authoritative; unsupported payment methods are rejected.
- Owner-scoped operations require the matching authenticated role and identity.

## 9. Frontend Impact

- Product card composition, catalog offer display, and accessible details will change without replacing the existing branding or page architecture.
- Checkout will present COD only and use server-confirmed order totals.
- Cart and role dashboards retain their existing page locations and primary navigation.

## 10. Testing Strategy

1. Run targeted Java tests/build without deleting or replacing the running application's `target` output.
2. Add focused service/controller tests for cart ownership, stock limits, persisted-cart checkout, transactional stock, and valid/invalid status transitions.
3. Use safe GET-only API checks against the existing running application; do not place orders or modify inventory in the live local database.
4. Use browser checks for the public catalog and details. Farmer/vendor E2E tests require approved local test credentials and a non-production test database; do not bypass authentication or mutate existing records.
5. Capture real screenshots only from pages actually viewed in the running browser; report any unavailable screenshot flow honestly.
6. Verify existing admin and regression behavior without changing user data.

## 11. Acceptance Criteria

- Catalog product cards contain no quantity selector; cart quantity controls remain.
- Product details display the actual product and seller offer and close by button, Escape, and backdrop.
- No client-side hard-coded vendor ID is used to add a catalog product to cart.
- An unauthenticated caller cannot read or modify another farmer's cart/orders or another vendor's inventory/orders.
- Cart quantity is positive and cannot exceed active vendor stock.
- Checkout accepts only COD, validates delivery data, derives rows/prices from the signed-in farmer's persisted cart, saves orders and reserves stock atomically, and clears the cart on success.
- Duplicate or invalid vendor transitions do not change inventory or status.
- Existing admin pages, data records, tables, and route contracts remain in place.
- README and plan distinguish implemented behavior, test results, and remaining limitations.

## 12. Implementation Sequence

1. Record existing worktree changes and verify local read-only behavior.
2. Add this plan and map current controller/service/entity/page behavior.
3. Implement server-side identity and owner checks for relevant farmer/vendor operations.
4. Expose active seller offers and remove the hard-coded vendor assignment from catalog interactions.
5. Fix cart offer/stock validation and render accurate seller details.
6. Implement transactional checkout and valid vendor order lifecycle handling.
7. Update catalog, cart, checkout, and status UI without removing admin or existing pages.
8. Add focused tests and run safe build/API/browser regression checks.
9. Update README with verified project facts, executed tests, and screenshot availability.
10. Report all incomplete tests caused by missing test credentials or an isolated database.

## 13. Risks and Backward Compatibility

- The working tree was already modified before this task began, including Java 25 configuration and catalog/cart/controller edits. Those changes must be preserved and integrated.
- Java 25 is configured, but the system `java` command currently reports Java 21; an already-running application is using Java 21 with a Maven compiler release override. Do not restart or stop that existing process.
- The database contains live data and the local app is currently connected to MySQL. Do not run checkout, status changes, cleanup, migrations, or stock updates against it during QA.
- Existing legacy orders may have no vendor assignment and may use older status values. Keep them readable and avoid retroactive data mutation.
- The existing authentication scheme relies on browser `localStorage`; adding server sessions requires preserving current login response contracts and same-origin behavior.
- Existing screenshots are present under `docs/`, but their capture environment/date cannot be verified from the repository alone.
- The local AppCAT assessment could not produce a verified report because the AppCAT wrapper failed to restore the assessment runtime; it is not evidence that the application is free of modernization findings.

## 14. Execution Status

### Implemented

- Product cards no longer render quantity steppers; product details and seller offers use active vendor inventory.
- Cart reads and mutations use the authenticated farmer identity, seller-specific stock, and seller pricing.
- Checkout uses the persisted cart, validates COD and delivery details, records customer contact information on each order, reserves seller stock transactionally, and deletes cart rows only after successful order creation.
- Vendor order actions are scoped to the signed-in seller, validate order state, and restore reserved inventory on rejection or cancellation before dispatch.
- Farmer, vendor, and admin login flows establish server-side sessions; relevant farmer and vendor operations enforce role and owner checks.
- Maven explicitly enables Java annotation processing so Lombok-generated code compiles with the configured Java 25 toolchain.

### Verification completed

- Java 25 compilation succeeded in an isolated copy of the Maven project.
- Maven tests passed against an in-memory H2 database: 4 tests, 0 failures, 0 errors. The new focused service tests cover server-priced persisted-cart checkout, stock rejection, and unsupported payment methods.
- `node --check` passed for the edited catalog and cart scripts before the cart escape-helper correction; rerun it after the final edits.
- The live local application was not responding on port 8080 during final verification. No live database writes were attempted.

### Remaining limitations

- The AppCAT assessment attempt failed during runtime restoration; its output is not a completed assessment.
- Farmer/vendor end-to-end testing and current-version screenshots could not be completed because the local application was unavailable and no safe test credentials/database were provided. Existing screenshot assets predate this change and should not be presented as evidence of the current UI.
- Full role authorization is still implemented at selected controller routes while the Spring Security filter chain permits all requests; unrelated endpoints require a separate security review.
- Live MySQL compatibility, server startup, browser workflows, and admin regression behavior remain unverified.
