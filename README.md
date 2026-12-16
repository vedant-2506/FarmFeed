# FarmFeed

**A full-stack agricultural marketplace that connects farmers with fertilizer vendors, from product discovery through vendor-managed order fulfilment.**

**Category:** Full-stack web application · **Stack:** Java 25, Spring Boot 3.5.16, MySQL, HTML/CSS/JavaScript, React 18 (CDN), Bootstrap 5.3.8<br>
**Repository:** [vedant-2506/FarmFeed](https://github.com/vedant-2506/FarmFeed) ·

FarmFeed gives farmers one place to browse agricultural products and seller-specific offers, manage a cart, and place Cash on Delivery (COD) orders. Vendors manage their own inventory and process assigned orders. Administrators have separate user and platform-management workflows.


## At a glance

- **For farmers:** browse products and vendor offers, manage a persistent cart, place COD orders, and review order status.
- **For vendors:** set offer prices and stock, and accept, reject, ship, or mark assigned orders as delivered.
- **For administrators:** review users and vendors, manage vendor approval and user status, and view platform statistics and notifications.
- **Engineering focus:** Spring MVC APIs, service-layer business logic, JPA/JDBC persistence, seller-specific inventory, and transactional checkout.

## The problem and the solution

Farmers buying through local suppliers may have to contact vendors individually to compare prices or confirm availability. Vendors, in turn, need a practical way to maintain product stock and handle incoming orders. Keeping product information, seller offers, and order progress in separate channels can make purchasing and fulfilment harder to coordinate.

FarmFeed brings these activities into one web application. Farmers can browse a product catalogue and compare active vendor offers; vendors can maintain their own prices and quantities and act on orders assigned to them. The application records carts and orders in the database, so order details and status can be retrieved through the application.

The project is intended to improve access to product and offer information and to organize inventory and order workflows. No measured business or farmer outcomes are claimed.

## Features

### Farmer

- Register and sign in using a phone number and password.
- Browse the product catalogue, search products, and view product details and seller offers.
- Add a selected product/vendor offer to a database-backed cart; adjust or remove cart items.
- Submit delivery details and place a COD order from the persisted cart.
- View orders and their current status.

### Vendor

- Register and sign in as a vendor.
- Add products to vendor inventory with a vendor-specific price and quantity; update or remove offers.
- Review assigned orders and accept or reject them.
- Ship an order and mark it delivered.

### Administrator

- Register the first administrator and sign in.
- View farmer and vendor records, approve or reject vendors, and suspend users.
- View platform statistics, notifications, and vendor inventory.

These features are present in the controller, service, and page implementations. Browser-level completion of each flow has not been verified in this environment.

## How an order works

1. A farmer registers or signs in; a successful login establishes a server-side session.
2. The farmer browses products and chooses an active offer from a specific vendor.
3. The selected product, vendor, and quantity are saved to the farmer's cart.
4. At checkout, the server reads the persisted cart, validates the delivery details and COD payment method, and checks the selected seller offer and available stock.
5. The application creates an order for each cart line, calculates its price from the vendor's current offer, reserves the offer's stock, and clears the cart within a transaction.
6. The assigned vendor can accept or reject the order, then ship it or mark it delivered.
7. The farmer can retrieve their orders and see their status.

```mermaid
flowchart TD
    A[Farmer signs in] --> B[Browse products ]
    B --> C[Set quantity]
    C --> D[Persist item in cart]
    D --> E[Submit delivery details and COD checkout]
    E --> F{Offer active and stock available?}
    F -- No --> G[Return checkout validation error]
    F -- Yes --> H[Create seller-assigned order and reserve stock]
    H --> I[Clear persisted cart]
    I --> J[Vendor reviews order]
    J --> K{Vendor decision}
    K -- Reject --> L[Reject order]
    K -- Accept --> M[Accept and ship order]
    M --> N[Mark delivered]
    N --> O[Farmer checks order status]

```

## Technology stack

| Technology | Purpose in FarmFeed |
|---|---|
| Java 25 | Backend language and configured compilation target. |
| Spring Boot 3.5.16 | Application runtime and configuration. |
| Spring MVC / Web | Serves REST endpoints and static web resources. |
| Spring Data JPA | Repository-based persistence for application entities. |
| Spring JDBC | Direct SQL access for selected operations, including product queries and database checks. |
| Spring Security | Provides password-encoding support and the configured security filter chain. |
| MySQL Connector/J 8.2.0 | Connects the application to MySQL. |
| MySQL | Relational persistence configured by the application. |
| HTML, CSS, JavaScript | Main browser interface, scripts, and styles served from the Spring Boot static resources. |
| React 18 | Loaded from a CDN for the home/catalog interface; this is not a separate React build project. |
| Bootstrap 5.3.8 and Bootstrap Icons | UI styling and icons, loaded from CDNs on the pages that use them. |
| Maven Wrapper | Project build and dependency management without requiring a separately installed Maven version. |
| H2 | Available as a runtime dependency and can be selected as an isolated datasource for local test runs. |

## Architecture

FarmFeed is a single Spring Boot application. It serves the static browser interface and JSON APIs; it is not implemented as a microservices system.

```mermaid
flowchart LR
    browser[Browser]
    pages[Static HTML, CSS, JavaScript<br/>React 18 loaded by the home page]
    controllers[Spring MVC REST controllers]
    services[Service layer]
    jpa[Spring Data JPA repositories]
    jdbc[JdbcTemplate<br/>selected SQL operations]
    mysql[(MySQL database)]

    browser --> pages
    pages -- HTTP / JSON --> controllers
    controllers --> services
    services --> jpa
    services --> jdbc
    jpa --> mysql
    jdbc --> mysql
```

Relevant source locations:

- [`farmFeed/src/main/resources/static/`](./farmFeed/src/main/resources/static/) — browser pages, scripts, styles, and static assets.
- [`farmFeed/src/main/java/com/example/farmFeed/controller/`](./farmFeed/src/main/java/com/example/farmFeed/controller/) — HTTP endpoint mappings.
- [`farmFeed/src/main/java/com/example/farmFeed/service/`](./farmFeed/src/main/java/com/example/farmFeed/service/) — application workflows and business rules.
- [`farmFeed/src/main/java/com/example/farmFeed/repository/`](./farmFeed/src/main/java/com/example/farmFeed/repository/) — data-access interfaces and queries.
- [`farmFeed/src/main/java/com/example/farmFeed/entity/`](./farmFeed/src/main/java/com/example/farmFeed/entity/) — JPA entity definitions.
- [`farmFeed/src/main/java/com/example/farmFeed/config/`](./farmFeed/src/main/java/com/example/farmFeed/config/) — security, session identity, and web configuration.

## Database design

The following entities and table names are defined in the JPA source. Their ID fields are shown as `PK` (primary key). The entity classes use scalar ID properties for related records; they do not declare JPA `@ManyToOne` or `@OneToMany` relationships. The arrows in the diagram therefore describe logical ID links used by the application, not a claim that every link is enforced by a database foreign-key constraint.

| Entity / table | Primary key | Selected fields |
|---|---|---|
| `Farmer` / `farmer` | `farmer_id` | `full_name`, `phone`, `email`, `password`, address fields, `is_active` |
| `Vendor` / `shopkeeper` | `shop_id` | `owner_name`, `shop_name`, `licence_number`, `email`, `password`, `is_approved`, `is_active` |
| `Admin` / `admins` | `admin_id` | `username`, `email`, `password`, `full_name`, `role`, `is_active` |
| `Product` / `products` | `product_id` | `name`, `category`, `subcategory`, `price`, `description`, `stock_quantity`, rating fields |
| `VendorInventory` / `vendor_inventory` | `inventory_id` | `vendor_id`, `fertilizer_id`, `vendor_price`, `quantity_in_stock`, `is_active` |
| `Cart` / `cart_items` | `cart_id` | `farmer_id`, `product_id`, `vendor_id`, `quantity` |
| `Order` / `orders` | `order_id` | `farmer_id`, nullable `vendor_id`, `product_id`, `quantity`, `total_price`, `status`, payment and delivery fields |
| `Rating` / `ratings` | `rating_id` | `product_id`, `farmer_id`, `vendor_id`, `rating`, `review` |
| `Notification` / `notifications` | `notification_id` | `admin_id`, type and message fields, related order/product/vendor IDs, `is_read` |

`vendor_inventory` is the authoritative seller offer used by the shopping workflow. It stores the vendor-specific price, quantity, and active state, with a unique constraint on `(vendor_id, fertilizer_id)`. In the current application logic, `fertilizer_id` identifies a product (`products.product_id`). A cart line also keeps its vendor ID so checkout can validate the same seller offer selected by the farmer.

```mermaid
erDiagram
    FARMER ||--o{ CART_ITEMS : owns
    PRODUCT ||--o{ CART_ITEMS : selected
    VENDOR ||--o{ CART_ITEMS : offered_by
    VENDOR ||--o{ VENDOR_INVENTORY : manages
    PRODUCT ||--o{ VENDOR_INVENTORY : offered_as
    FARMER ||--o{ ORDERS : places
    VENDOR o|--o{ ORDERS : fulfils
    PRODUCT ||--o{ ORDERS : ordered
    FARMER ||--o{ RATINGS : writes
    VENDOR ||--o{ RATINGS : receives
    PRODUCT ||--o{ RATINGS : receives
    ADMIN ||--o{ NOTIFICATIONS : receives

    FARMER {
        bigint farmer_id PK
        string full_name
        string phone
        string email
    }
    VENDOR {
        bigint shop_id PK
        string shop_name
        string email
        boolean is_approved
    }
    ADMIN {
        bigint admin_id PK
        string username
        string email
    }
    PRODUCT {
        bigint product_id PK
        string name
        string category
        double price
    }
    VENDOR_INVENTORY {
        bigint inventory_id PK
        bigint vendor_id
        bigint fertilizer_id
        double vendor_price
        int quantity_in_stock
        boolean is_active
    }
    CART_ITEMS {
        bigint cart_id PK
        bigint farmer_id
        bigint product_id
        bigint vendor_id
        int quantity
    }
    ORDERS {
        bigint order_id PK
        bigint farmer_id
        bigint vendor_id
        bigint product_id
        string status
        double total_price
    }
    RATINGS {
        bigint rating_id PK
        bigint farmer_id
        bigint vendor_id
        bigint product_id
        int rating
    }
    NOTIFICATIONS {
        bigint notification_id PK
        bigint admin_id
        bigint related_order_id
        bigint related_product_id
        bigint related_vendor_id
    }
```

## REST API overview

The API is implemented by Spring MVC controllers under `/api`. This table lists representative mappings found in the controller source; it is not an exhaustive API specification.

| Module | Method | Endpoint | Purpose |
|---|---|---|---|
| Farmer authentication | `POST` | `/api/farmer/SignUp` | Register a farmer. |
| Farmer authentication | `POST` | `/api/farmer/Login` | Authenticate a farmer and establish a session. |
| Vendor authentication | `POST` | `/api/shopkeeper/register` | Register a vendor. |
| Vendor authentication | `POST` | `/api/shopkeeper/login` | Authenticate a vendor and establish a session. |
| Session | `POST` | `/api/auth/logout` | Invalidate the current session. |
| Product catalogue | `GET` | `/api/products/catalog` | Retrieve catalogue entries with vendor offers. |
| Products | `GET` | `/api/products/{id}` | Retrieve a product by ID. |
| Cart | `POST` | `/api/cart/add` | Add a product/vendor offer to the signed-in farmer's cart. |
| Cart | `PUT` | `/api/cart/{cartId}/quantity` | Change a cart line quantity. |
| Cart | `DELETE` | `/api/cart/{cartId}` | Remove a cart line. |
| Checkout | `POST` | `/api/orders/place` | Create orders from the signed-in farmer's persisted cart. |
| Farmer orders | `GET` | `/api/orders/farmer/{farmerId}` | Retrieve orders for a farmer. |
| Vendor inventory | `GET` | `/api/vendor-inventory/{vendorId}` | Retrieve a vendor's inventory. |
| Vendor inventory | `POST` | `/api/vendor-inventory/add` | Add an offer to vendor inventory. |
| Vendor inventory | `PUT` | `/api/vendor-inventory/update` | Update offer price or quantity. |
| Vendor order action | `POST` | `/api/orders/{id}/accept` | Accept an assigned order. |
| Vendor order action | `POST` | `/api/orders/{id}/reject` | Reject an assigned order. |
| Vendor order action | `POST` | `/api/orders/{id}/ship` | Mark an order as shipped. |
| Vendor order action | `POST` | `/api/orders/{id}/deliver` | Mark an order as delivered. |
| Administration | `GET` | `/api/admin/statistics` | Retrieve platform statistics. |
| Administration | `PUT` | `/api/admin/vendor/{vendorId}/approve` | Approve a vendor. |
| Administration | `DELETE` | `/api/admin/vendor/{vendorId}/reject` | Reject a vendor. |

The checkout controller obtains the farmer identity from the session. Its request includes `fullName`, `phone`, `streetAddress`, `city`, `state`, `postalCode`, and `paymentMethod`. `GET` retrieves data, `POST` submits actions or creates records, `PUT` updates data, and `DELETE` removes data.

## Authentication and security

- Farmer, vendor, and administrator login flows use `HttpSession` to store the authenticated role and user ID. Login replaces an existing session and sets a 30-minute inactivity timeout.
- `BCryptPasswordEncoder` is used when farmer, vendor, and administrator passwords are saved. Login compares the submitted password with the stored BCrypt hash.
- Controllers apply role and owner checks to selected operations, including cart access, vendor inventory, and order actions.
- The Spring Security filter chain currently permits all requests and disables CSRF. Authorization is therefore not globally enforced by the filter chain; route-specific controller checks are not a substitute for a complete application-wide security policy.
- CORS allows all origins, methods, and headers in the current configuration. Some endpoints also declare wildcard CORS.
- Validation is implemented in selected request paths, but should not be assumed to cover every input or endpoint.

These controls are evidence of authentication and some authorization checks, not a claim that FarmFeed is production-secure. Before public use, review authorization coverage, CSRF/session-cookie settings, CORS policy, validation, and deployment secrets.

## Local setup

### Prerequisites

- JDK 25.
- MySQL with permission to create or update the application schema.
- Network access for the Maven Wrapper to download Maven and dependencies on first use.

The frontend is served from the Spring Boot application; it has no separate `npm install` or frontend build step.

### Clone and prepare the database

```bash
git clone https://github.com/vedant-2506/FarmFeed.git
cd FarmFeed
mysql -u root -p -e 'CREATE DATABASE FarmFeed;'
```

Checked-in local SQL scripts such as [`clean_insert.sql`](./clean_insert.sql) and [`full_insert.sql`](./full_insert.sql) use the schema name `FarmFeed`; the application property defaults to lowercase `farmfeed`. Set `DB_NAME=FarmFeed` below to match those scripts. MySQL database-name case behavior can depend on the host configuration, so keep the created schema and configured name consistent.

### Configure the database

The application reads `DB_USER` and `DB_PASSWORD` from the environment. The following prompts for the password without putting it in the command history:

```bash
export DB_HOST=localhost
export DB_PORT=3306
export DB_NAME=FarmFeed
export DB_USER='<your MySQL user>'
read -rsp 'MySQL password: ' DB_PASSWORD
printf '\n'
export DB_PASSWORD
```

Alternatively, provide a complete JDBC URL through `DB_URL`; the username and password are still required. Do not put credentials in the repository.

The application has `spring.jpa.hibernate.ddl-auto=update` and SQL initialization is disabled. Hibernate updates the entity schema during startup; back up any existing database before connecting. Product seeding is enabled by default and adds generated product rows when the `products` table contains fewer than the configured target of 1,000 products.

### Run the application

```bash
cd farmFeed
./mvnw spring-boot:run
```

The configured application port is `8080`; set `PORT` to override it. The home page is served at `http://localhost:8080/Home.html`. The `/` route currently returns a welcome message rather than redirecting to the home page.

### Run tests

Use JDK 25, then run from the `farmFeed/` directory:

```bash
./mvnw test
```

To select an isolated in-memory H2 database for a test run, datasource and Hibernate properties can be overridden on the Maven command line:

```bash
./mvnw \
  -Dspring.datasource.url='jdbc:h2:mem:farmfeedtest;MODE=MySQL;DB_CLOSE_DELAY=-1' \
  -Dspring.datasource.driver-class-name=org.h2.Driver \
  -Dspring.datasource.username=sa \
  -Dspring.datasource.password= \
  -Dspring.jpa.database-platform=org.hibernate.dialect.H2Dialect \
  -Dspring.jpa.hibernate.ddl-auto=create-drop \
  test
```

Do not run tests against a database containing data you need to preserve.

## My Contribution – Vedant Divate

The existing project README records my role as **Full-stack development**. This team project includes the Spring Boot APIs and services, database-backed farmer/cart/order/vendor workflows, and the browser UI served by the application. The repository demonstrates how these pieces are integrated; the available repository evidence does not establish individual authorship for every feature, so this section does not claim sole ownership of the application.

## Engineering decisions and challenges

- **Vendor-specific offers:** `vendor_inventory` stores vendor price, active state, and available stock separately from catalogue product data. Cart lines preserve the chosen vendor so checkout can verify and price the same offer.
- **Server-side checkout:** the service uses the persisted cart rather than trusting client-supplied prices or cart lines. It validates active offers and available quantity, calculates totals from the vendor price, and creates a separate order for each cart line.
- **Transactional stock handling:** checkout is transactional and uses repository methods that lock cart and offer rows for update. Stock is reserved when the order is created; order actions include restoration paths for rejection or eligible cancellation.
- **One application for UI and API:** static resources and JSON endpoints are served by the same Spring Boot application, avoiding a separate frontend build/deployment dependency for local development.
- **Configuration safety:** datasource credentials are supplied through environment variables. Hibernate schema updates are enabled, so schema changes and database backups require care.

These choices are visible in the current source implementation; they are not claims of load testing or production-scale inventory guarantees.

## Limitations and future enhancements

### Current limitations

- The Spring Security filter chain permits all requests and disables CSRF; controller-level access checks are present but need a comprehensive authorization review.
- CORS is permissive (`*`) and should be restricted for a public deployment.
- The test suite is small, and Maven tests, MySQL behavior, and browser workflows were not verified in the current Java 21 environment.
- Hibernate `ddl-auto=update` is enabled rather than a versioned database migration workflow.
- The deployment configuration has not been verified against a live environment.

### Possible next steps

- Complete and test application-wide role-based authorization; tighten CSRF, session-cookie, and CORS configuration.
- Add broader service, integration, and browser end-to-end tests, including MySQL-backed checkout and competing stock updates.
- Introduce versioned database migrations and review startup product-seeding behavior for non-development environments.
- Integrate an online payment provider if required; COD is the only supported checkout method in the current order service.
- Add customer order notifications, vendor reporting, and responsive/mobile usability improvements.



## Learning outcomes

FarmFeed provides practical experience with:

- Structuring a Java backend with Spring Boot controllers, services, repositories, and entities.
- Designing REST endpoints and connecting browser-side JavaScript to JSON APIs.
- Persisting relational application data with Spring Data JPA, MySQL, and selected JDBC operations.
- Modeling authentication sessions and applying role- and owner-based checks in request workflows.
- Implementing e-commerce behavior such as persisted carts, seller-specific pricing, checkout validation, order status changes, and inventory reservation.
- Using transactions and database locks in a multi-step checkout process.
- Configuring builds, runtime properties, and test datasources, and diagnosing Java/toolchain compatibility issues.

## Team and project information

The existing project README identifies the following team roles:

| Team member | Recorded responsibility |
|---|---|
| Vedant Divate | Full-stack development |
| Pankaj Jadhav | Backend development |
| Sanika Mahind | Frontend development |
