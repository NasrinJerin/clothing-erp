# LoomTrack Clothing ERP

A full-stack **Retail & Wholesale Clothing ERP** web application built with **Java 21**, **Spring Boot 4.2.0**, **Spring Security (Role-Based Access Control)**, **Spring Data JPA**, and **MySQL** (with Docker Compose + an embedded H2 profile for instant zero-setup runs).

## Key Features

- **Role-Based Authentication & Authorization** (`ADMIN`, `MANAGER`, `STAFF`) via Spring Security (Session + HTTP Basic for REST clients).
- **Executive Dashboard:** Live sales revenue, Retail vs. Wholesale revenue mix, inventory valuation (cost & retail), total units/SKUs, low-stock alerts, pending POs, and unpaid receivables.
- **Clothing Catalog & Size/Color Variants:** Style codes, categories, fabrics, seasons, and per-SKU size/color variants with separate **Cost**, **Wholesale**, and **Retail** pricing.
- **Inventory & Audit Ledger:** Real-time stock tracking, low-stock filtering, manual stock adjustments, and automatic `StockMovement` audit history (`PURCHASE_IN`, `SALE_OUT`, `ADJUSTMENT`, `RETURN_IN`).
- **Suppliers & Purchase Orders:** Vendor directory, multi-item PO creation, and 1-click **Receive Stock** that atomically increments inventory and records ledger entries.
- **Customers, Sales / POS & Printable Invoices:** Retail & Wholesale customer management, multi-item invoicing with automatic Retail/Wholesale pricing, discount/tax calculation, stock validation & deduction, payment tracking, cancellation with automatic stock restoration, and printable invoices.
- **User Management (`ADMIN`):** Create staff accounts, assign roles, and activate/deactivate users.
- **Public Client Storefront (`/shop` & `/client`):** Customer-facing clothing storefront with live ERP stock availability, Retail & Wholesale pricing modes, size/color selection, shopping bag & checkout (syncs directly with ERP inventory & invoices), and Invoice/Phone Order Tracking.

## Demo Login Accounts

Seeded automatically on first startup (`erp.seed.enabled=true`):

| Role | Username | Password | Permissions |
| --- | --- | --- | --- |
| `ADMIN` | `admin` | `admin123` | Full access including User Management |
| `MANAGER` | `manager` | `manager123` | Catalog, Inventory Adjustments, Suppliers, Purchase Orders, Sales |
| `STAFF` | `staff` | `staff123` | Dashboard, Read Catalog/Inventory, Customers, Create & Manage Sales |

## Running with MySQL (Default)

### Option A: Using Docker Compose (Recommended for MySQL)

```powershell
docker compose up -d
.\mvnw.cmd spring-boot:run
```

### Option B: Local MySQL Server

Ensure MySQL 8+ is running on `localhost:3306` and set your credentials (or use defaults `erp_user` / `erp_password`):

```powershell
$env:DB_URL="jdbc:mysql://localhost:3306/clothing_erp?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC"
$env:DB_USERNAME="root"
$env:DB_PASSWORD="your_mysql_password"
.\mvnw.cmd spring-boot:run
```

## Quick Run Without MySQL (Embedded H2 Profile)

If MySQL is not installed yet, run using the built-in H2 file-based database (MySQL compatibility mode):

```powershell
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=h2"
```

Open `http://localhost:8080` in your browser.

## Build & Test

```powershell
.\mvnw.cmd clean package
```

Run the packaged JAR with MySQL:

```powershell
java -jar target\clothing-erp-0.0.1-SNAPSHOT.jar
```

Or with the embedded H2 profile:

```powershell
java -jar target\clothing-erp-0.0.1-SNAPSHOT.jar --spring.profiles.active=h2
```
