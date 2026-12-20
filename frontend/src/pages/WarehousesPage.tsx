import React, { Suspense, lazy, useCallback, useEffect, useMemo, useState } from 'react';
import { MapPin, Plus, RefreshCw, SlidersHorizontal, Warehouse as WarehouseIcon } from 'lucide-react';
import { inventoryApi, productApi, warehouseApi } from '../api/services';
import { extractApiError } from '../api/http';
import type { Product, Warehouse } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { hasRole, PERMISSIONS } from '../auth/rbac';
import { useToast } from '../context/ToastContext';
import { Modal } from '../components/Modal';
import { PageTransition } from '../components/PageTransition';
import { EmptyState, ErrorBanner, LoadingState, PageHeader } from '../components/StateViews';
import { StatusBadge } from '../components/StatusBadge';
import type { TwinSlot } from '../three/WarehouseDigitalTwin';

const WarehouseDigitalTwin = lazy(() =>
  import('../three/WarehouseDigitalTwin').then((m) => ({ default: m.WarehouseDigitalTwin }))
);

export const WarehousesPage: React.FC = () => {
  const { user } = useAuth();
  const toast = useToast();
  const canManage = hasRole(user?.role, PERMISSIONS.manageCatalog);

  const [warehouses, setWarehouses] = useState<Warehouse[]>([]);
  const [products, setProducts] = useState<Product[]>([]);
  const [allSlots, setAllSlots] = useState<TwinSlot[]>([]);
  const [activeWhId, setActiveWhId] = useState<string>('');
  const [selectedSlot, setSelectedSlot] = useState<TwinSlot | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const [createOpen, setCreateOpen] = useState(false);
  const [whForm, setWhForm] = useState({ code: '', name: '', location: '' });
  const [adjOpen, setAdjOpen] = useState(false);
  const [delta, setDelta] = useState('10');
  const [saving, setSaving] = useState(false);

  const loadData = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const [whRes, prodRes] = await Promise.all([
        warehouseApi.list(),
        productApi.search({ page: 0, size: 30 }),
      ]);
      setWarehouses(whRes);
      setProducts(prodRes.items);
      if (whRes.length > 0 && !activeWhId) {
        setActiveWhId(whRes[0].id);
      }

      const summaries = await Promise.allSettled(
        prodRes.items.slice(0, 20).map((p) => inventoryApi.getSummary(p.id))
      );
      const slots: TwinSlot[] = [];
      summaries.forEach((s) => {
        if (s.status !== 'fulfilled') return;
        const prod = prodRes.items.find((p) => p.id === s.value.productId);
        if (!prod) return;
        s.value.warehouses.forEach((item) => {
          slots.push({
            id: item.id,
            productId: prod.id,
            sku: prod.sku,
            productName: prod.name,
            warehouseId: item.warehouseId,
            availableQty: item.availableQty,
            reservedQty: item.reservedQty,
            reorderThreshold: item.reorderThreshold,
          });
        });
      });
      setAllSlots(slots);
    } catch (err) {
      setError(extractApiError(err).message);
    } finally {
      setLoading(false);
    }
  }, [activeWhId]);

  useEffect(() => {
    void loadData();
  }, [loadData]);

  const activeWarehouse = warehouses.find((w) => w.id === activeWhId) ?? null;
  const twinSlots = useMemo(
    () => (activeWhId ? allSlots.filter((s) => s.warehouseId === activeWhId) : allSlots),
    [allSlots, activeWhId]
  );

  const handleCreateWarehouse = async (e: React.FormEvent) => {
    e.preventDefault();
    setSaving(true);
    try {
      const created = await warehouseApi.create({
        code: whForm.code.trim(),
        name: whForm.name.trim(),
        location: whForm.location.trim(),
      });
      toast.success('Warehouse created', created.code);
      setCreateOpen(false);
      setWhForm({ code: '', name: '', location: '' });
      setActiveWhId(created.id);
      await loadData();
    } catch (err) {
      toast.error('Failed to create warehouse', extractApiError(err).message);
    } finally {
      setSaving(false);
    }
  };

  const handleQuickAdjust = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedSlot) return;
    setSaving(true);
    try {
      await inventoryApi.adjust({
        productId: selectedSlot.productId,
        warehouseId: selectedSlot.warehouseId,
        delta: Number(delta),
      });
      toast.success('Bay stock updated', `${selectedSlot.sku} (${Number(delta) >= 0 ? '+' : ''}${delta})`);
      setAdjOpen(false);
      await loadData();
    } catch (err) {
      toast.error('Stock adjustment failed', extractApiError(err).message);
    } finally {
      setSaving(false);
    }
  };

  return (
    <PageTransition>
      <PageHeader
        eyebrow="3D Digital Twin · Live PostgreSQL Stock"
        title="Warehouses & Rack Twin"
        subtitle="Select a facility, orbit 360° through the floor, and click any rack bay to inspect or adjust real inventory."
        actions={
          <>
            <button onClick={loadData} disabled={loading} className="btn-secondary text-xs">
              <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} /> Sync Twin
            </button>
            {canManage && (
              <button onClick={() => setCreateOpen(true)} className="btn-primary text-xs">
                <Plus className="h-3.5 w-3.5" /> Add Warehouse
              </button>
            )}
          </>
        }
      />

      {error && <ErrorBanner message={error} onRetry={loadData} className="mb-5" />}

      {/* Warehouse selector pills */}
      <div className="mb-5 flex flex-wrap gap-2.5">
        {warehouses.map((w) => {
          const count = allSlots.filter((s) => s.warehouseId === w.id).length;
          const active = w.id === activeWhId;
          return (
            <button
              key={w.id}
              onClick={() => {
                setActiveWhId(w.id);
                setSelectedSlot(null);
              }}
              className={`flex items-center gap-2.5 rounded-xl border px-4 py-2.5 text-left transition ${
                active
                  ? 'border-sf-orange/60 bg-sf-orange/15 text-white shadow-orange-glow'
                  : 'border-slate-400/15 bg-sf-charcoal/70 text-slate-300 hover:border-sf-cyan/40'
              }`}
            >
              <WarehouseIcon className={`h-4 w-4 ${active ? 'text-sf-orange' : 'text-sf-cyan'}`} />
              <div>
                <p className="text-xs font-semibold">{w.name}</p>
                <p className="flex items-center gap-1 font-mono text-[10px] text-slate-400">
                  <MapPin className="h-2.5 w-2.5" /> {w.location} · {count} bays
                </p>
              </div>
            </button>
          );
        })}
      </div>

      {loading && warehouses.length === 0 ? (
        <LoadingState label="Constructing 3D warehouse twin…" />
      ) : warehouses.length === 0 ? (
        <EmptyState
          title="No warehouses registered"
          description="Add a warehouse facility to launch its interactive 3D digital twin."
          action={
            canManage && (
              <button onClick={() => setCreateOpen(true)} className="btn-primary text-xs">
                <Plus className="h-3.5 w-3.5" /> Create Warehouse
              </button>
            )
          }
        />
      ) : (
        <div className="grid grid-cols-1 gap-6 xl:grid-cols-12">
          <div className="glass-panel p-4 xl:col-span-8">
            <div className="mb-3 flex flex-wrap items-center justify-between gap-2 text-xs">
              <div>
                <span className="font-display text-base font-semibold text-white">
                  {activeWarehouse?.name ?? 'Facility Floor'}
                </span>
                <span className="ml-2 font-mono text-[11px] text-sf-cyan">
                  {activeWarehouse?.code}
                </span>
              </div>
              <div className="flex items-center gap-3 text-[10px] uppercase tracking-wider text-slate-400">
                <span className="inline-flex items-center gap-1">
                  <span className="h-2 w-2 rounded-sm bg-emerald-400" /> Healthy
                </span>
                <span className="inline-flex items-center gap-1">
                  <span className="h-2 w-2 rounded-sm bg-sf-orange" /> Low Stock
                </span>
                <span className="inline-flex items-center gap-1">
                  <span className="h-2 w-2 rounded-sm bg-red-500" /> Out
                </span>
                <span className="inline-flex items-center gap-1">
                  <span className="h-2 w-2 rounded-sm bg-blue-400" /> Reserved Cap
                </span>
              </div>
            </div>

            <Suspense fallback={<LoadingState label="Loading 3D rack bays…" className="h-[460px]" />}>
              <WarehouseDigitalTwin
                slots={twinSlots}
                selectedSlotId={selectedSlot?.id}
                onSelectSlot={setSelectedSlot}
                heightClass="h-[460px]"
              />
            </Suspense>
            <p className="mt-2.5 text-[11px] text-slate-500">
              Drag to orbit 360° · Scroll to zoom · Right-drag to pan · Click any glowing rack bay
              to inspect live stock (up to 16 SKUs rendered per view for laptop performance).
            </p>
          </div>

          {/* Right Bay Inspector */}
          <div className="glass-panel flex flex-col gap-4 p-5 xl:col-span-4">
            <h2 className="font-display text-lg font-semibold text-white">Selected Storage Bay</h2>
            {selectedSlot ? (
              <>
                <div className="rounded-xl border border-sf-orange/30 bg-sf-graphite/80 p-4">
                  <div className="flex items-start justify-between gap-2">
                    <div>
                      <p className="font-mono text-xs text-sf-cyan">{selectedSlot.sku}</p>
                      <h3 className="mt-0.5 text-base font-semibold text-white">
                        {selectedSlot.productName}
                      </h3>
                    </div>
                    <StatusBadge
                      status={
                        selectedSlot.availableQty <= 0
                          ? 'OUT_OF_STOCK'
                          : selectedSlot.availableQty <= selectedSlot.reorderThreshold
                            ? 'LOW_STOCK'
                            : 'HEALTHY'
                      }
                    />
                  </div>
                  <div className="mt-4 grid grid-cols-3 gap-2 text-center">
                    <div className="rounded-lg border border-slate-400/10 bg-sf-obsidian/70 p-2.5">
                      <p className="font-mono text-[10px] text-slate-400">Available</p>
                      <p className="mt-0.5 font-display text-xl font-bold text-emerald-300 tabular-nums">
                        {selectedSlot.availableQty}
                      </p>
                    </div>
                    <div className="rounded-lg border border-slate-400/10 bg-sf-obsidian/70 p-2.5">
                      <p className="font-mono text-[10px] text-slate-400">Reserved</p>
                      <p className="mt-0.5 font-display text-xl font-bold text-blue-300 tabular-nums">
                        {selectedSlot.reservedQty}
                      </p>
                    </div>
                    <div className="rounded-lg border border-slate-400/10 bg-sf-obsidian/70 p-2.5">
                      <p className="font-mono text-[10px] text-slate-400">Threshold</p>
                      <p className="mt-0.5 font-display text-xl font-bold text-amber-300 tabular-nums">
                        {selectedSlot.reorderThreshold}
                      </p>
                    </div>
                  </div>
                </div>
                {canManage && (
                  <button
                    onClick={() => {
                      setDelta('10');
                      setAdjOpen(true);
                    }}
                    className="btn-primary w-full text-xs"
                  >
                    <SlidersHorizontal className="h-3.5 w-3.5" /> Quick Adjust This Bay
                  </button>
                )}
              </>
            ) : (
              <p className="rounded-xl border border-dashed border-slate-400/20 p-5 text-xs text-slate-400">
                Click any rack bay in the 3D warehouse floor or select an item from the list below.
              </p>
            )}

            <div className="flex-1 space-y-2 overflow-y-auto pt-1">
              <p className="font-mono text-[10px] uppercase tracking-wider text-slate-400">
                Facility Inventory Bays ({twinSlots.length})
              </p>
              {twinSlots.length === 0 && (
                <p className="text-xs text-slate-500">
                  No stock assigned yet. Visit <strong>Products & Stock</strong> to allocate units to{' '}
                  {activeWarehouse?.code} ({products.length} catalog SKUs available).
                </p>
              )}
              {twinSlots.map((slot) => (
                <button
                  key={slot.id}
                  onClick={() => setSelectedSlot(slot)}
                  className={`flex w-full items-center justify-between rounded-lg border px-3 py-2 text-left text-xs transition ${
                    selectedSlot?.id === slot.id
                      ? 'border-sf-orange/50 bg-sf-orange/10'
                      : 'border-slate-400/10 bg-sf-graphite/60 hover:border-sf-cyan/35'
                  }`}
                >
                  <div>
                    <p className="font-mono font-semibold text-white">{slot.sku}</p>
                    <p className="truncate text-[10px] text-slate-400">{slot.productName}</p>
                  </div>
                  <span className="font-mono font-semibold text-emerald-300 tabular-nums">
                    {slot.availableQty}
                  </span>
                </button>
              ))}
            </div>
          </div>
        </div>
      )}

      {/* Create Warehouse Modal */}
      <Modal
        open={createOpen}
        onClose={() => setCreateOpen(false)}
        title="Register Warehouse"
        size="md"
      >
        <form onSubmit={handleCreateWarehouse} className="space-y-4">
          <div>
            <label className="label-text">Warehouse Code</label>
            <input
              required
              value={whForm.code}
              onChange={(e) => setWhForm({ ...whForm, code: e.target.value })}
              className="input-field font-mono"
              placeholder="WH-MUM-01"
            />
          </div>
          <div>
            <label className="label-text">Facility Name</label>
            <input
              required
              value={whForm.name}
              onChange={(e) => setWhForm({ ...whForm, name: e.target.value })}
              className="input-field"
              placeholder="Mumbai Coastal Fulfillment Hub"
            />
          </div>
          <div>
            <label className="label-text">City / Location</label>
            <input
              required
              value={whForm.location}
              onChange={(e) => setWhForm({ ...whForm, location: e.target.value })}
              className="input-field"
              placeholder="Mumbai"
            />
          </div>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setCreateOpen(false)} className="btn-secondary text-xs">
              Cancel
            </button>
            <button type="submit" disabled={saving} className="btn-primary text-xs">
              {saving ? 'Creating…' : 'Create Warehouse'}
            </button>
          </div>
        </form>
      </Modal>

      {/* Quick Adjust Modal */}
      <Modal
        open={adjOpen}
        onClose={() => setAdjOpen(false)}
        title={`Adjust ${selectedSlot?.sku ?? ''}`}
        size="md"
      >
        <form onSubmit={handleQuickAdjust} className="space-y-4">
          <div>
            <label className="label-text">Delta (+/-)</label>
            <input
              required
              type="number"
              value={delta}
              onChange={(e) => setDelta(e.target.value)}
              className="input-field font-mono"
            />
          </div>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setAdjOpen(false)} className="btn-secondary text-xs">
              Cancel
            </button>
            <button type="submit" disabled={saving} className="btn-primary text-xs">
              {saving ? 'Saving…' : 'Update Stock'}
            </button>
          </div>
        </form>
      </Modal>
    </PageTransition>
  );
};
