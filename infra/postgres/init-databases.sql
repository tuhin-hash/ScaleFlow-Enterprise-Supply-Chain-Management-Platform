-- Initializes isolated databases for each stateful ScaleFlow microservice
-- Executed automatically on first PostgreSQL container boot

CREATE DATABASE scaleflow_auth;
CREATE DATABASE scaleflow_inventory;
CREATE DATABASE scaleflow_orders;
CREATE DATABASE scaleflow_payments;
CREATE DATABASE scaleflow_suppliers;
CREATE DATABASE scaleflow_shipments;
CREATE DATABASE scaleflow_notifications;
