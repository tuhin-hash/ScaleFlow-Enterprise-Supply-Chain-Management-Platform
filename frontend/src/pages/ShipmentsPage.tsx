import React, { Suspense, lazy, useCallback, useEffect, useState } from 'react';
import { ArrowRight, PackageCheck, Plus, Search, Truck } from 'lucide-react';
import { purchaseOrderApi, shipmentApi, warehouseApi } from '../api/services';
import { extractApiError, newIdempotencyKey } from '../api/http';
import {
  PurchaseOrder,
  SHIPMENT_TRANSITIONS,
  Shipment,
  ShipmentStatus,
  ShipmentType,
  Warehouse,
} from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { hasRole, PERMISSIONS } from '../auth/rbac';
import { useToast } from '../context/ToastContext';
import { Modal } from '../components/Modal';
import { PageTransition } from '../components/PageTransition';
import {
  EmptyState,
  ErrorBanner,
  LoadingState,
  PageHeader,
  PaginationBar,
} from '../components/StateViews';
import { StatusBadge } from '../components/StatusBadge';
import { formatDate, formatDateTime } from '../utils/format';

const ShipmentTracker3D = lazy(() =>
  import('../three/ShipmentTracker3D').then((m) => ({ default: m.ShipmentTracker3D }))
);

