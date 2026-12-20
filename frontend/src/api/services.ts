import { API_BASE_URL, http, newIdempotencyKey } from './http';
import type {
  AddSupplierProductRequest,
  AdvanceStatusRequest,
  ApiResponse,
  AuthResponse,
  Category,
  CreateCategoryRequest,
  CreateNotificationRequest,
  CreateOrderRequest,
  CreatePaymentRequest,
  CreateProductRequest,
  CreatePurchaseOrderRequest,
  CreateShipmentRequest,
  CreateSupplierRequest,
  CreateTemplateRequest,
  CreateWarehouseRequest,
  EmailSimulationMode,
  InboundDeliveryRequest,
  InboundReceiptResponse,
  InventoryItem,
  LoginRequest,
  NotificationItem,
  NotificationStatus,
  NotificationTemplate,
  Order,
  OrderStatus,
  PageResponse,
  Payment,
  PaymentTransaction,
  Product,
  ProductInventorySummary,
  PurchaseOrder,
  PurchaseOrderItemInput,
  PurchaseOrderStatus,
  ReceiveItemsRequest,
  RefundRequest,
  RefundResponse,
  RegisterRequest,
  RenderedTemplateResponse,
  ReservationResponse,
  ReserveStockRequest,
  Shipment,
  ShipmentStatus,
  ShipmentType,
  StockAdjustmentRequest,
  Supplier,
  SupplierProduct,
  SupplierStatus,
  UpdateCarrierTrackingRequest,
  UpdateProductRequest,
  UpdateSupplierProductRequest,
  UpdateSupplierRequest,
  UpdateTemplateRequest,
  UserProfile,
  Warehouse,
} from './types';

function unwrap<T>(res: { data: ApiResponse<T> }): T {
  return res.data.data;
}

export const authApi = {
  async register(req: RegisterRequest): Promise<AuthResponse> {
    return unwrap(await http.post<ApiResponse<AuthResponse>>('/api/v1/auth/register', req));
  },
  async login(req: LoginRequest): Promise<AuthResponse> {
    return unwrap(await http.post<ApiResponse<AuthResponse>>('/api/v1/auth/login', req));
  },
  async refresh(refreshToken: string): Promise<AuthResponse> {
    return unwrap(
      await http.post<ApiResponse<AuthResponse>>('/api/v1/auth/refresh', { refreshToken })
    );
  },
  async logout(refreshToken: string | null): Promise<void> {
    await http.post('/api/v1/auth/logout', refreshToken ? { refreshToken } : {});
  },
  async me(): Promise<UserProfile> {
    return unwrap(await http.get<ApiResponse<UserProfile>>('/api/v1/auth/me'));
  },
};

export const categoryApi = {
  async list(): Promise<Category[]> {
    return unwrap(await http.get<ApiResponse<Category[]>>('/api/v1/categories'));
  },
  async create(req: CreateCategoryRequest): Promise<Category> {
    return unwrap(await http.post<ApiResponse<Category>>('/api/v1/categories', req));
  },
};

export interface ProductQueryParams {
  query?: string;
  categoryId?: string;
  active?: boolean;
  minPrice?: number;
  maxPrice?: number;
  page?: number;
  size?: number;
  sortBy?: 'createdAt' | 'updatedAt' | 'name' | 'sku' | 'unitPrice';
  sortDir?: 'asc' | 'desc';
}

export const productApi = {
  async search(params: ProductQueryParams = {}): Promise<PageResponse<Product>> {
    return unwrap(await http.get<ApiResponse<PageResponse<Product>>>('/api/v1/products', { params }));
  },
  async getById(id: string): Promise<Product> {
    return unwrap(await http.get<ApiResponse<Product>>(`/api/v1/products/${id}`));
  },
  async create(req: CreateProductRequest): Promise<Product> {
    return unwrap(await http.post<ApiResponse<Product>>('/api/v1/products', req));
  },
  async update(id: string, req: UpdateProductRequest): Promise<Product> {
    return unwrap(await http.put<ApiResponse<Product>>(`/api/v1/products/${id}`, req));
  },
  async deactivate(id: string): Promise<void> {
    await http.delete(`/api/v1/products/${id}`);
  },
};

