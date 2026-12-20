import { describe, expect, it } from 'vitest';
import { hasRole, PERMISSIONS } from '../auth/rbac';
import { PO_TRANSITIONS, SHIPMENT_TRANSITIONS } from '../api/types';

describe('RBAC permissions & lifecycle contracts', () => {
  it('enforces catalog & warehouse permissions', () => {
    expect(hasRole('ADMIN', PERMISSIONS.manageCatalog)).toBe(true);
    expect(hasRole('WAREHOUSE_MANAGER', PERMISSIONS.manageCatalog)).toBe(true);
    expect(hasRole('CUSTOMER', PERMISSIONS.manageCatalog)).toBe(false);
    expect(hasRole(undefined, PERMISSIONS.manageCatalog)).toBe(false);
  });

  it('enforces supplier & PO permissions', () => {
    expect(hasRole('PROCUREMENT_MANAGER', PERMISSIONS.manageSuppliers)).toBe(true);
    expect(hasRole('SUPPLIER', PERMISSIONS.acknowledgePO)).toBe(true);
    expect(hasRole('CUSTOMER', PERMISSIONS.viewSuppliers)).toBe(false);
  });

  it('matches backend shipment & PO state transitions', () => {
    expect(SHIPMENT_TRANSITIONS.CREATED).toEqual(['READY_FOR_PICKUP', 'CANCELLED']);
    expect(SHIPMENT_TRANSITIONS.DELIVERED).toEqual(['RETURNED']);
    expect(PO_TRANSITIONS.DRAFT).toEqual(['SUBMITTED', 'CANCELLED']);
    expect(PO_TRANSITIONS.RECEIVED).toEqual([]);
  });
});
