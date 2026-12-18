CREATE TABLE shipments (
    id UUID PRIMARY KEY,
    shipment_number VARCHAR(64) NOT NULL UNIQUE,
    order_id UUID,
    customer_id UUID,
    purchase_order_id UUID,
    shipment_type VARCHAR(32) NOT NULL CHECK (shipment_type IN ('CUSTOMER_ORDER', 'SUPPLIER_INBOUND')),
    origin_address VARCHAR(300) NOT NULL,
    destination_address VARCHAR(300) NOT NULL,
    carrier_name VARCHAR(120) NOT NULL,
    tracking_number VARCHAR(128) NOT NULL UNIQUE,
    status VARCHAR(32) NOT NULL CHECK (status IN (
        'CREATED', 'READY_FOR_PICKUP', 'PICKED_UP', 'IN_TRANSIT',
        'OUT_FOR_DELIVERY', 'DELIVERED', 'FAILED_DELIVERY', 'RETURNED', 'CANCELLED'
    )),
    estimated_delivery_date DATE,
    actual_delivery_date DATE,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT chk_shipment_source CHECK (
        (shipment_type = 'CUSTOMER_ORDER' AND order_id IS NOT NULL) OR
        (shipment_type = 'SUPPLIER_INBOUND' AND purchase_order_id IS NOT NULL)
    )
);

CREATE INDEX idx_shipments_order ON shipments (order_id);
CREATE INDEX idx_shipments_po ON shipments (purchase_order_id);
CREATE INDEX idx_shipments_status ON shipments (status);

CREATE TABLE shipment_tracking_events (
    id UUID PRIMARY KEY,
    shipment_id UUID NOT NULL REFERENCES shipments(id) ON DELETE CASCADE,
    previous_status VARCHAR(32),
    new_status VARCHAR(32) NOT NULL,
    location VARCHAR(200),
    description VARCHAR(500) NOT NULL,
    event_timestamp TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_tracking_shipment ON shipment_tracking_events (shipment_id, event_timestamp ASC);

CREATE TABLE shipment_receipt_records (
    id UUID PRIMARY KEY,
    shipment_id UUID NOT NULL REFERENCES shipments(id) ON DELETE CASCADE,
    purchase_order_id UUID NOT NULL,
    warehouse_id UUID NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    status VARCHAR(32) NOT NULL CHECK (status IN ('PENDING_INVENTORY', 'COMPLETED', 'FAILED')),
    failure_reason VARCHAR(500),
    items_summary VARCHAR(1000) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_shipment_receipt_idem UNIQUE (shipment_id, idempotency_key)
);

CREATE INDEX idx_receipt_shipment ON shipment_receipt_records (shipment_id);
