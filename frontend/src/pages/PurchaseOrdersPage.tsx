import React, { useCallback, useEffect, useState } from 'react';
import { Check, Eye, FileSpreadsheet, PackagePlus, Plus, Send, XCircle } from 'lucide-react';
import { purchaseOrderApi, supplierApi } from '../api/services';
import { extractApiError } from '../api/http';
import type {
  PurchaseOrder,
  PurchaseOrderStatus,
  Supplier,
  SupplierProduct,
} from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { hasRole, PERMISSIONS } from '../auth/rbac';
import { useToast } from '../context/ToastContext';
import { Modal } from '../components/Modal';
import { PageTransition } from '../components/PageTransition';
import {
  AccessNotice,
  EmptyState,
  ErrorBanner,
  LoadingState,
  PageHeader,
  PaginationBar,
} from '../components/StateViews';
import { StatusBadge } from '../components/StatusBadge';
import { formatCurrency, formatDate } from '../utils/format';

export const PurchaseOrdersPage: React.FC = () => {
  const { user } = useAuth();
  const toast = useToast();
  const canView = hasRole(user?.role, PERMISSIONS.viewPurchaseOrders);
  const canManage = hasRole(user?.role, PERMISSIONS.managePurchaseOrders);
  const canAck = hasRole(user?.role, PERMISSIONS.acknowledgePO);
  const canReceive = hasRole(user?.role, PERMISSIONS.receivePO);

  const [pos, setPos] = useState<PurchaseOrder[]>([]);
  const [suppliers, setSuppliers] = useState<Supplier[]>([]);
  const [supplierProducts, setSupplierProducts] = useState<SupplierProduct[]>([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [totalElements, setTotalElements] = useState(0);
  const [statusFilter, setStatusFilter] = useState<PurchaseOrderStatus | ''>('');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const [detail, setDetail] = useState<PurchaseOrder | null>(null);
  const [createOpen, setCreateOpen] = useState(false);
  const [receiveOpen, setReceiveOpen] = useState(false);
  const [saving, setSaving] = useState(false);

  const [poForm, setPoForm] = useState({
    supplierId: '',
    expectedDeliveryDate: '',
    currency: 'USD',
    notes: '',
    supplierProductId: '',
    productNameSnapshot: '',
    quantityOrdered: '10',
  });
  const [receiveMap, setReceiveMap] = useState<Record<string, number>>({});

  const loadPOs = useCallback(async () => {
    if (!canView) return;
    setLoading(true);
    setError(null);
    try {
      const res = await purchaseOrderApi.list({
        status: statusFilter || undefined,
        page,
        size: 10,
        sortBy: 'createdAt',
        sortDir: 'desc',
      });
      setPos(res.items);
      setTotalPages(res.totalPages);
      setTotalElements(res.totalElements);
    } catch (err) {
      setError(extractApiError(err).message);
    } finally {
      setLoading(false);
    }
  }, [canView, statusFilter, page]);

  useEffect(() => {
    void loadPOs();
  }, [loadPOs]);

  useEffect(() => {
    if (!canView) return;
    supplierApi
      .list({ status: 'ACTIVE', size: 50 })
      .then((res) => setSuppliers(res.items))
      .catch(() => {});
  }, [canView]);

  const loadCatalogueFor = async (supId: string) => {
    if (!supId) {
      setSupplierProducts([]);
      return;
    }
    try {
      const list = await supplierApi.getCatalogue(supId);
      setSupplierProducts(list);
      if (list[0]) {
        setPoForm((prev) => ({
          ...prev,
          supplierProductId: list[0].id,
          productNameSnapshot: prev.productNameSnapshot || list[0].supplierSku,
        }));
      }
    } catch {
      setSupplierProducts([]);
    }
  };

  const openCreatePO = () => {
    const firstSup = suppliers[0]?.id ?? '';
    setPoForm({
      supplierId: firstSup,
      expectedDeliveryDate: new Date(Date.now() + 5 * 86400000).toISOString().slice(0, 10),
      currency: 'USD',
      notes: '',
      supplierProductId: '',
      productNameSnapshot: '',
      quantityOrdered: '10',
    });
    if (firstSup) void loadCatalogueFor(firstSup);
    setCreateOpen(true);
  };

  const handleCreatePO = async (e: React.FormEvent) => {
    e.preventDefault();
    setSaving(true);
    try {
      const created = await purchaseOrderApi.create({
        supplierId: poForm.supplierId,
        expectedDeliveryDate: poForm.expectedDeliveryDate || undefined,
        currency: poForm.currency,
        notes: poForm.notes || undefined,
        items: poForm.supplierProductId
          ? [
              {
                supplierProductId: poForm.supplierProductId,
                productNameSnapshot: poForm.productNameSnapshot.trim() || 'Replenishment Item',
                quantityOrdered: Number(poForm.quantityOrdered),
              },
            ]
          : undefined,
      });
      toast.success('Purchase Order drafted', created.purchaseOrderNumber);
      setCreateOpen(false);
      setDetail(created);
      await loadPOs();
    } catch (err) {
      toast.error('PO creation failed', extractApiError(err).message);
    } finally {
      setSaving(false);
    }
  };

  const runAction = async (
    _po: PurchaseOrder,
    fn: () => Promise<PurchaseOrder>,
    label: string
  ) => {
    try {
      const updated = await fn();
      toast.success(`PO ${label}`, `${updated.purchaseOrderNumber} → ${updated.status}`);
      setDetail(updated);
      await loadPOs();
    } catch (err) {
      toast.error(`PO ${label} failed`, extractApiError(err).message);
    }
  };

  const handleReceive = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!detail) return;
    const entries = Object.entries(receiveMap)
      .filter(([, qty]) => qty > 0)
      .map(([purchaseOrderItemId, quantityReceived]) => ({ purchaseOrderItemId, quantityReceived }));
    if (entries.length === 0) return;
    setSaving(true);
    try {
      const updated = await purchaseOrderApi.receive(detail.id, {
        items: entries,
        notes: 'Received via ScaleFlow Portal',
      });
      toast.success('Items received', `${updated.purchaseOrderNumber} → ${updated.status}`);
      setReceiveOpen(false);
      setDetail(updated);
      await loadPOs();
    } catch (err) {
      toast.error('Receive failed', extractApiError(err).message);
    } finally {
      setSaving(false);
    }
  };

  if (!canView) {
    return (
      <PageTransition>
        <PageHeader title="Purchase Orders" />
        <AccessNotice roleRequired="ADMIN, PROCUREMENT_MANAGER, PROCUREMENT_OFFICER, or WAREHOUSE_MANAGER" />
      </PageTransition>
    );
  }

  return (
    <PageTransition>
      <PageHeader
        eyebrow="Procurement · Port 8085"
        title="Purchase Orders"
        subtitle="Draft, submit, acknowledge, and receive supplier replenishment orders with centralized state transitions."
        actions={
          canManage && (
            <button
              onClick={openCreatePO}
              disabled={suppliers.length === 0}
              className="btn-primary text-xs"
            >
              <Plus className="h-3.5 w-3.5" /> Draft Purchase Order
            </button>
          )
        }
      />

      {error && <ErrorBanner message={error} onRetry={loadPOs} className="mb-5" />}

      <div className="glass-panel p-5">
        <div className="mb-4 flex items-center gap-3">
          <select
            value={statusFilter}
            onChange={(e) => {
              setStatusFilter(e.target.value as PurchaseOrderStatus | '');
              setPage(0);
            }}
            className="input-field w-auto text-xs"
          >
            <option value="">All Statuses</option>
            {(
              [
                'DRAFT',
                'SUBMITTED',
                'ACKNOWLEDGED',
                'PARTIALLY_RECEIVED',
                'RECEIVED',
                'CANCELLED',
              ] as PurchaseOrderStatus[]
            ).map((s) => (
              <option key={s} value={s}>
                {s}
              </option>
            ))}
          </select>
        </div>

        {loading ? (
          <LoadingState label="Loading purchase orders…" />
        ) : pos.length === 0 ? (
          <EmptyState
            icon={<FileSpreadsheet className="h-6 w-6" />}
            title="No purchase orders"
            description="Draft a purchase order against an active supplier's catalogue."
          />
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-slate-400/10 font-mono text-[10px] uppercase tracking-wider text-slate-400">
                <tr>
                  <th className="py-2.5 pr-4">PO #</th>
                  <th className="py-2.5 pr-4">Status</th>
                  <th className="py-2.5 pr-4">Order Date</th>
                  <th className="py-2.5 pr-4">Expected</th>
                  <th className="py-2.5 pr-4">Total</th>
                  <th className="py-2.5 text-right">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-400/10">
                {pos.map((po) => (
                  <tr key={po.id} className="hover:bg-slate-800/35">
                    <td className="py-3 pr-4 font-mono font-semibold text-white">
                      {po.purchaseOrderNumber}
                    </td>
                    <td className="py-3 pr-4">
                      <StatusBadge status={po.status} />
                    </td>
                    <td className="py-3 pr-4 text-slate-300">{formatDate(po.orderDate)}</td>
                    <td className="py-3 pr-4 text-slate-400">
                      {formatDate(po.expectedDeliveryDate)}
                    </td>
                    <td className="py-3 pr-4 font-mono text-slate-100 tabular-nums">
                      {formatCurrency(po.totalAmount, po.currency)}
                    </td>
                    <td className="py-3 text-right">
                      <button onClick={() => setDetail(po)} className="btn-ghost px-2.5 py-1 text-xs">
                        <Eye className="h-3.5 w-3.5" /> Manage
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}

        <PaginationBar
          page={page}
          totalPages={totalPages}
          totalElements={totalElements}
          onPageChange={setPage}
        />
      </div>

      {/* PO Detail & Lifecycle Modal */}
      <Modal
        open={Boolean(detail)}
        onClose={() => setDetail(null)}
        title={detail ? `PO ${detail.purchaseOrderNumber}` : 'Purchase Order'}
        subtitle={detail ? `Supplier ID: ${detail.supplierId}` : undefined}
        size="xl"
      >
        {detail && (
          <div className="space-y-5 text-xs">
            <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-slate-400/15 bg-sf-charcoal/70 p-4">
              <div className="flex items-center gap-3">
                <StatusBadge status={detail.status} />
                <span className="font-mono text-white">
                  {formatCurrency(detail.totalAmount, detail.currency)}
                </span>
              </div>
              <div className="flex flex-wrap items-center gap-2">
                {detail.status === 'DRAFT' && canManage && (
                  <button
                    onClick={() =>
                      runAction(detail, () => purchaseOrderApi.submit(detail.id), 'Submitted')
                    }
                    className="btn-primary px-3 py-1.5 text-xs"
                  >
                    <Send className="h-3.5 w-3.5" /> Submit
                  </button>
                )}
                {detail.status === 'SUBMITTED' && canAck && (
                  <button
                    onClick={() =>
                      runAction(
                        detail,
                        () => purchaseOrderApi.acknowledge(detail.id, 'Confirmed'),
                        'Acknowledged'
                      )
                    }
                    className="btn-primary px-3 py-1.5 text-xs"
                  >
                    <Check className="h-3.5 w-3.5" /> Acknowledge
                  </button>
                )}
                {(detail.status === 'ACKNOWLEDGED' || detail.status === 'PARTIALLY_RECEIVED') &&
                  canReceive && (
                    <button
                      onClick={() => {
                        const initial: Record<string, number> = {};
                        detail.items.forEach((it) => {
                          const rem = Math.max(0, it.quantityOrdered - it.quantityReceived);
                          if (rem > 0) initial[it.id] = rem;
                        });
                        setReceiveMap(initial);
                        setReceiveOpen(true);
                      }}
                      className="btn-secondary px-3 py-1.5 text-xs"
                    >
                      <PackagePlus className="h-3.5 w-3.5" /> Record Receipt
                    </button>
                  )}
                {(detail.status === 'DRAFT' ||
                  detail.status === 'SUBMITTED' ||
                  detail.status === 'ACKNOWLEDGED') &&
                  canManage && (
                    <button
                      onClick={() =>
                        runAction(
                          detail,
                          () => purchaseOrderApi.cancel(detail.id, 'Cancelled in UI'),
                          'Cancelled'
                        )
                      }
                      className="btn-danger px-3 py-1.5 text-xs"
                    >
                      <XCircle className="h-3.5 w-3.5" /> Cancel
                    </button>
                  )}
              </div>
            </div>

            <div className="overflow-x-auto rounded-lg border border-slate-400/10">
              <table className="w-full text-left">
                <thead className="bg-sf-graphite font-mono text-[10px] uppercase text-slate-400">
                  <tr>
                    <th className="px-3 py-2">SKU</th>
                    <th className="px-3 py-2">Product</th>
                    <th className="px-3 py-2">Ordered</th>
                    <th className="px-3 py-2">Received</th>
                    <th className="px-3 py-2 text-right">Line Total</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-400/10">
                  {detail.items.map((it) => (
                    <tr key={it.id}>
                      <td className="px-3 py-2 font-mono text-sf-cyan">{it.supplierSkuSnapshot}</td>
                      <td className="px-3 py-2 text-slate-200">{it.productNameSnapshot}</td>
                      <td className="px-3 py-2 tabular-nums">{it.quantityOrdered}</td>
                      <td className="px-3 py-2 tabular-nums text-emerald-300">
                        {it.quantityReceived}
                      </td>
                      <td className="px-3 py-2 text-right font-mono text-white tabular-nums">
                        {formatCurrency(it.lineTotal, detail.currency)}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        )}
      </Modal>

      {/* Draft PO Modal */}
      <Modal
        open={createOpen}
        onClose={() => setCreateOpen(false)}
        title="Draft Purchase Order"
      >
        <form onSubmit={handleCreatePO} className="space-y-4">
          <div>
            <label className="label-text">Active Supplier</label>
            <select
              required
              value={poForm.supplierId}
              onChange={(e) => {
                setPoForm({ ...poForm, supplierId: e.target.value, supplierProductId: '' });
                void loadCatalogueFor(e.target.value);
              }}
              className="input-field"
            >
              {suppliers.map((s) => (
                <option key={s.id} value={s.id}>
                  {s.supplierCode} — {s.companyName}
                </option>
              ))}
            </select>
          </div>
          {supplierProducts.length > 0 && (
            <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
              <div className="sm:col-span-2">
                <label className="label-text">Supplier Catalogue SKU</label>
                <select
                  value={poForm.supplierProductId}
                  onChange={(e) => {
                    const sp = supplierProducts.find((x) => x.id === e.target.value);
                    setPoForm({
                      ...poForm,
                      supplierProductId: e.target.value,
                      productNameSnapshot: sp?.supplierSku ?? '',
                    });
                  }}
                  className="input-field"
                >
                  {supplierProducts.map((sp) => (
                    <option key={sp.id} value={sp.id}>
                      {sp.supplierSku} ({formatCurrency(sp.unitCost)}, MOQ {sp.minimumOrderQuantity})
                    </option>
                  ))}
                </select>
              </div>
              <div>
                <label className="label-text">Quantity</label>
                <input
                  required
                  type="number"
                  min={1}
                  value={poForm.quantityOrdered}
                  onChange={(e) => setPoForm({ ...poForm, quantityOrdered: e.target.value })}
                  className="input-field font-mono"
                />
              </div>
            </div>
          )}
          <div className="grid grid-cols-2 gap-4">
            <div>
              <label className="label-text">Expected Delivery</label>
              <input
                type="date"
                value={poForm.expectedDeliveryDate}
                onChange={(e) => setPoForm({ ...poForm, expectedDeliveryDate: e.target.value })}
                className="input-field"
              />
            </div>
            <div>
              <label className="label-text">Currency</label>
              <input
                value={poForm.currency}
                maxLength={3}
                onChange={(e) => setPoForm({ ...poForm, currency: e.target.value.toUpperCase() })}
                className="input-field font-mono"
              />
            </div>
          </div>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setCreateOpen(false)} className="btn-secondary text-xs">
              Cancel
            </button>
            <button type="submit" disabled={saving} className="btn-primary text-xs">
              {saving ? 'Drafting…' : 'Create Draft PO'}
            </button>
          </div>
        </form>
      </Modal>

      {/* Receive Items Modal */}
      <Modal
        open={receiveOpen}
        onClose={() => setReceiveOpen(false)}
        title={`Receive PO ${detail?.purchaseOrderNumber ?? ''}`}
        size="md"
      >
        <form onSubmit={handleReceive} className="space-y-4">
          {detail?.items.map((it) => {
            const remaining = Math.max(0, it.quantityOrdered - it.quantityReceived);
            if (remaining === 0) return null;
            return (
              <div key={it.id} className="flex items-center justify-between gap-3 text-xs">
                <div>
                  <p className="font-mono font-semibold text-white">{it.supplierSkuSnapshot}</p>
                  <p className="text-slate-400">Remaining: {remaining}</p>
                </div>
                <input
                  type="number"
                  min={0}
                  max={remaining}
                  value={receiveMap[it.id] ?? 0}
                  onChange={(e) =>
                    setReceiveMap({ ...receiveMap, [it.id]: Number(e.target.value) })
                  }
                  className="input-field w-24 font-mono"
                />
              </div>
            );
          })}
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setReceiveOpen(false)} className="btn-secondary text-xs">
              Cancel
            </button>
            <button type="submit" disabled={saving} className="btn-primary text-xs">
              {saving ? 'Recording…' : 'Confirm Receipt'}
            </button>
          </div>
        </form>
      </Modal>
    </PageTransition>
  );
};
