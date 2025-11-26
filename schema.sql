-- Inventory & Order Management System - Database Schema

-- Create database
CREATE DATABASE IF NOT EXISTS inventory_db;
USE inventory_db;

-- Table: products
-- Stores product information with stock levels and pricing
CREATE TABLE products (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    name VARCHAR(200) NOT NULL,
    price DECIMAL(12, 2) NOT NULL CHECK (price >= 0.01),
    stock_quantity INT NOT NULL DEFAULT 0 CHECK (stock_quantity >= 0),
    description VARCHAR(1000),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    INDEX idx_product_name (name),
    INDEX idx_product_active (active)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Table: orders
-- Stores order information with status tracking
CREATE TABLE orders (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    order_number VARCHAR(50) NOT NULL UNIQUE,
    status VARCHAR(20) NOT NULL,
    total_amount DECIMAL(14, 2) NOT NULL CHECK (total_amount >= 0),
    notes VARCHAR(500),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    INDEX idx_order_number (order_number),
    INDEX idx_order_status (status),
    INDEX idx_order_created_at (created_at),
    CONSTRAINT chk_order_status CHECK (status IN ('CREATED', 'PAID', 'SHIPPED', 'COMPLETED', 'CANCELLED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Table: order_items
-- Stores individual items within each order
CREATE TABLE order_items (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    order_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    quantity INT NOT NULL CHECK (quantity >= 1),
    unit_price DECIMAL(12, 2) NOT NULL CHECK (unit_price >= 0.01),
    subtotal DECIMAL(14, 2) NOT NULL CHECK (subtotal >= 0.01),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    INDEX idx_order_item_order_id (order_id),
    INDEX idx_order_item_product_id (product_id),
    CONSTRAINT fk_order_items_order FOREIGN KEY (order_id) REFERENCES orders(id) ON DELETE CASCADE,
    CONSTRAINT fk_order_items_product FOREIGN KEY (product_id) REFERENCES products(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;


-- Sample Data

-- Insert sample products
INSERT INTO products (name, price, stock_quantity, description, active) VALUES
('Laptop Dell XPS 15', 1299.99, 50, 'High-performance laptop with Intel i7 processor', TRUE),
('iPhone 15 Pro', 999.99, 100, 'Latest iPhone with A17 Pro chip', TRUE),
('Samsung 4K TV 55"', 799.99, 30, '55-inch 4K Smart TV with HDR', TRUE),
('Sony WH-1000XM5', 349.99, 75, 'Premium noise-cancelling headphones', TRUE),
('MacBook Pro M3', 1999.99, 25, 'Latest MacBook Pro with M3 chip', TRUE),
('iPad Air', 599.99, 60, 'iPad Air with M1 chip and 10.9" display', TRUE),
('Logitech MX Master 3', 99.99, 150, 'Advanced wireless mouse', TRUE),
('Mechanical Keyboard', 129.99, 80, 'RGB mechanical keyboard with Cherry MX switches', TRUE),
('Webcam HD 1080p', 79.99, 120, 'Full HD webcam for video conferencing', TRUE),
('USB-C Hub', 49.99, 200, 'Multi-port USB-C hub with HDMI and USB 3.0', TRUE),
('External SSD 1TB', 149.99, 90, 'Portable 1TB external SSD with USB-C', TRUE),
('Wireless Charger', 39.99, 180, 'Fast wireless charger for smartphones', TRUE),
('Gaming Mouse', 69.99, 110, 'High-precision gaming mouse with RGB', TRUE),
('Monitor 27" 4K', 449.99, 40, '27-inch 4K monitor with USB-C', TRUE),
('Bluetooth Speaker', 89.99, 95, 'Portable Bluetooth speaker with 360° sound', TRUE);

-- Insert sample orders
INSERT INTO orders (order_number, status, total_amount, notes) VALUES
('ORD-20241125120001-456', 'COMPLETED', 2399.98, 'First order with laptop and iPhone'),
('ORD-20241125120002-789', 'SHIPPED', 449.98, 'TV order for customer'),
('ORD-20241125120003-123', 'PAID', 549.98, 'Accessories bundle'),
('ORD-20241125120004-321', 'CREATED', 1299.99, 'Single laptop order');

-- Insert order items for first order (COMPLETED)
INSERT INTO order_items (order_id, product_id, quantity, unit_price, subtotal) VALUES
(1, 1, 1, 1299.99, 1299.99),  -- Laptop
(1, 2, 1, 999.99, 999.99);     -- iPhone

-- Insert order items for second order (SHIPPED)
INSERT INTO order_items (order_id, product_id, quantity, unit_price, subtotal) VALUES
(2, 3, 1, 799.99, 799.99);     -- Samsung TV

-- Insert order items for third order (PAID)
INSERT INTO order_items (order_id, product_id, quantity, unit_price, subtotal) VALUES
(3, 4, 1, 349.99, 349.99),     -- Headphones
(3, 7, 2, 99.99, 199.99);      -- Mouse x2

-- Insert order items for fourth order (CREATED)
INSERT INTO order_items (order_id, product_id, quantity, unit_price, subtotal) VALUES
(4, 1, 1, 1299.99, 1299.99);   -- Laptop

-- Update order totals to match order items
UPDATE orders SET total_amount = 2299.98 WHERE id = 1;
UPDATE orders SET total_amount = 799.99 WHERE id = 2;
UPDATE orders SET total_amount = 549.98 WHERE id = 3;
UPDATE orders SET total_amount = 1299.99 WHERE id = 4;

-- Useful Queries

-- Get all products with low stock (threshold: 50)
-- SELECT * FROM products WHERE stock_quantity < 50 AND active = TRUE;

-- Get total sales by product
-- SELECT p.name, SUM(oi.quantity) as total_quantity_sold, SUM(oi.subtotal) as total_revenue
-- FROM order_items oi
-- JOIN products p ON oi.product_id = p.id
-- GROUP BY p.id, p.name
-- ORDER BY total_revenue DESC;

-- Get orders by status
-- SELECT * FROM orders WHERE status = 'COMPLETED';

-- Get order details with items
-- SELECT o.order_number, o.status, o.total_amount, p.name, oi.quantity, oi.unit_price, oi.subtotal
-- FROM orders o
-- JOIN order_items oi ON o.id = oi.order_id
-- JOIN products p ON oi.product_id = p.id
-- WHERE o.id = 1;

-- Get total inventory value
-- SELECT SUM(price * stock_quantity) as total_inventory_value FROM products WHERE active = TRUE;
