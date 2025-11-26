# Inventory & Order Management System

E-commerce backend for managing products, inventory, and orders with proper transaction handling and concurrency control.

## Features

### Core Features
- Product CRUD with stock management
- Order placement with automatic inventory deduction
- Stock validation before order placement
- Order lifecycle tracking (Created => Paid => Shipped => Completed)
- Optimistic locking for concurrent updates
- Pessimistic locking for critical stock operations
- Sales and inventory reports

### Technical Stack
- Spring Boot 4.0.0 with Java 21
- MySQL 8+
- Spring Data JPA (Hibernate)
- Maven
- Jakarta Bean Validation

## Architecture

Layered architecture with clean separation:
```
Controller => Service => Repository => Database
```


## Data Model

**Product**: id, name, price, stockQuantity, description, active, timestamps, version

**Order**: id, orderNumber, status, totalAmount, notes, timestamps, version

**OrderItem**: id, orderId, productId, quantity, unitPrice, subtotal, timestamps, version

Order states: `CREATED => PAID => SHIPPED => COMPLETED` (can cancel from CREATED/PAID only)

## Concurrency Control

**Optimistic locking** via `@Version` field on all entities - prevents lost updates when multiple users edit same data

**Pessimistic locking** via `@Lock(PESSIMISTIC_WRITE)` for stock deduction - prevents overselling during concurrent orders

**SERIALIZABLE transaction isolation** for order creation - ensures no phantom reads or race conditions

## Setup

### Prerequisites
- Java 21
- MySQL 8+
- Maven 3.8+

### Database Setup

```sql
CREATE DATABASE inventory_db;
```

### Configuration

Edit `src/main/resources/application.properties`:
```properties
spring.datasource.url=jdbc:mysql://localhost:3306/inventory_db
spring.datasource.username=root
spring.datasource.password=your_password
server.port=8085
```

### Running

Using Maven wrapper:
```bash
# Windows
mvnw.cmd spring-boot:run

# Linux/Mac
./mvnw spring-boot:run
```

Or build JAR:
```bash
mvn clean package
java -jar target/inventory-0.0.1-SNAPSHOT.jar
```

## API Examples

### Products

Create product:
```bash
POST http://localhost:8085/api/products
Content-Type: application/json

{
  "name": "MacBook Pro M3",
  "price": 1999.99,
  "stockQuantity": 50,
  "description": "Latest MacBook Pro"
}
```

Get all products:
```bash
GET http://localhost:8085/api/products
```

Update stock:
```bash
PATCH http://localhost:8085/api/products/1/stock?quantity=100
```

Delete (soft delete):
```bash
DELETE http://localhost:8085/api/products/1
```

### Orders

Create order:
```bash
POST http://localhost:8085/api/orders
Content-Type: application/json

{
  "items": [
    {"productId": 1, "quantity": 2},
    {"productId": 2, "quantity": 1}
  ],
  "notes": "Gift wrapping required"
}
```

Get order:
```bash
GET http://localhost:8085/api/orders/1
```

Update status:
```bash
PATCH http://localhost:8085/api/orders/1/status?status=PAID
```

Cancel order (restores stock):
```bash
DELETE http://localhost:8085/api/orders/1
```

### Reports

Sales report:
```bash
GET http://localhost:8085/api/reports/sales?start=2024-11-01T00:00:00&end=2024-11-30T23:59:59
```

Inventory report:
```bash
GET http://localhost:8085/api/reports/inventory?lowStockThreshold=20
```

## Error Handling

Global exception handler returns consistent error responses:

```json
{
  "timestamp": "2024-11-25T12:00:00",
  "status": 404,
  "error": "Not Found",
  "message": "Product not found with ID: 999",
  "path": "/api/products/999"
}
```

HTTP status codes:
- `200 OK` - Successful GET/PUT/PATCH
- `201 Created` - Successful POST
- `204 No Content` - Successful DELETE
- `400 Bad Request` - Validation errors
- `404 Not Found` - Resource not found
- `409 Conflict` - Optimistic lock exception
- `500 Internal Server Error` - Unexpected errors

## AI Disclosure

I took AI assistance for below parts of this project:
- API documentation
- Exception handling patterns
- Code generation for response DTOs
