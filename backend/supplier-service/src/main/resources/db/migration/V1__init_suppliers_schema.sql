CREATE TABLE suppliers (
    id UUID PRIMARY KEY,
    supplier_code VARCHAR(64) NOT NULL UNIQUE,
    company_name VARCHAR(200) NOT NULL,
    contact_person VARCHAR(150) NOT NULL,
    email VARCHAR(255) NOT NULL,
    phone VARCHAR(40) NOT NULL,
    address VARCHAR(300) NOT NULL,
    city VARCHAR(100) NOT NULL,
    state VARCHAR(100),
    country VARCHAR(100) NOT NULL,
    postal_code VARCHAR(30),
    status VARCHAR(32) NOT NULL CHECK (status IN ('ACTIVE', 'INACTIVE', 'SUSPENDED')),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_suppliers_company_city_status ON suppliers (company_name, city, status);

CREATE TABLE supplier_products (
    id UUID PRIMARY KEY,
    supplier_id UUID NOT NULL REFERENCES suppliers(id) ON DELETE CASCADE,
    product_id UUID NOT NULL,
    supplier_sku VARCHAR(64) NOT NULL,
    unit_cost NUMERIC(12, 2) NOT NULL CHECK (unit_cost >= 0),
    minimum_order_quantity INT NOT NULL CHECK (minimum_order_quantity > 0),
    lead_time_days INT NOT NULL CHECK (lead_time_days >= 0),
    availability_status VARCHAR(32) NOT NULL CHECK (availability_status IN ('AVAILABLE', 'OUT_OF_STOCK', 'DISCONTINUED')),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_supplier_product UNIQUE (supplier_id, product_id)
);

CREATE INDEX idx_supplier_products_product ON supplier_products (product_id);

CREATE TABLE purchase_orders (
    id UUID PRIMARY KEY,
    purchase_order_number VARCHAR(64) NOT NULL UNIQUE,
    supplier_id UUID NOT NULL REFERENCES suppliers(id),
    status VARCHAR(32) NOT NULL CHECK (status IN (
        'DRAFT', 'SUBMITTED', 'ACKNOWLEDGED', 'PARTIALLY_RECEIVED', 'RECEIVED', 'CANCELLED'
    )),
    order_date DATE NOT NULL,
    expected_delivery_date DATE,
    subtotal NUMERIC(12, 2) NOT NULL CHECK (subtotal >= 0),
    total_amount NUMERIC(12, 2) NOT NULL CHECK (total_amount >= 0),
    currency VARCHAR(3) NOT NULL DEFAULT 'USD',
    notes VARCHAR(1000),
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_po_supplier_status ON purchase_orders (supplier_id, status);

CREATE TABLE purchase_order_items (
    id UUID PRIMARY KEY,
    purchase_order_id UUID NOT NULL REFERENCES purchase_orders(id) ON DELETE CASCADE,
    product_id UUID NOT NULL,
    supplier_product_id UUID NOT NULL REFERENCES supplier_products(id),
    product_name_snapshot VARCHAR(200) NOT NULL,
    supplier_sku_snapshot VARCHAR(64) NOT NULL,
    unit_cost_snapshot NUMERIC(12, 2) NOT NULL CHECK (unit_cost_snapshot >= 0),
    quantity_ordered INT NOT NULL CHECK (quantity_ordered > 0),
    quantity_received INT NOT NULL DEFAULT 0 CHECK (quantity_received >= 0),
    line_total NUMERIC(12, 2) NOT NULL CHECK (line_total >= 0)
);

CREATE INDEX idx_po_items_po ON purchase_order_items (purchase_order_id);

CREATE TABLE purchase_order_status_history (
    id UUID PRIMARY KEY,
    purchase_order_id UUID NOT NULL REFERENCES purchase_orders(id) ON DELETE CASCADE,
    previous_status VARCHAR(32),
    new_status VARCHAR(32) NOT NULL,
    reason VARCHAR(500),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_po_history_po ON purchase_order_status_history (purchase_order_id, created_at ASC);