export const warehouseApi = {
  async list(): Promise<Warehouse[]> {
    return unwrap(await http.get<ApiResponse<Warehouse[]>>('/api/v1/warehouses'));
  },
  async getById(id: string): Promise<Warehouse> {
    return unwrap(await http.get<ApiResponse<Warehouse>>(`/api/v1/warehouses/${id}`));
  },
  async create(req: CreateWarehouseRequest): Promise<Warehouse> {
    return unwrap(await http.post<ApiResponse<Warehouse>>('/api/v1/warehouses', req));
  },
};

export const inventoryApi = {
  async getSummary(productId: string): Promise<ProductInventorySummary> {
    return unwrap(
      await http.get<ApiResponse<ProductInventorySummary>>(`/api/v1/inventory/${productId}`)
    );
  },
  async adjust(req: StockAdjustmentRequest): Promise<InventoryItem> {
    return unwrap(await http.post<ApiResponse<InventoryItem>>('/api/v1/inventory/adjust', req));
  },
  async reserve(req: ReserveStockRequest): Promise<ReservationResponse> {
    return unwrap(
      await http.post<ApiResponse<ReservationResponse>>('/api/v1/inventory/reservations', req)
    );
  },
  async release(reservationId: string): Promise<ReservationResponse> {
    return unwrap(
      await http.post<ApiResponse<ReservationResponse>>(
        `/api/v1/inventory/reservations/${reservationId}/release`
      )
    );
  },
};

export interface OrderQueryParams {
  status?: OrderStatus;
  fromDate?: string;
  toDate?: string;
  page?: number;
  size?: number;
  sortBy?: 'createdAt' | 'updatedAt' | 'orderNumber' | 'totalAmount' | 'status';
  sortDir?: 'asc' | 'desc';
}

export const orderApi = {
  async list(params: OrderQueryParams = {}): Promise<PageResponse<Order>> {
    return unwrap(await http.get<ApiResponse<PageResponse<Order>>>('/api/v1/orders', { params }));
  },
  async getById(id: string): Promise<Order> {
    return unwrap(await http.get<ApiResponse<Order>>(`/api/v1/orders/${id}`));
  },
  async getByNumber(orderNumber: string): Promise<Order> {
    return unwrap(
      await http.get<ApiResponse<Order>>(`/api/v1/orders/number/${encodeURIComponent(orderNumber)}`)
    );
  },
  async create(req: CreateOrderRequest, idempotencyKey?: string): Promise<Order> {
    return unwrap(
      await http.post<ApiResponse<Order>>('/api/v1/orders', req, {
        headers: { 'Idempotency-Key': idempotencyKey || newIdempotencyKey('ord') },
      })
    );
  },
  async cancel(id: string, reason?: string): Promise<Order> {
    return unwrap(
      await http.post<ApiResponse<Order>>(`/api/v1/orders/${id}/cancel`, {
        reason: reason || undefined,
      })
    );
  },
};

export const paymentApi = {
  async process(req: CreatePaymentRequest, idempotencyKey?: string): Promise<Payment> {
    return unwrap(
      await http.post<ApiResponse<Payment>>('/api/v1/payments', req, {
        headers: { 'Idempotency-Key': idempotencyKey || newIdempotencyKey('pay') },
      })
    );
  },
  async getById(id: string): Promise<Payment> {
    return unwrap(await http.get<ApiResponse<Payment>>(`/api/v1/payments/${id}`));
  },
  async getByOrderId(orderId: string): Promise<Payment> {
    return unwrap(await http.get<ApiResponse<Payment>>(`/api/v1/payments/order/${orderId}`));
  },
  async getTransactions(id: string): Promise<PaymentTransaction[]> {
    return unwrap(
      await http.get<ApiResponse<PaymentTransaction[]>>(`/api/v1/payments/${id}/transactions`)
    );
  },
  async refund(
    id: string,
    req: RefundRequest,
    idempotencyKey?: string
  ): Promise<RefundResponse> {
    return unwrap(
      await http.post<ApiResponse<RefundResponse>>(`/api/v1/payments/${id}/refund`, req, {
        headers: { 'Idempotency-Key': idempotencyKey || newIdempotencyKey('ref') },
      })
    );
  },
};

