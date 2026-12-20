import type { Role } from '../api/types';

export function hasRole(userRole: Role | undefined, allowed: Role[]): boolean {
  if (!userRole) return false;
  return allowed.includes(userRole);
}

export const PERMISSIONS = {
  manageCatalog: ['ADMIN', 'WAREHOUSE_MANAGER'] as Role[],
  adjustStock: ['ADMIN', 'WAREHOUSE_MANAGER'] as Role[],
  accessOrders: ['CUSTOMER', 'ADMIN'] as Role[],
  accessPayments: ['CUSTOMER', 'ADMIN'] as Role[],
  viewSuppliers: [
    'ADMIN',
    'PROCUREMENT_MANAGER',
    'PROCUREMENT_OFFICER',
    'WAREHOUSE_MANAGER',
  ] as Role[],
  manageSuppliers: ['ADMIN', 'PROCUREMENT_MANAGER', 'PROCUREMENT_OFFICER'] as Role[],
  viewPurchaseOrders: [
    'ADMIN',
    'PROCUREMENT_MANAGER',
    'PROCUREMENT_OFFICER',
    'WAREHOUSE_MANAGER',
  ] as Role[],
  managePurchaseOrders: ['ADMIN', 'PROCUREMENT_MANAGER', 'PROCUREMENT_OFFICER'] as Role[],
  acknowledgePO: ['ADMIN', 'PROCUREMENT_MANAGER', 'SUPPLIER'] as Role[],
  receivePO: ['ADMIN', 'WAREHOUSE_MANAGER', 'PROCUREMENT_MANAGER'] as Role[],
  viewShipments: [
    'ADMIN',
    'WAREHOUSE_MANAGER',
    'PROCUREMENT_MANAGER',
    'SUPPORT',
    'CUSTOMER',
  ] as Role[],
  createShipment: ['ADMIN', 'WAREHOUSE_MANAGER', 'PROCUREMENT_MANAGER'] as Role[],
  manageShipmentStatus: ['ADMIN', 'WAREHOUSE_MANAGER'] as Role[],
  manageTemplates: ['ADMIN', 'SUPPORT'] as Role[],
  dispatchInternalNotification: ['ADMIN', 'PROCUREMENT_MANAGER', 'WAREHOUSE_MANAGER'] as Role[],
  retryNotification: ['ADMIN', 'SUPPORT'] as Role[],
};

export const ROLE_DESCRIPTIONS: Record<Role, string> = {
  ADMIN: 'Full platform access across inventory, orders, payments, suppliers, shipments, notifications & metrics.',
  PROCUREMENT_MANAGER: 'Manage suppliers, catalogues, purchase orders, acknowledgements, receipts & inbound shipments.',
  PROCUREMENT_OFFICER: 'Register suppliers, manage supplier pricing/SKUs, draft & submit purchase orders.',
  WAREHOUSE_MANAGER: 'Manage products, categories, warehouses, stock levels, shipment dispatch & inbound deliveries.',
  SUPPLIER: 'Acknowledge submitted purchase orders and view assigned PO details.',
  SUPPORT: 'Read shipment tracking, manage notification templates & retry failed notifications.',
  CUSTOMER: 'Browse catalog, place/cancel own orders, inspect payments/refunds & track own shipments.',
};
