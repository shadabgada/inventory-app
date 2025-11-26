# Technical Decisions & Architecture Explanation

This document explains the key technical decisions made in the Inventory & Order Management System.

---

## Table of Contents
1. [Data Consistency](#1-data-consistency)
2. [Concurrency Control](#2-concurrency-control)
3. [Pessimistic Locking](#3-pessimistic-locking)
4. [Transaction Isolation Levels](#4-transaction-isolation-levels)
5. [Soft Deletes](#5-soft-deletes)
6. [Precision & Scale](#6-precision--scale)
7. [Bidirectional vs Unidirectional Relationships](#7-bidirectional-vs-unidirectional-relationships)

---

## 1. Data Consistency

### What is Consistency in This Context?

**Data consistency** ensures that:
- Stock quantities always reflect reality (no overselling)
- Order totals match the sum of order items
- No lost updates due to concurrent modifications
- Referential integrity is maintained (orders reference valid products)

### How We Achieved Consistency

#### A. ACID Transactions
```java
@Transactional(isolation = Isolation.SERIALIZABLE)
public OrderResponse createOrder(OrderRequest request) {
    // All operations succeed together or all fail together
    // Stock deduction + Order creation = Atomic operation
}
```

**Benefits:**
- **Atomicity**: All or nothing (if order fails, stock isn't deducted)
- **Consistency**: Database constraints enforced
- **Isolation**: Transactions don't interfere with each other
- **Durability**: Committed data persists

#### B. Version-Based Optimistic Locking
```java
@Version
private Long version;
```

- Automatically detects concurrent modifications
- Prevents lost updates
- JPA increments version on each update

#### C. Database Constraints
```sql
CHECK (stock_quantity >= 0)
FOREIGN KEY (product_id) REFERENCES products(id)
UNIQUE (order_number)
```

#### D. Application-Level Validation
```java
if (product.getStockQuantity() < quantity) {
    throw new InsufficientStockException();
}
```

### Tradeoffs Made

| ✅ Benefits | ❌ Costs |
|------------|---------|
| No overselling guaranteed | Lower throughput (due to locks) |
| Accurate financial data | More complex code |
| Audit trail preserved | Database size grows (soft deletes) |
| Data integrity maintained | Harder to scale horizontally |
| Reliable reports | Clients must handle retry logic |

**Decision:** We prioritized **correctness over performance** because:
- E-commerce cannot afford inventory errors
- Financial accuracy is critical
- Customer trust depends on reliable order processing

---

## 2. Concurrency Control: Optimistic vs Pessimistic

### Comparison

| Aspect | Optimistic Locking | Pessimistic Locking |
|--------|-------------------|---------------------|
| **When locks** | At commit time | Immediately on read |
| **Mechanism** | Version field check | Database row lock |
| **Concurrency** | High (no blocking) | Low (transactions wait) |
| **Best for** | Low/medium contention | High contention |
| **Failure mode** | Transaction fails, retry needed | Potential deadlocks |
| **Performance** | Fast reads | Slow reads (lock overhead) |
| **SQL** | `UPDATE ... WHERE version = ?` | `SELECT ... FOR UPDATE` |

### Our Hybrid Approach

We use **both strategies** for different use cases:

#### Optimistic Locking (Default)
```java
@Entity
public class Product extends BaseEntity {
    @Version
    private Long version; // Inherited from BaseEntity

    private String name;
    private BigDecimal price;
    // ...
}
```

**Used for:**
- Product name/price updates
- Order status changes
- Low-contention operations

**Why:**
- Most product updates don't conflict (different products)
- Better throughput for typical operations
- Users can easily retry failed updates

#### Pessimistic Locking (Critical Operations)
```java
@Lock(LockModeType.PESSIMISTIC_WRITE)
@Query("SELECT p FROM Product p WHERE p.id = :id")
Optional<Product> findByIdWithLock(@Param("id") Long id);
```

**Used for:**
- Stock deduction during order creation
- Operations that cannot tolerate conflicts

**Why:**
- Cannot afford race conditions on inventory
- Better user experience (guaranteed success or clear failure)
- No retry needed

### Example Scenario

**Without Pessimistic Lock (Race Condition):**
```
Time | User A                      | User B
-----|----------------------------|----------------------------
T1   | Read stock = 5             |
T2   |                            | Read stock = 5
T3   | Validate: 5 >= 3 ✓         |
T4   |                            | Validate: 5 >= 4 ✓
T5   | Deduct: stock = 2          |
T6   |                            | Deduct: stock = 1 ❌ WRONG!
-----|----------------------------|----------------------------
Result: Ordered 7 items from stock of 5 (Oversold by 2!)
```

**With Pessimistic Lock:**
```
Time | User A                      | User B
-----|----------------------------|----------------------------
T1   | SELECT ... FOR UPDATE      |
T2   | Lock acquired ✓             | SELECT ... FOR UPDATE
T3   | Deduct stock: 5 → 2        | ⏸️ Waiting for lock...
T4   | Commit & release lock      | ⏸️ Waiting for lock...
T5   |                            | Lock acquired ✓
T6   |                            | Read stock = 2
T7   |                            | Validate: 2 >= 4 ❌
T8   |                            | InsufficientStockException
-----|----------------------------|----------------------------
Result: User A gets 3 items. User B gets clear error message ✓
```

---

## 3. Pessimistic Locking Deep Dive

### How It Works

```java
@Transactional(isolation = Isolation.SERIALIZABLE)
public OrderResponse createOrder(OrderRequest request) {
    for (OrderItemRequest itemRequest : request.getItems()) {
        // Step 1: Acquire exclusive lock
        Product product = productRepository.findByIdWithLock(itemRequest.getProductId())
                .orElseThrow(() -> new ResourceNotFoundException(...));

        // Step 2: Other transactions wait here

        // Step 3: Validate stock (guaranteed accurate)
        if (product.getStockQuantity() < itemRequest.getQuantity()) {
            throw new InsufficientStockException(...);
        }

        // Step 4: Deduct stock (still locked)
        product.setStockQuantity(product.getStockQuantity() - itemRequest.getQuantity());
        productRepository.save(product);

        // Step 5: Lock released on transaction commit
    }
}
```

### SQL Translation

```sql
-- Pessimistic lock translates to:
SELECT * FROM products WHERE id = ? FOR UPDATE;

-- This:
-- 1. Locks the specific row
-- 2. Other transactions trying to lock same row wait
-- 3. Lock released when transaction commits/rolls back
```

### Lock Modes

| Lock Mode | Behavior |
|-----------|----------|
| `PESSIMISTIC_READ` | Shared lock (others can read, not write) |
| `PESSIMISTIC_WRITE` | Exclusive lock (others can't read or write) |
| `PESSIMISTIC_FORCE_INCREMENT` | Exclusive lock + force version increment |

We use `PESSIMISTIC_WRITE` because we need exclusive access to modify stock.

---

## 4. Transaction Isolation Levels

### The Four Isolation Levels

#### READ_UNCOMMITTED (Level 0)
- **Allows:** Dirty reads, non-repeatable reads, phantom reads
- **Use case:** Analytics where approximate data is acceptable
- **Performance:** ⚡ Fastest

#### READ_COMMITTED (Level 1) - MySQL Default
- **Prevents:** Dirty reads
- **Allows:** Non-repeatable reads, phantom reads
- **Use case:** Most applications
- **Performance:** ⚡⚡ Fast

#### REPEATABLE_READ (Level 2) - InnoDB Default
- **Prevents:** Dirty reads, non-repeatable reads
- **Allows:** Phantom reads
- **Use case:** Report generation
- **Performance:** ⚡⚡⚡ Moderate

#### SERIALIZABLE (Level 3)
- **Prevents:** All anomalies
- **Use case:** Critical financial operations
- **Performance:** ⚡⚡⚡⚡ Slowest but safest

### Why SERIALIZABLE for Order Creation?

**Problem: Phantom Read Scenario**
```
Time | Transaction A                | Transaction B
-----|----------------------------|---------------------------
T1   | SELECT stock WHERE id=1    |
     | → stock = 10               |
T2   |                            | UPDATE stock SET qty=5
T3   |                            | COMMIT
T4   | SELECT stock WHERE id=1    |
     | → stock = 5 (different!)   |
T5   | Deduct 8 items             |
     | → stock = -3 (WRONG!)      |
```

**With SERIALIZABLE:**
- Transaction A sees consistent snapshot (stock=10 throughout)
- OR Transaction B blocks until A completes
- Combined with pessimistic lock = maximum safety

### Our Isolation Strategy

```java
// Critical operations: SERIALIZABLE + Pessimistic Lock
@Transactional(isolation = Isolation.SERIALIZABLE)
public OrderResponse createOrder(OrderRequest request) {
    Product product = productRepository.findByIdWithLock(id);
    // Both protections ensure no race conditions
}

// Read operations: READ_COMMITTED (default)
@Transactional(readOnly = true)
public ProductResponse getProductById(Long id) {
    // Faster, sufficient for reads
}
```

---

## 5. Soft Deletes

### What Are Soft Deletes?

Instead of `DELETE FROM products WHERE id = 123`, we do:
```java
product.setActive(false);
productRepository.save(product);
```

### Why Soft Deletes for Products?

#### 1. Historical Data Integrity
```java
// If we hard-delete a product:
DELETE FROM products WHERE id = 123;

// Existing orders break:
SELECT * FROM order_items WHERE product_id = 123;
// Returns items pointing to non-existent product ❌
```

With soft delete, orders still reference valid products.

#### 2. Audit Trail
```java
// Who deleted what and when?
product.getActive(); // false
product.getUpdatedAt(); // 2024-11-25 14:30:00
product.getUpdatedBy(); // admin@example.com (if we add this field)
```

#### 3. Recovery
```java
// Easy to restore:
product.setActive(true);
productRepository.save(product);
```

#### 4. Analytics & Reports
```sql
-- Sales report still works after product "deletion"
SELECT p.name, SUM(oi.subtotal) as revenue
FROM order_items oi
JOIN products p ON oi.product_id = p.id
WHERE oi.created_at BETWEEN '2024-01-01' AND '2024-12-31'
GROUP BY p.id;
-- Product data still exists!
```

### Implementation

```java
@Entity
public class Product extends BaseEntity {
    @Column(name = "active", nullable = false)
    private Boolean active = true;
}

// Queries filter by active
public interface ProductRepository extends JpaRepository<Product, Long> {
    List<Product> findByActiveTrue();
    Optional<Product> findByIdAndActiveTrue(Long id);
}
```

### Tradeoffs

| ✅ Pros | ❌ Cons |
|--------|--------|
| Data integrity preserved | Queries need `WHERE active = TRUE` |
| Audit trail maintained | Database grows larger |
| Easy recovery | Unique constraints more complex |
| Analytics work | Slightly more complex code |

---

## 6. Precision & Scale in BigDecimal

### Understanding DECIMAL(precision, scale)

```
DECIMAL(12, 2)
        ↑   ↑
        |   └─ Digits after decimal point
        └───── Total digits (before + after)

Example: 9,999,999,999.99
         └─10 digits─┘└─2─┘ = 12 total
```

### Why Different Precisions?

#### Unit Price: DECIMAL(12, 2)
```java
@Column(name = "unit_price", precision = 12, scale = 2)
private BigDecimal unitPrice;
```

**Maximum:** 9,999,999,999.99 (~ 10 billion)

**Reasoning:**
- Individual product prices rarely exceed millions
- Even luxury items stay under billions
- Examples:
  - iPhone: $999.99
  - Car: $500,000.00
  - House: $5,000,000.00

#### Subtotal: DECIMAL(14, 2)
```java
@Column(name = "subtotal", precision = 14, scale = 2)
private BigDecimal subtotal;
```

**Maximum:** 999,999,999,999.99 (~ 1 trillion)

**Reasoning:** `subtotal = unitPrice × quantity`
- If `unitPrice = 9,999,999.99`
- And `quantity = 10,000`
- Then `subtotal = 99,999,999,990.00` (11 digits before decimal)
- Need at least precision=13, we use 14 for safety

#### Total Amount: DECIMAL(14, 2)
```java
@Column(name = "total_amount", precision = 14, scale = 2)
private BigDecimal totalAmount;
```

**Reasoning:** Sum of multiple subtotals
- Large orders with multiple high-value items
- Needs same capacity as subtotals

### Example Calculation

```
Order #12345 with 3 items:

├─ Item 1: $999,999.99 × 1,000 qty  = $999,999,990.00
├─ Item 2: $500,000.00 × 2,000 qty  = $1,000,000,000.00
└─ Item 3: $250,000.00 × 1,500 qty  = $375,000,000.00
                              TOTAL   = $2,374,999,990.00
                                         └─13 digits─┘

Fits in DECIMAL(14, 2) ✓
Would overflow DECIMAL(12, 2) ❌
```

### Why Not Just Use DECIMAL(20, 2) Everywhere?

**Storage Cost:**
- `DECIMAL(12, 2)` = 6 bytes
- `DECIMAL(14, 2)` = 7 bytes
- `DECIMAL(20, 2)` = 10 bytes

**For 1 million products:**
- Using (12,2): 6 MB
- Using (20,2): 10 MB
- Difference: 4 MB × (price + stock_value) = wasted space

**Best Practice:** Use appropriate precision for each field.

---

## 7. Bidirectional vs Unidirectional Relationships

### Bidirectional (Before Refactoring)

```java
@Entity
public class Order {
    @OneToMany(mappedBy = "order")
    private List<OrderItem> orderItems; // Order knows about items
}

@Entity
public class OrderItem {
    @ManyToOne
    private Order order; // Item knows about order
}
```

**Characteristics:**
- Both sides aware of each other
- Navigation works both ways: `order.getOrderItems()` and `item.getOrder()`
- JPA manages synchronization
- Helper methods needed: `addOrderItem()`, `removeOrderItem()`

### Unidirectional (After Refactoring)

```java
@Entity
public class Order {
    // NO orderItems field
}

@Entity
public class OrderItem {
    @ManyToOne
    private Order order; // Item knows about order
}
```

**Characteristics:**
- Only OrderItem knows about Order
- Order doesn't know about items
- Fetch items separately when needed: `orderItemRepository.findByOrderId(orderId)`

### Why Refactor to Unidirectional?

#### 1. Cleaner Entity Design
```java
// Before: Order has too many responsibilities
public class Order {
    private List<OrderItem> orderItems;

    public void addOrderItem(OrderItem item) { ... }
    public void removeOrderItem(OrderItem item) { ... }
    public void calculateTotalAmount() { ... }
}

// After: Order is simple, focused
public class Order {
    private BigDecimal totalAmount; // Just store the total
}
```

#### 2. Reduced Coupling
- Order entity doesn't depend on OrderItem entity
- Changes to OrderItem don't affect Order structure
- Easier to maintain

#### 3. Explicit Data Fetching
```java
// Before: Implicit loading (can cause N+1 queries)
order.getOrderItems(); // When is this loaded?

// After: Explicit fetching (clear intent)
List<OrderItem> items = orderItemRepository.findByOrderId(orderId);
```

#### 4. No Synchronization Issues
```java
// Before: Must keep both sides in sync
order.addOrderItem(item); // Sets both order.items and item.order

// After: No synchronization needed
orderItem.setOrder(order); // Only one side
```

### Refactoring Changes Made

#### 1. Order Entity
```java
// Removed:
@OneToMany(mappedBy = "order")
private List<OrderItem> orderItems;

public void addOrderItem(OrderItem item) { ... }
public void calculateTotalAmount() { ... }
```

#### 2. OrderRepository
```java
// Removed bidirectional fetch queries:
@Query("SELECT o FROM Order o LEFT JOIN FETCH o.orderItems WHERE o.id = :id")
Optional<Order> findByIdWithItems(@Param("id") Long id);
```

#### 3. OrderService
```java
// Before:
Order order = new Order();
order.addOrderItem(item); // Bidirectional helper
order.calculateTotalAmount(); // Uses order.getOrderItems()

// After:
Order order = orderRepository.save(new Order());
List<OrderItem> items = new ArrayList<>();
items.add(new OrderItem(order, product, qty));
orderItemRepository.saveAll(items);
order.setTotalAmount(calculateTotal(items));
```

#### 4. OrderMapper
```java
// Before:
public OrderResponse toResponse(Order order) {
    return OrderResponse.builder()
        .items(order.getOrderItems().stream()...)
        .build();
}

// After:
public OrderResponse toResponse(Order order, List<OrderItem> items) {
    return OrderResponse.builder()
        .items(items.stream()...)
        .build();
}
```

### Tradeoffs

| Aspect | Bidirectional | Unidirectional |
|--------|--------------|----------------|
| **Navigation** | Both ways | One way only |
| **Coupling** | Higher | Lower |
| **Complexity** | More (sync required) | Less |
| **Queries** | Can fetch eagerly | Must fetch separately |
| **Performance** | Fewer queries | More queries (but explicit) |
| **Maintainability** | Harder | Easier |
| **Clarity** | Implicit loading | Explicit loading |

### When to Use Each?

**Use Bidirectional:**
- Always need both sides together
- Performance critical (avoid extra queries)
- Strong parent-child ownership

**Use Unidirectional (Our Choice):**
- Reduce coupling
- Items queried conditionally
- Cleaner domain model
- Explicit data fetching preferred

---

## Summary

### Key Architectural Decisions

1. **Consistency:** ACID transactions + optimistic locking + validation
2. **Concurrency:** Hybrid (optimistic for most, pessimistic for critical)
3. **Isolation:** SERIALIZABLE for order creation, READ_COMMITTED for reads
4. **Deletions:** Soft delete for audit trail and data integrity
5. **Precision:** Appropriate DECIMAL sizes (12,2 for prices, 14,2 for totals)
6. **Relationships:** Unidirectional for cleaner design

### Philosophy

**"Correctness First, Performance Second"**

We prioritize:
- ✅ Data integrity over speed
- ✅ Safety over convenience
- ✅ Explicitness over magic
- ✅ Maintainability over cleverness

This ensures:
- No overselling
- Accurate financial data
- Reliable audit trails
- Easy debugging
- Scalable codebase

---

## References

- [JPA Locking Modes](https://docs.oracle.com/javaee/7/tutorial/persistence-locking.htm)
- [Transaction Isolation Levels](https://dev.mysql.com/doc/refman/8.0/en/innodb-transaction-isolation-levels.html)
- [DECIMAL Precision](https://dev.mysql.com/doc/refman/8.0/en/precision-math-decimal-characteristics.html)
- [JPA Relationships Best Practices](https://vladmihalcea.com/the-best-way-to-map-a-onetoone-relationship-with-jpa-and-hibernate/)