export const ShipmentsPage: React.FC = () => {
  const { user } = useAuth();
  const toast = useToast();
  const canCreate = hasRole(user?.role, PERMISSIONS.createShipment);
  const canManageStatus = hasRole(user?.role, PERMISSIONS.manageShipmentStatus);

  const [shipments, setShipments] = useState<Shipment[]>([]);
  const [warehouses, setWarehouses] = useState<Warehouse[]>([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [totalElements, setTotalElements] = useState(0);
  const [statusFilter, setStatusFilter] = useState<ShipmentStatus | ''>('');
  const [typeFilter, setTypeFilter] = useState<ShipmentType | ''>('');
  const [trackingLookup, setTrackingLookup] = useState('');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const [selected, setSelected] = useState<Shipment | null>(null);
  const [createOpen, setCreateOpen] = useState(false);
  const [advOpen, setAdvOpen] = useState(false);
  const [inboundOpen, setInboundOpen] = useState(false);
  const [inboundPO, setInboundPO] = useState<PurchaseOrder | null>(null);
  const [saving, setSaving] = useState(false);

  const [cForm, setCForm] = useState({
    shipmentType: 'CUSTOMER_ORDER' as ShipmentType,
    orderId: '',
    purchaseOrderId: '',
    originAddress: 'Pune Fulfillment Hub',
    destinationAddress: '',
    carrierName: 'BlueDart Express',
    trackingNumber: '',
    estimatedDeliveryDate: new Date(Date.now() + 2 * 86400000).toISOString().slice(0, 10),
  });

  const [advForm, setAdvForm] = useState({
    newStatus: 'READY_FOR_PICKUP' as ShipmentStatus,
    location: '',
    description: '',
  });

  const [inWarehouseId, setInWarehouseId] = useState('');
  const [inQtyMap, setInQtyMap] = useState<Record<string, number>>({});

  const loadShipments = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const res = await shipmentApi.list({
        status: statusFilter || undefined,
        type: typeFilter || undefined,
        page,
        size: 10,
        sortBy: 'createdAt',
        sortDir: 'desc',
      });
      setShipments(res.items);
      setTotalPages(res.totalPages);
      setTotalElements(res.totalElements);
      if (res.items.length > 0 && !selected) {
        setSelected(res.items[0]);
      }
    } catch (err) {
      setError(extractApiError(err).message);
    } finally {
      setLoading(false);
    }
  }, [statusFilter, typeFilter, page, selected]);

  useEffect(() => {
    void loadShipments();
  }, [loadShipments]);

  useEffect(() => {
    warehouseApi
      .list()
      .then((list) => {
        setWarehouses(list);
        if (list[0]) setInWarehouseId(list[0].id);
      })
      .catch(() => {});
  }, []);

  const handleTrackingLookup = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!trackingLookup.trim()) return;
    try {
      const found = await shipmentApi.getByTracking(trackingLookup.trim());
      setSelected(found);
      toast.success('Shipment located', found.trackingNumber);
    } catch (err) {
      toast.error('Tracking number not found', extractApiError(err).message);
    }
  };

  const handleCreateShipment = async (e: React.FormEvent) => {
    e.preventDefault();
    setSaving(true);
    try {
      const created = await shipmentApi.create({
        shipmentType: cForm.shipmentType,
        orderId: cForm.shipmentType === 'CUSTOMER_ORDER' ? cForm.orderId.trim() : undefined,
        purchaseOrderId:
          cForm.shipmentType === 'SUPPLIER_INBOUND' ? cForm.purchaseOrderId.trim() : undefined,
        originAddress: cForm.originAddress.trim(),
        destinationAddress: cForm.destinationAddress.trim(),
        carrierName: cForm.carrierName.trim(),
        trackingNumber: cForm.trackingNumber.trim(),
        estimatedDeliveryDate: cForm.estimatedDeliveryDate || undefined,
      });
      toast.success('Shipment created', created.shipmentNumber);
      setCreateOpen(false);
      setSelected(created);
      await loadShipments();
    } catch (err) {
      toast.error('Failed to create shipment', extractApiError(err).message);
    } finally {
      setSaving(false);
    }
  };

  const handleAdvanceStatus = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selected) return;
    setSaving(true);
    try {
      const updated = await shipmentApi.advanceStatus(selected.id, {
        newStatus: advForm.newStatus,
        location: advForm.location.trim() || undefined,
        description: advForm.description.trim(),
      });
      toast.success('Shipment updated', `${updated.trackingNumber} → ${updated.status}`);
      setAdvOpen(false);
      setSelected(updated);
      await loadShipments();
    } catch (err) {
      toast.error('Transition rejected', extractApiError(err).message);
    } finally {
      setSaving(false);
    }
  };

  const openInboundModal = async (ship: Shipment) => {
    if (!ship.purchaseOrderId) return;
    try {
      const po = await purchaseOrderApi.getById(ship.purchaseOrderId);
      setInboundPO(po);
      const map: Record<string, number> = {};
      po.items.forEach((it) => {
        const rem = Math.max(0, it.quantityOrdered - it.quantityReceived);
        if (rem > 0) map[it.id] = rem;
      });
      setInQtyMap(map);
      setInboundOpen(true);
    } catch (err) {
      toast.error('Could not load linked PO', extractApiError(err).message);
    }
  };

  const handleConfirmInbound = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selected || !inboundPO) return;
    const items = inboundPO.items
      .filter((it) => (inQtyMap[it.id] ?? 0) > 0)
      .map((it) => ({
        purchaseOrderItemId: it.id,
        productId: it.productId,
        quantityReceived: inQtyMap[it.id],
      }));
    if (items.length === 0) return;

    setSaving(true);
    try {
      const receipt = await shipmentApi.confirmInboundDelivery(
        selected.id,
        {
          warehouseId: inWarehouseId,
          items,
          location: warehouses.find((w) => w.id === inWarehouseId)?.location,
          notes: 'Inbound receipt via ScaleFlow 3D Portal',
        },
        newIdempotencyKey('rcpt')
      );
      toast.success('Inbound delivery confirmed', `Receipt status: ${receipt.receiptStatus}`);
      setInboundOpen(false);
      setSelected(receipt.shipment);
      await loadShipments();
    } catch (err) {
      toast.error('Inbound receipt failed', extractApiError(err).message);
    } finally {
      setSaving(false);
    }
  };

  const nextTransitions = selected ? SHIPMENT_TRANSITIONS[selected.status] : [];

  return (
    <PageTransition>
      <PageHeader
        eyebrow="Shipment Service · Port 8086 · 3D Logistics Corridor"
        title="Shipments & Live 3D Tracking"
        subtitle="Track customer deliveries and inbound supplier freight along an interactive 3D milestone corridor."
        actions={
          canCreate && (
            <button
              onClick={() => {
                setCForm((prev) => ({
                  ...prev,
                  trackingNumber: `SF-${Math.random().toString(36).slice(2, 8).toUpperCase()}`,
                }));
                setCreateOpen(true);
              }}
              className="btn-primary text-xs"
            >
              <Plus className="h-3.5 w-3.5" /> Create Shipment
            </button>
          )
        }
      />

      {error && <ErrorBanner message={error} onRetry={loadShipments} className="mb-5" />}

      {/* Interactive 3D Journey Visualizer for Selected Shipment */}
      {selected && (
        <div className="glass-panel mb-6 p-5">
          <div className="mb-3 flex flex-wrap items-center justify-between gap-3">
            <div>
              <div className="flex items-center gap-2.5">
                <span className="font-mono text-sm font-bold text-white">
                  {selected.shipmentNumber}
                </span>
                <StatusBadge status={selected.status} />
                <span className="rounded border border-slate-400/20 bg-slate-900 px-2 py-0.5 font-mono text-[10px] text-slate-300">
                  {selected.shipmentType}
                </span>
              </div>
              <p className="mt-1 text-xs text-slate-400">
                {selected.carrierName} · Tracking:{' '}
                <strong className="font-mono text-sf-cyan">{selected.trackingNumber}</strong> ·{' '}
                {selected.originAddress} → {selected.destinationAddress}
              </p>
            </div>
            <div className="flex flex-wrap items-center gap-2">
              {canManageStatus && nextTransitions.length > 0 && (
                <button
                  onClick={() => {
                    setAdvForm({
                      newStatus: nextTransitions[0],
                      location: selected.destinationAddress,
                      description: `Transitioned to ${nextTransitions[0]}`,
                    });
                    setAdvOpen(true);
                  }}
                  className="btn-secondary text-xs"
                >
                  Advance Status <ArrowRight className="h-3.5 w-3.5" />
                </button>
              )}
              {canManageStatus &&
                selected.shipmentType === 'SUPPLIER_INBOUND' &&
                selected.status !== 'DELIVERED' &&
                selected.status !== 'CANCELLED' && (
                  <button
                    onClick={() => openInboundModal(selected)}
                    className="btn-primary text-xs"
                  >
                    <PackageCheck className="h-3.5 w-3.5" /> Confirm Inbound Delivery
                  </button>
                )}
            </div>
          </div>

          <Suspense fallback={<LoadingState label="Loading 3D corridor…" className="h-[280px]" />}>
            <ShipmentTracker3D
              status={selected.status}
              trackingNumber={selected.trackingNumber}
              heightClass="h-[280px]"
            />
          </Suspense>

          {selected.trackingHistory && selected.trackingHistory.length > 0 && (
            <div className="mt-4 grid grid-cols-1 gap-2 sm:grid-cols-2 lg:grid-cols-4">
              {selected.trackingHistory.slice(-4).map((ev) => (
                <div
                  key={ev.id}
                  className="rounded-lg border border-slate-400/10 bg-sf-graphite/70 p-3 text-xs"
                >
                  <StatusBadge status={ev.newStatus} className="scale-90" />
                  <p className="mt-1.5 font-medium text-slate-200">{ev.description}</p>
                  <p className="mt-0.5 text-[10px] text-slate-500">
                    {ev.location || 'Hub'} · {formatDateTime(ev.eventTimestamp)}
                  </p>
                </div>
              ))}
            </div>
          )}
        </div>
      )}

      {/* Shipments Table */}
      <div className="glass-panel p-5">
        <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
          <div className="flex flex-wrap items-center gap-2.5">
            <select
              value={statusFilter}
              onChange={(e) => {
                setStatusFilter(e.target.value as ShipmentStatus | '');
                setPage(0);
              }}
              className="input-field w-auto text-xs"
            >
              <option value="">All Statuses</option>
              {(Object.keys(SHIPMENT_TRANSITIONS) as ShipmentStatus[]).map((s) => (
                <option key={s} value={s}>
                  {s}
                </option>
              ))}
            </select>
            <select
              value={typeFilter}
              onChange={(e) => {
                setTypeFilter(e.target.value as ShipmentType | '');
                setPage(0);
              }}
              className="input-field w-auto text-xs"
            >
              <option value="">All Types</option>
              <option value="CUSTOMER_ORDER">CUSTOMER_ORDER</option>
              <option value="SUPPLIER_INBOUND">SUPPLIER_INBOUND</option>
            </select>
          </div>
          <form onSubmit={handleTrackingLookup} className="flex items-center gap-2">
            <div className="relative">
              <Search className="pointer-events-none absolute left-3 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-slate-500" />
              <input
                value={trackingLookup}
                onChange={(e) => setTrackingLookup(e.target.value)}
                placeholder="Tracking #…"
                className="input-field py-2 pl-8 font-mono text-xs"
              />
            </div>
            <button type="submit" className="btn-secondary py-2 text-xs">
              Track
            </button>
          </form>
        </div>

        {loading ? (
          <LoadingState label="Loading shipments…" />
        ) : shipments.length === 0 ? (
          <EmptyState
            icon={<Truck className="h-6 w-6" />}
            title="No shipments found"
            description="Create a shipment for a confirmed order or acknowledged purchase order."
          />
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-slate-400/10 font-mono text-[10px] uppercase tracking-wider text-slate-400">
                <tr>
                  <th className="py-2.5 pr-4">Shipment #</th>
                  <th className="py-2.5 pr-4">Type</th>
                  <th className="py-2.5 pr-4">Carrier / Tracking</th>
                  <th className="py-2.5 pr-4">Status</th>
                  <th className="py-2.5 pr-4">ETA</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-400/10">
                {shipments.map((s) => (
                  <tr
                    key={s.id}
                    onClick={() => setSelected(s)}
                    className={`cursor-pointer transition ${
                      selected?.id === s.id ? 'bg-sf-orange/10' : 'hover:bg-slate-800/35'
                    }`}
                  >
                    <td className="py-3 pr-4 font-mono font-semibold text-white">
                      {s.shipmentNumber}
                    </td>
                    <td className="py-3 pr-4 text-slate-300">{s.shipmentType}</td>
                    <td className="py-3 pr-4">
                      <span className="text-slate-200">{s.carrierName}</span> ·{' '}
                      <span className="font-mono text-sf-cyan">{s.trackingNumber}</span>
                    </td>
                    <td className="py-3 pr-4">
                      <StatusBadge status={s.status} />
                    </td>
                    <td className="py-3 pr-4 text-slate-400">
                      {formatDate(s.estimatedDeliveryDate)}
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

      {/* Create Shipment Modal */}
      <Modal open={createOpen} onClose={() => setCreateOpen(false)} title="Create Shipment">
        <form onSubmit={handleCreateShipment} className="space-y-4">
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <div>
              <label className="label-text">Shipment Type</label>
              <select
                value={cForm.shipmentType}
                onChange={(e) =>
                  setCForm({ ...cForm, shipmentType: e.target.value as ShipmentType })
                }
                className="input-field"
              >
                <option value="CUSTOMER_ORDER">CUSTOMER_ORDER</option>
                <option value="SUPPLIER_INBOUND">SUPPLIER_INBOUND</option>
              </select>
            </div>
            <div>
              <label className="label-text">
                {cForm.shipmentType === 'CUSTOMER_ORDER' ? 'Confirmed Order UUID' : 'PO UUID'}
              </label>
              <input
                required
                value={
                  cForm.shipmentType === 'CUSTOMER_ORDER' ? cForm.orderId : cForm.purchaseOrderId
                }
                onChange={(e) =>
                  setCForm(
                    cForm.shipmentType === 'CUSTOMER_ORDER'
                      ? { ...cForm, orderId: e.target.value }
                      : { ...cForm, purchaseOrderId: e.target.value }
                  )
                }
                className="input-field font-mono"
                placeholder="UUID…"
              />
            </div>
          </div>
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <div>
              <label className="label-text">Origin Address</label>
              <input
                required
                value={cForm.originAddress}
                onChange={(e) => setCForm({ ...cForm, originAddress: e.target.value })}
                className="input-field"
              />
            </div>
            <div>
              <label className="label-text">Destination Address</label>
              <input
                required
                value={cForm.destinationAddress}
                onChange={(e) => setCForm({ ...cForm, destinationAddress: e.target.value })}
                className="input-field"
                placeholder="221B Industrial Ave, Mumbai"
              />
            </div>
          </div>
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
            <div>
              <label className="label-text">Carrier</label>
              <input
                required
                value={cForm.carrierName}
                onChange={(e) => setCForm({ ...cForm, carrierName: e.target.value })}
                className="input-field"
              />
            </div>
            <div>
              <label className="label-text">Tracking #</label>
              <input
                required
                value={cForm.trackingNumber}
                onChange={(e) => setCForm({ ...cForm, trackingNumber: e.target.value })}
                className="input-field font-mono"
              />
            </div>
            <div>
              <label className="label-text">ETA</label>
              <input
                type="date"
                value={cForm.estimatedDeliveryDate}
                onChange={(e) => setCForm({ ...cForm, estimatedDeliveryDate: e.target.value })}
                className="input-field"
              />
            </div>
          </div>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setCreateOpen(false)} className="btn-secondary text-xs">
              Cancel
            </button>
            <button type="submit" disabled={saving} className="btn-primary text-xs">
              {saving ? 'Dispatching…' : 'Create Shipment'}
            </button>
          </div>
        </form>
      </Modal>

      {/* Advance Status Modal */}
      <Modal
        open={advOpen}
        onClose={() => setAdvOpen(false)}
        title={`Advance ${selected?.shipmentNumber ?? ''}`}
        size="md"
      >
        <form onSubmit={handleAdvanceStatus} className="space-y-4">
          <div>
            <label className="label-text">Next Valid Status</label>
            <select
              value={advForm.newStatus}
              onChange={(e) =>
                setAdvForm({ ...advForm, newStatus: e.target.value as ShipmentStatus })
              }
              className="input-field"
            >
              {nextTransitions.map((s) => (
                <option key={s} value={s}>
                  {s}
                </option>
              ))}
            </select>
          </div>
          <div>
            <label className="label-text">Location</label>
            <input
              value={advForm.location}
              onChange={(e) => setAdvForm({ ...advForm, location: e.target.value })}
              className="input-field"
            />
          </div>
          <div>
            <label className="label-text">Event Description</label>
            <input
              required
              value={advForm.description}
              onChange={(e) => setAdvForm({ ...advForm, description: e.target.value })}
              className="input-field"
            />
          </div>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setAdvOpen(false)} className="btn-secondary text-xs">
              Cancel
            </button>
            <button type="submit" disabled={saving} className="btn-primary text-xs">
              {saving ? 'Updating…' : 'Record Transition'}
            </button>
          </div>
        </form>
      </Modal>

      {/* Inbound Delivery Modal */}
      <Modal
        open={inboundOpen}
        onClose={() => setInboundOpen(false)}
        title="Confirm Inbound Delivery Receipt"
        subtitle="Idempotently adjusts warehouse stock in Inventory Service and updates PO received quantities."
      >
        <form onSubmit={handleConfirmInbound} className="space-y-4">
          <div>
            <label className="label-text">Receiving Warehouse</label>
            <select
              required
              value={inWarehouseId}
              onChange={(e) => setInWarehouseId(e.target.value)}
              className="input-field"
            >
              {warehouses.map((w) => (
                <option key={w.id} value={w.id}>
                  {w.name} ({w.code})
                </option>
              ))}
            </select>
          </div>
          {inboundPO?.items.map((it) => {
            const rem = Math.max(0, it.quantityOrdered - it.quantityReceived);
            if (rem === 0) return null;
            return (
              <div key={it.id} className="flex items-center justify-between gap-3 text-xs">
                <div>
                  <p className="font-mono font-semibold text-white">{it.supplierSkuSnapshot}</p>
                  <p className="text-slate-400">Outstanding: {rem}</p>
                </div>
                <input
                  type="number"
                  min={0}
                  max={rem}
                  value={inQtyMap[it.id] ?? 0}
                  onChange={(e) => setInQtyMap({ ...inQtyMap, [it.id]: Number(e.target.value) })}
                  className="input-field w-24 font-mono"
                />
              </div>
            );
          })}
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setInboundOpen(false)} className="btn-secondary text-xs">
              Cancel
            </button>
            <button type="submit" disabled={saving} className="btn-primary text-xs">
              {saving ? 'Confirming…' : 'Confirm Inbound & Restock'}
            </button>
          </div>
        </form>
      </Modal>
    </PageTransition>
  );
};