export interface SupplierQueryParams {
  companyName?: string;
  city?: string;
  status?: SupplierStatus;
  page?: number;
  size?: number;
  sortBy?: 'createdAt' | 'updatedAt' | 'supplierCode' | 'companyName' | 'city' | 'status';
  sortDir?: 'asc' | 'desc';
}

export const supplierApi = {
  async list(params: SupplierQueryParams = {}): Promise<PageResponse<Supplier>> {
    return unwrap(
      await http.get<ApiResponse<PageResponse<Supplier>>>('/api/v1/suppliers', { params })
    );
  },
  async getById(id: string): Promise<Supplier> {
    return unwrap(await http.get<ApiResponse<Supplier>>(`/api/v1/suppliers/${id}`));
  },
  async create(req: CreateSupplierRequest): Promise<Supplier> {
    return unwrap(await http.post<ApiResponse<Supplier>>('/api/v1/suppliers', req));
  },
  async update(id: string, req: UpdateSupplierRequest): Promise<Supplier> {
    return unwrap(await http.put<ApiResponse<Supplier>>(`/api/v1/suppliers/${id}`, req));
  },
  async activate(id: string): Promise<Supplier> {
    return unwrap(await http.post<ApiResponse<Supplier>>(`/api/v1/suppliers/${id}/activate`));
  },
  async deactivate(id: string): Promise<Supplier> {
    return unwrap(await http.post<ApiResponse<Supplier>>(`/api/v1/suppliers/${id}/deactivate`));
  },
  async getCatalogue(supplierId: string): Promise<SupplierProduct[]> {
    return unwrap(
      await http.get<ApiResponse<SupplierProduct[]>>(`/api/v1/suppliers/${supplierId}/products`)
    );
  },
  async addProduct(supplierId: string, req: AddSupplierProductRequest): Promise<SupplierProduct> {
    return unwrap(
      await http.post<ApiResponse<SupplierProduct>>(
        `/api/v1/suppliers/${supplierId}/products`,
        req
      )
    );
  },
  async updateProduct(
    supplierId: string,
    supplierProductId: string,
    req: UpdateSupplierProductRequest
  ): Promise<SupplierProduct> {
    return unwrap(
      await http.put<ApiResponse<SupplierProduct>>(
        `/api/v1/suppliers/${supplierId}/products/${supplierProductId}`,
        req
      )
    );
  },
};

export interface PurchaseOrderQueryParams {
  supplierId?: string;
  status?: PurchaseOrderStatus;
  page?: number;
  size?: number;
  sortBy?: 'createdAt' | 'updatedAt' | 'purchaseOrderNumber' | 'status' | 'orderDate' | 'totalAmount';
  sortDir?: 'asc' | 'desc';
}

