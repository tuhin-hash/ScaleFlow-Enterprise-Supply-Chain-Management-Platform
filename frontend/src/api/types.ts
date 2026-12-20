export interface ApiErrorDetail {
  field?: string;
  issue?: string;
  message?: string;
}

export interface ApiErrorPayload {
  code: string;
  message: string;
  details?: ApiErrorDetail[] | null;
}

export interface ApiResponse<T> {
  success: boolean;
  data: T;
  error: ApiErrorPayload | null;
  timestamp: string;
  correlationId?: string;
  path?: string;
}

export interface PageResponse<T> {
  items: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

// ---------- Auth ----------
export type Role =
  | 'ADMIN'
  | 'PROCUREMENT_OFFICER'
  | 'PROCUREMENT_MANAGER'
  | 'WAREHOUSE_MANAGER'
  | 'SUPPLIER'
  | 'SUPPORT'
  | 'CUSTOMER';

export interface UserProfile {
  id: string;
  email: string;
  fullName: string;
  role: Role;
}

export interface AuthResponse {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  expiresInSeconds: number;
  user: UserProfile;
}

export interface RegisterRequest {
  email: string;
  password: string;
  fullName: string;
  role: Role;
}

export interface LoginRequest {
  email: string;
  password: string;
}

// ---------- Inventory ----------
export type ReservationStatus = 'RESERVED' | 'RELEASED' | 'COMMITTED';

export interface Category {
  id: string;
  code: string;
  name: string;
  description?: string | null;
  createdAt: string;
}

export interface CreateCategoryRequest {
  code: string;
  name: string;
  description?: string;
}

export interface Product {
  id: string;
  sku: string;
  name: string;
  description?: string | null;
  categoryId: string;
  categoryName: string;
  unitPrice: number;
  active: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface CreateProductRequest {
  sku: string;
  name: string;
  description?: string;
  categoryId: string;
  unitPrice: number;
}

export interface UpdateProductRequest {
  name: string;
  description?: string;
  categoryId: string;
  unitPrice: number;
  active: boolean;
}

export interface Warehouse {
  id: string;
  code: string;
  name: string;
  location: string;
  active: boolean;
  createdAt: string;
}

export interface CreateWarehouseRequest {
  code: string;
  name: string;
  location: string;
}

export interface InventoryItem {
  id: string;
  productId: string;
  warehouseId: string;
  availableQty: number;
  reservedQty: number;
  reorderThreshold: number;
  version: number;
  updatedAt: string;
}

export interface ProductInventorySummary {
  productId: string;
  totalAvailable: number;
  totalReserved: number;
  warehouses: InventoryItem[];
}

export interface StockAdjustmentRequest {
  productId: string;
  warehouseId: string;
  delta: number;
  reorderThreshold?: number;
}

export interface ReserveStockRequest {
  orderId: string;
  productId: string;
  warehouseId: string;
  quantity: number;
  ttlMinutes?: number;
}

export interface ReservationResponse {
  id: string;
  orderId: string;
  productId: string;
  warehouseId: string;
  quantity: number;
  status: ReservationStatus;
  expiresAt: string;
  createdAt: string;
}

// ---------- Orders ----------
export type OrderStatus = 'PENDING' | 'PAYMENT_PENDING' | 'CONFIRMED' | 'CANCELLED' | 'FAILED';

export interface OrderItemRequest {
  productId: string;
  warehouseId: string;
  quantity: number;
}

export interface CreateOrderRequest {
  items: OrderItemRequest[];
  currency: string;
  paymentMethod?: PaymentMethod;
  simulationMode?: SimulationMode;
}

export interface OrderItem {
  id: string;
  productId: string;
  warehouseId: string;
  skuSnapshot: string;
  productNameSnapshot: string;
  unitPrice: number;
  quantity: number;
  lineTotal: number;
  reservationId?: string | null;
}

export interface OrderStatusHistory {
  id: string;
  previousStatus: OrderStatus | null;
  newStatus: OrderStatus;
  reason?: string | null;
  createdAt: string;
}

export interface Order {
  id: string;
  orderNumber: string;
  userId: string;
  status: OrderStatus;
  subtotal: number;
  totalAmount: number;
  currency: string;
  idempotencyKey: string;
  failureReason?: string | null;
  compensationRequired: boolean;
  createdAt: string;
  updatedAt: string;
  items: OrderItem[];
  history: OrderStatusHistory[];
}

// ---------- Payments ----------
export type PaymentMethod = 'SIMULATED_CARD' | 'SIMULATED_UPI' | 'SIMULATED_BANK_TRANSFER';
export type SimulationMode = 'SUCCESS' | 'DECLINED' | 'TIMEOUT' | 'FAILURE';
export type PaymentStatus =
  | 'INITIATED'
  | 'PROCESSING'
  | 'SUCCEEDED'
  | 'FAILED'
  | 'REFUNDED'
  | 'PARTIALLY_REFUNDED';
export type TransactionType = 'CHARGE' | 'REFUND';
export type TransactionStatus = 'INITIATED' | 'SUCCEEDED' | 'FAILED';
export type RefundStatus = 'SUCCEEDED' | 'FAILED';

export interface CreatePaymentRequest {
  orderId: string;
  amount: number;
  currency: string;
  paymentMethod: PaymentMethod;
  simulationMode?: SimulationMode;
}

export interface RefundRequest {
  amount: number;
  reason?: string;
  simulationMode?: SimulationMode;
}

export interface Payment {
  id: string;
  paymentReference: string;
  orderId: string;
  userId: string;
  amount: number;
  currency: string;
  status: PaymentStatus;
  paymentMethod: PaymentMethod;
  providerReference?: string | null;
  idempotencyKey: string;
  failureReason?: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface PaymentTransaction {
  id: string;
  paymentId: string;
  transactionType: TransactionType;
  transactionStatus: TransactionStatus;
  amount: number;
  providerResponse?: string | null;
  createdAt: string;
}

export interface RefundResponse {
  id: string;
  paymentId: string;
  refundReference: string;
  amount: number;
  status: RefundStatus;
  idempotencyKey: string;
  reason?: string | null;
  createdAt: string;
}

// ---------- Suppliers & Purchase Orders ----------
export type SupplierStatus = 'ACTIVE' | 'INACTIVE' | 'SUSPENDED';
export type AvailabilityStatus = 'AVAILABLE' | 'OUT_OF_STOCK' | 'DISCONTINUED';
export type PurchaseOrderStatus =
  | 'DRAFT'
  | 'SUBMITTED'
  | 'ACKNOWLEDGED'
  | 'PARTIALLY_RECEIVED'
  | 'RECEIVED'
  | 'CANCELLED';

export interface Supplier {
  id: string;
  supplierCode: string;
  companyName: string;
  contactPerson: string;
  email: string;
  phone: string;
  address: string;
  city: string;
  state?: string | null;
  country: string;
  postalCode?: string | null;
  status: SupplierStatus;
  createdAt: string;
  updatedAt: string;
}

export interface CreateSupplierRequest {
  supplierCode: string;
  companyName: string;
  contactPerson: string;
  email: string;
  phone: string;
  address: string;
  city: string;
  state?: string;
  country: string;
  postalCode?: string;
}

export type UpdateSupplierRequest = Omit<CreateSupplierRequest, 'supplierCode'>;

export interface SupplierProduct {
  id: string;
  supplierId: string;
  productId: string;
  supplierSku: string;
  unitCost: number;
  minimumOrderQuantity: number;
  leadTimeDays: number;
  availabilityStatus: AvailabilityStatus;
  createdAt: string;
}

export interface AddSupplierProductRequest {
  productId: string;
  supplierSku: string;
  unitCost: number;
  minimumOrderQuantity: number;
  leadTimeDays: number;
  availabilityStatus?: AvailabilityStatus;
}

export interface UpdateSupplierProductRequest {
  unitCost: number;
  minimumOrderQuantity: number;
  leadTimeDays: number;
  availabilityStatus: AvailabilityStatus;
}

export interface PurchaseOrderItemInput {
  supplierProductId: string;
  productNameSnapshot: string;
  quantityOrdered: number;
}

export interface CreatePurchaseOrderRequest {
  supplierId: string;
  expectedDeliveryDate?: string;
  currency?: string;
  notes?: string;
  items?: PurchaseOrderItemInput[];
}

export interface PurchaseOrderItem {
  id: string;
  productId: string;
  supplierProductId: string;
  productNameSnapshot: string;
  supplierSkuSnapshot: string;
  unitCostSnapshot: number;
  quantityOrdered: number;
  quantityReceived: number;
  lineTotal: number;
}

export interface PurchaseOrderHistory {
  id: string;
  previousStatus: PurchaseOrderStatus | null;
  newStatus: PurchaseOrderStatus;
  reason?: string | null;
  createdAt: string;
}

export interface PurchaseOrder {
  id: string;
  purchaseOrderNumber: string;
  supplierId: string;
  status: PurchaseOrderStatus;
  orderDate: string;
  expectedDeliveryDate?: string | null;
  subtotal: number;
  totalAmount: number;
  currency: string;
  notes?: string | null;
  createdAt: string;
  updatedAt: string;
  items: PurchaseOrderItem[];
  history: PurchaseOrderHistory[];
}

export interface ReceiveItemsRequest {
  items: { purchaseOrderItemId: string; quantityReceived: number }[];
  notes?: string;
}

// ---------- Shipments ----------
export type ShipmentType = 'CUSTOMER_ORDER' | 'SUPPLIER_INBOUND';
export type ShipmentStatus =
  | 'CREATED'
  | 'READY_FOR_PICKUP'
  | 'PICKED_UP'
  | 'IN_TRANSIT'
  | 'OUT_FOR_DELIVERY'
  | 'DELIVERED'
  | 'FAILED_DELIVERY'
  | 'RETURNED'
  | 'CANCELLED';
export type ReceiptStatus = 'PENDING_INVENTORY' | 'COMPLETED' | 'FAILED';

export interface TrackingEvent {
  id: string;
  previousStatus: ShipmentStatus | null;
  newStatus: ShipmentStatus;
  location?: string | null;
  description: string;
  eventTimestamp: string;
}

export interface Shipment {
  id: string;
  shipmentNumber: string;
  orderId?: string | null;
  customerId?: string | null;
  purchaseOrderId?: string | null;
  shipmentType: ShipmentType;
  originAddress: string;
  destinationAddress: string;
  carrierName: string;
  trackingNumber: string;
  status: ShipmentStatus;
  estimatedDeliveryDate?: string | null;
  actualDeliveryDate?: string | null;
  createdAt: string;
  updatedAt: string;
  trackingHistory: TrackingEvent[];
}

export interface CreateShipmentRequest {
  shipmentType: ShipmentType;
  orderId?: string;
  purchaseOrderId?: string;
  originAddress: string;
  destinationAddress: string;
  carrierName: string;
  trackingNumber: string;
  estimatedDeliveryDate?: string;
}

export interface UpdateCarrierTrackingRequest {
  carrierName: string;
  trackingNumber: string;
  estimatedDeliveryDate?: string;
}

export interface AdvanceStatusRequest {
  newStatus: ShipmentStatus;
  location?: string;
  description: string;
}

export interface InboundDeliveryRequest {
  warehouseId: string;
  items: { purchaseOrderItemId: string; productId: string; quantityReceived: number }[];
  location?: string;
  notes?: string;
}

export interface InboundReceiptResponse {
  receiptId: string;
  shipmentId: string;
  purchaseOrderId: string;
  warehouseId: string;
  receiptStatus: ReceiptStatus;
  failureReason?: string | null;
  shipment: Shipment;
}

// ---------- Notifications ----------
export type NotificationChannel = 'IN_APP' | 'EMAIL';
export type NotificationStatus = 'PENDING' | 'PROCESSING' | 'SENT' | 'FAILED' | 'READ';
export type EmailSimulationMode = 'SUCCESS' | 'FAILURE';

export interface NotificationItem {
  id: string;
  recipientId: string;
  recipientEmail?: string | null;
  notificationType: string;
  channel: NotificationChannel;
  templateId?: string | null;
  title: string;
  message: string;
  status: NotificationStatus;
  referenceType?: string | null;
  referenceId?: string | null;
  idempotencyKey: string;
  retryCount: number;
  maxRetries: number;
  lastError?: string | null;
  createdAt: string;
  sentAt?: string | null;
  readAt?: string | null;
}

export interface NotificationTemplate {
  id: string;
  templateCode: string;
  name: string;
  channel: NotificationChannel;
  subjectTemplate: string;
  bodyTemplate: string;
  active: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface CreateTemplateRequest {
  templateCode: string;
  name: string;
  channel: NotificationChannel;
  subjectTemplate: string;
  bodyTemplate: string;
}

export interface UpdateTemplateRequest {
  name: string;
  channel: NotificationChannel;
  subjectTemplate: string;
  bodyTemplate: string;
}

export interface RenderedTemplateResponse {
  templateCode: string;
  channel: NotificationChannel;
  subject: string;
  body: string;
}

export interface CreateNotificationRequest {
  recipientId: string;
  recipientEmail?: string;
  notificationType: string;
  channel: NotificationChannel;
  templateCode?: string;
  templateVariables?: Record<string, string>;
  title?: string;
  message?: string;
  referenceType?: string;
  referenceId?: string;
  maxRetries?: number;
  simulationMode?: EmailSimulationMode;
}

// Exact backend lifecycle transition maps
export const SHIPMENT_TRANSITIONS: Record<ShipmentStatus, ShipmentStatus[]> = {
  CREATED: ['READY_FOR_PICKUP', 'CANCELLED'],
  READY_FOR_PICKUP: ['PICKED_UP', 'CANCELLED'],
  PICKED_UP: ['IN_TRANSIT', 'FAILED_DELIVERY'],
  IN_TRANSIT: ['OUT_FOR_DELIVERY', 'DELIVERED', 'FAILED_DELIVERY', 'RETURNED'],
  OUT_FOR_DELIVERY: ['DELIVERED', 'FAILED_DELIVERY', 'RETURNED'],
  FAILED_DELIVERY: ['OUT_FOR_DELIVERY', 'RETURNED', 'CANCELLED'],
  DELIVERED: ['RETURNED'],
  RETURNED: [],
  CANCELLED: [],
};

export const PO_TRANSITIONS: Record<PurchaseOrderStatus, PurchaseOrderStatus[]> = {
  DRAFT: ['SUBMITTED', 'CANCELLED'],
  SUBMITTED: ['ACKNOWLEDGED', 'CANCELLED'],
  ACKNOWLEDGED: ['PARTIALLY_RECEIVED', 'RECEIVED', 'CANCELLED'],
  PARTIALLY_RECEIVED: ['PARTIALLY_RECEIVED', 'RECEIVED'],
  RECEIVED: [],
  CANCELLED: [],
};