export const purchaseOrderApi = {
  async list(params: PurchaseOrderQueryParams = {}): Promise<PageResponse<PurchaseOrder>> {
    return unwrap(
      await http.get<ApiResponse<PageResponse<PurchaseOrder>>>('/api/v1/purchase-orders', {
        params,
      })
    );
  },
  async getById(id: string): Promise<PurchaseOrder> {
    return unwrap(await http.get<ApiResponse<PurchaseOrder>>(`/api/v1/purchase-orders/${id}`));
  },
  async create(req: CreatePurchaseOrderRequest): Promise<PurchaseOrder> {
    return unwrap(await http.post<ApiResponse<PurchaseOrder>>('/api/v1/purchase-orders', req));
  },
  async addItem(id: string, req: PurchaseOrderItemInput): Promise<PurchaseOrder> {
    return unwrap(
      await http.post<ApiResponse<PurchaseOrder>>(`/api/v1/purchase-orders/${id}/items`, req)
    );
  },
  async updateDraftItem(id: string, itemId: string, quantityOrdered: number): Promise<PurchaseOrder> {
    return unwrap(
      await http.put<ApiResponse<PurchaseOrder>>(
        `/api/v1/purchase-orders/${id}/items/${itemId}`,
        null,
        { params: { quantityOrdered } }
      )
    );
  },
  async submit(id: string): Promise<PurchaseOrder> {
    return unwrap(
      await http.post<ApiResponse<PurchaseOrder>>(`/api/v1/purchase-orders/${id}/submit`, {})
    );
  },
  async acknowledge(id: string, reason?: string): Promise<PurchaseOrder> {
    return unwrap(
      await http.post<ApiResponse<PurchaseOrder>>(`/api/v1/purchase-orders/${id}/acknowledge`, {
        reason: reason || undefined,
      })
    );
  },
  async receive(id: string, req: ReceiveItemsRequest): Promise<PurchaseOrder> {
    return unwrap(
      await http.post<ApiResponse<PurchaseOrder>>(`/api/v1/purchase-orders/${id}/receive`, req)
    );
  },
  async cancel(id: string, reason?: string): Promise<PurchaseOrder> {
    return unwrap(
      await http.post<ApiResponse<PurchaseOrder>>(`/api/v1/purchase-orders/${id}/cancel`, {
        reason: reason || undefined,
      })
    );
  },
};

export interface ShipmentQueryParams {
  status?: ShipmentStatus;
  type?: ShipmentType;
  page?: number;
  size?: number;
  sortBy?: 'createdAt' | 'updatedAt' | 'shipmentNumber' | 'status' | 'estimatedDeliveryDate';
  sortDir?: 'asc' | 'desc';
}

export const shipmentApi = {
  async list(params: ShipmentQueryParams = {}): Promise<PageResponse<Shipment>> {
    return unwrap(
      await http.get<ApiResponse<PageResponse<Shipment>>>('/api/v1/shipments', { params })
    );
  },
  async getById(id: string): Promise<Shipment> {
    return unwrap(await http.get<ApiResponse<Shipment>>(`/api/v1/shipments/${id}`));
  },
  async getByTracking(trackingNumber: string): Promise<Shipment> {
    return unwrap(
      await http.get<ApiResponse<Shipment>>(
        `/api/v1/shipments/tracking/${encodeURIComponent(trackingNumber)}`
      )
    );
  },
  async getByOrder(orderId: string): Promise<Shipment[]> {
    return unwrap(await http.get<ApiResponse<Shipment[]>>(`/api/v1/shipments/order/${orderId}`));
  },
  async getByPurchaseOrder(poId: string): Promise<Shipment[]> {
    return unwrap(
      await http.get<ApiResponse<Shipment[]>>(`/api/v1/shipments/purchase-order/${poId}`)
    );
  },
  async create(req: CreateShipmentRequest): Promise<Shipment> {
    return unwrap(await http.post<ApiResponse<Shipment>>('/api/v1/shipments', req));
  },
  async updateCarrier(id: string, req: UpdateCarrierTrackingRequest): Promise<Shipment> {
    return unwrap(await http.put<ApiResponse<Shipment>>(`/api/v1/shipments/${id}/carrier`, req));
  },
  async advanceStatus(id: string, req: AdvanceStatusRequest): Promise<Shipment> {
    return unwrap(await http.post<ApiResponse<Shipment>>(`/api/v1/shipments/${id}/status`, req));
  },
  async confirmInboundDelivery(
    id: string,
    req: InboundDeliveryRequest,
    idempotencyKey?: string
  ): Promise<InboundReceiptResponse> {
    return unwrap(
      await http.post<ApiResponse<InboundReceiptResponse>>(
        `/api/v1/shipments/${id}/inbound-deliveries`,
        req,
        { headers: { 'Idempotency-Key': idempotencyKey || newIdempotencyKey('rcpt') } }
      )
    );
  },
};

export interface NotificationQueryParams {
  unreadOnly?: boolean;
  status?: NotificationStatus;
  page?: number;
  size?: number;
  sortBy?: 'createdAt' | 'updatedAt' | 'status' | 'sentAt' | 'readAt';
  sortDir?: 'asc' | 'desc';
}

export const notificationApi = {
  async list(params: NotificationQueryParams = {}): Promise<PageResponse<NotificationItem>> {
    return unwrap(
      await http.get<ApiResponse<PageResponse<NotificationItem>>>('/api/v1/notifications', {
        params,
      })
    );
  },
  async unreadCount(): Promise<number> {
    const res = unwrap(
      await http.get<ApiResponse<{ unreadCount: number }>>('/api/v1/notifications/unread-count')
    );
    return res.unreadCount;
  },
  async markRead(id: string): Promise<NotificationItem> {
    return unwrap(
      await http.post<ApiResponse<NotificationItem>>(`/api/v1/notifications/${id}/read`)
    );
  },
  async markAllRead(): Promise<number> {
    const res = unwrap(
      await http.post<ApiResponse<{ updatedCount: number }>>('/api/v1/notifications/read-all')
    );
    return res.updatedCount;
  },
  async dispatchInternal(
    req: CreateNotificationRequest,
    idempotencyKey?: string
  ): Promise<NotificationItem> {
    return unwrap(
      await http.post<ApiResponse<NotificationItem>>('/api/v1/notifications/internal/dispatch', req, {
        headers: { 'Idempotency-Key': idempotencyKey || newIdempotencyKey('ntf') },
      })
    );
  },
  async retryFailed(id: string, simulationMode?: EmailSimulationMode): Promise<NotificationItem> {
    return unwrap(
      await http.post<ApiResponse<NotificationItem>>(
        `/api/v1/notifications/internal/${id}/retry`,
        null,
        { params: simulationMode ? { simulationMode } : undefined }
      )
    );
  },
  async listTemplates(): Promise<NotificationTemplate[]> {
    return unwrap(
      await http.get<ApiResponse<NotificationTemplate[]>>('/api/v1/notifications/templates')
    );
  },
  async createTemplate(req: CreateTemplateRequest): Promise<NotificationTemplate> {
    return unwrap(
      await http.post<ApiResponse<NotificationTemplate>>('/api/v1/notifications/templates', req)
    );
  },
  async updateTemplate(id: string, req: UpdateTemplateRequest): Promise<NotificationTemplate> {
    return unwrap(
      await http.put<ApiResponse<NotificationTemplate>>(
        `/api/v1/notifications/templates/${id}`,
        req
      )
    );
  },
  async activateTemplate(id: string): Promise<NotificationTemplate> {
    return unwrap(
      await http.post<ApiResponse<NotificationTemplate>>(
        `/api/v1/notifications/templates/${id}/activate`
      )
    );
  },
  async deactivateTemplate(id: string): Promise<NotificationTemplate> {
    return unwrap(
      await http.post<ApiResponse<NotificationTemplate>>(
        `/api/v1/notifications/templates/${id}/deactivate`
      )
    );
  },
  async previewTemplate(
    id: string,
    variables: Record<string, string>
  ): Promise<RenderedTemplateResponse> {
    return unwrap(
      await http.post<ApiResponse<RenderedTemplateResponse>>(
        `/api/v1/notifications/templates/${id}/preview`,
        { variables }
      )
    );
  },
};

export async function checkGatewayHealth(): Promise<{ status: string }> {
  const res = await fetch(`${API_BASE_URL}/actuator/health`, {
    method: 'GET',
    signal: AbortSignal.timeout(4000),
  });
  if (!res.ok) throw new Error(`Gateway health HTTP ${res.status}`);
  return (await res.json()) as { status: string };
}
