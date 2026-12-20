import React, { Suspense, lazy, useCallback, useEffect, useMemo, useState } from 'react';
import { Edit3, Factory, PackagePlus, Plus, Power, PowerOff, Search } from 'lucide-react';
import { productApi, supplierApi } from '../api/services';
import { extractApiError } from '../api/http';
import type {
  AvailabilityStatus,
  Product,
  Supplier,
  SupplierProduct,
  SupplierStatus,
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
import { GlobeNode, resolveGeoCoords } from '../three/geo';
import { formatCurrency } from '../utils/format';

const GlobalSupplyGlobe = lazy(() =>
  import('../three/GlobalSupplyGlobe').then((m) => ({ default: m.GlobalSupplyGlobe }))
);

export const SuppliersPage: React.FC = () => {
  const { user } = useAuth();
  const toast = useToast();
  const canView = hasRole(user?.role, PERMISSIONS.viewSuppliers);
  const canManage = hasRole(user?.role, PERMISSIONS.manageSuppliers);

  const [suppliers, setSuppliers] = useState<Supplier[]>([]);
  const [products, setProducts] = useState<Product[]>([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [totalElements, setTotalElements] = useState(0);
  const [companyName, setCompanyName] = useState('');
  const [city, setCity] = useState('');
  const [status, setStatus] = useState<SupplierStatus | ''>('');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const [selected, setSelected] = useState<Supplier | null>(null);
  const [catalogue, setCatalogue] = useState<SupplierProduct[]>([]);
  const [catLoading, setCatLoading] = useState(false);

  const [supModal, setSupModal] = useState<{ open: boolean; editing?: Supplier }>({ open: false });
  const [supForm, setSupForm] = useState({
    supplierCode: '',
    companyName: '',
    contactPerson: '',
    email: '',
    phone: '',
    address: '',
    city: '',
    state: '',
    country: '',
    postalCode: '',
  });

  const [spModal, setSpModal] = useState<{ open: boolean; editing?: SupplierProduct }>({ open: false });
  const [spForm, setSpForm] = useState({
    productId: '',
    supplierSku: '',
    unitCost: '20.00',
    minimumOrderQuantity: '5',
    leadTimeDays: '3',
    availabilityStatus: 'AVAILABLE' as AvailabilityStatus,
  });
  const [saving, setSaving] = useState(false);

  const loadSuppliers = useCallback(async () => {
    if (!canView) return;
    setLoading(true);
    setError(null);
    try {
      const res = await supplierApi.list({
        companyName: companyName.trim() || undefined,
        city: city.trim() || undefined,
        status: status || undefined,
        page,
        size: 10,
        sortBy: 'createdAt',
        sortDir: 'desc',
      });
      setSuppliers(res.items);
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
  }, [canView, companyName, city, status, page, selected]);

  useEffect(() => {
    void loadSuppliers();
  }, [loadSuppliers]);

  useEffect(() => {
    if (!canManage) return;
    productApi
      .search({ active: true, size: 50 })
      .then((res) => setProducts(res.items))
      .catch(() => {});
  }, [canManage]);

  const loadCatalogue = useCallback(async (supplierId: string) => {
    setCatLoading(true);
    try {
      const items = await supplierApi.getCatalogue(supplierId);
      setCatalogue(items);
    } catch {
      setCatalogue([]);
    } finally {
      setCatLoading(false);
    }
  }, []);

  useEffect(() => {
    if (selected) void loadCatalogue(selected.id);
  }, [selected, loadCatalogue]);

  const globeNodes = useMemo<GlobeNode[]>(
    () =>
      suppliers.map((s) => {
        const coords = resolveGeoCoords(s.city, s.country, s.supplierCode);
        return {
          id: s.id,
          label: s.companyName,
          subtitle: `${s.supplierCode} · ${s.city}, ${s.country}`,
          kind: 'supplier',
          lat: coords.lat,
          lng: coords.lng,
          status: s.status,
        };
      }),
    [suppliers]
  );

  const openCreateSupplier = () => {
    setSupForm({
      supplierCode: '',
      companyName: '',
      contactPerson: '',
      email: '',
      phone: '',
      address: '',
      city: '',
      state: '',
      country: '',
      postalCode: '',
    });
    setSupModal({ open: true });
  };

  const openEditSupplier = (s: Supplier) => {
    setSupForm({
      supplierCode: s.supplierCode,
      companyName: s.companyName,
      contactPerson: s.contactPerson,
      email: s.email,
      phone: s.phone,
      address: s.address,
      city: s.city,
      state: s.state ?? '',
      country: s.country,
      postalCode: s.postalCode ?? '',
    });
    setSupModal({ open: true, editing: s });
  };

  const handleSaveSupplier = async (e: React.FormEvent) => {
    e.preventDefault();
    setSaving(true);
    try {
      if (supModal.editing) {
        const { supplierCode: _, ...rest } = supForm;
        const updated = await supplierApi.update(supModal.editing.id, rest);
        toast.success('Supplier updated', updated.companyName);
        setSelected(updated);
      } else {
        const created = await supplierApi.create(supForm);
        toast.success('Supplier registered', created.supplierCode);
        setSelected(created);
      }
      setSupModal({ open: false });
      await loadSuppliers();
    } catch (err) {
      toast.error('Failed to save supplier', extractApiError(err).message);
    } finally {
      setSaving(false);
    }
  };

  const toggleStatus = async (s: Supplier) => {
    try {
      const updated =
        s.status === 'ACTIVE'
          ? await supplierApi.deactivate(s.id)
          : await supplierApi.activate(s.id);
      toast.success(`Supplier ${updated.status.toLowerCase()}`, updated.companyName);
      if (selected?.id === updated.id) setSelected(updated);
      await loadSuppliers();
    } catch (err) {
      toast.error('Status update failed', extractApiError(err).message);
    }
  };

  const handleSaveSupplierProduct = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selected) return;
    setSaving(true);
    try {
      if (spModal.editing) {
        await supplierApi.updateProduct(selected.id, spModal.editing.id, {
          unitCost: Number(spForm.unitCost),
          minimumOrderQuantity: Number(spForm.minimumOrderQuantity),
          leadTimeDays: Number(spForm.leadTimeDays),
          availabilityStatus: spForm.availabilityStatus,
        });
        toast.success('Catalogue item updated', spModal.editing.supplierSku);
      } else {
        await supplierApi.addProduct(selected.id, {
          productId: spForm.productId,
          supplierSku: spForm.supplierSku.trim(),
          unitCost: Number(spForm.unitCost),
          minimumOrderQuantity: Number(spForm.minimumOrderQuantity),
          leadTimeDays: Number(spForm.leadTimeDays),
          availabilityStatus: spForm.availabilityStatus,
        });
        toast.success('Product added to catalogue', spForm.supplierSku);
      }
      setSpModal({ open: false });
      await loadCatalogue(selected.id);
    } catch (err) {
      toast.error('Catalogue update failed', extractApiError(err).message);
    } finally {
      setSaving(false);
    }
  };

  if (!canView) {
    return (
      <PageTransition>
        <PageHeader title="Suppliers" />
        <AccessNotice roleRequired="ADMIN, PROCUREMENT_MANAGER, PROCUREMENT_OFFICER, or WAREHOUSE_MANAGER" />
      </PageTransition>
    );
  }

  return (
    <PageTransition>
      <PageHeader
        eyebrow="Supplier Service · Port 8085"
        title="Suppliers & Global Network"
        subtitle="Manage vendor profiles, product catalogues, and inspect global origin corridors on the 3D globe."
        actions={
          canManage && (
            <button onClick={openCreateSupplier} className="btn-primary text-xs">
              <Plus className="h-3.5 w-3.5" /> Register Supplier
            </button>
          )
        }
      />

      {error && <ErrorBanner message={error} onRetry={loadSuppliers} className="mb-5" />}

      <div className="grid grid-cols-1 gap-6 xl:grid-cols-12">
        <div className="space-y-5 xl:col-span-7">
          <div className="glass-panel p-5">
            <div className="mb-4 flex flex-wrap items-center gap-2.5">
              <div className="relative min-w-[160px] flex-1">
                <Search className="pointer-events-none absolute left-3 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-slate-500" />
                <input
                  value={companyName}
                  onChange={(e) => {
                    setCompanyName(e.target.value);
                    setPage(0);
                  }}
                  placeholder="Company name…"
                  className="input-field pl-8 text-xs"
                />
              </div>
              <input
                value={city}
                onChange={(e) => {
                  setCity(e.target.value);
                  setPage(0);
                }}
                placeholder="City…"
                className="input-field w-32 text-xs"
              />
              <select
                value={status}
                onChange={(e) => {
                  setStatus(e.target.value as SupplierStatus | '');
                  setPage(0);
                }}
                className="input-field w-auto text-xs"
              >
                <option value="">All Status</option>
                <option value="ACTIVE">ACTIVE</option>
                <option value="INACTIVE">INACTIVE</option>
                <option value="SUSPENDED">SUSPENDED</option>
              </select>
            </div>

            {loading ? (
              <LoadingState label="Loading suppliers…" />
            ) : suppliers.length === 0 ? (
              <EmptyState
                icon={<Factory className="h-6 w-6" />}
                title="No suppliers found"
                description="Register a supplier to build your procurement network."
              />
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full text-left text-xs">
                  <thead className="border-b border-slate-400/10 font-mono text-[10px] uppercase tracking-wider text-slate-400">
                    <tr>
                      <th className="py-2 pr-3">Code</th>
                      <th className="py-2 pr-3">Company</th>
                      <th className="py-2 pr-3">Location</th>
                      <th className="py-2 pr-3">Status</th>
                      {canManage && <th className="py-2 text-right">Actions</th>}
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-400/10">
                    {suppliers.map((s) => (
                      <tr
                        key={s.id}
                        onClick={() => setSelected(s)}
                        className={`cursor-pointer transition ${
                          selected?.id === s.id ? 'bg-sf-orange/10' : 'hover:bg-slate-800/35'
                        }`}
                      >
                        <td className="py-2.5 pr-3 font-mono font-semibold text-sf-cyan">
                          {s.supplierCode}
                        </td>
                        <td className="py-2.5 pr-3">
                          <p className="font-medium text-white">{s.companyName}</p>
                          <p className="text-[10px] text-slate-400">{s.contactPerson}</p>
                        </td>
                        <td className="py-2.5 pr-3 text-slate-300">
                          {s.city}, {s.country}
                        </td>
                        <td className="py-2.5 pr-3">
                          <StatusBadge status={s.status} />
                        </td>
                        {canManage && (
                          <td className="py-2.5 text-right" onClick={(e) => e.stopPropagation()}>
                            <div className="inline-flex items-center gap-1">
                              <button
                                onClick={() => openEditSupplier(s)}
                                className="rounded p-1.5 text-slate-400 hover:bg-slate-800 hover:text-white"
                                title="Edit"
                              >
                                <Edit3 className="h-3.5 w-3.5" />
                              </button>
                              <button
                                onClick={() => toggleStatus(s)}
                                className="rounded p-1.5 text-slate-400 hover:bg-slate-800 hover:text-white"
                                title={s.status === 'ACTIVE' ? 'Deactivate' : 'Activate'}
                              >
                                {s.status === 'ACTIVE' ? (
                                  <PowerOff className="h-3.5 w-3.5 text-amber-300" />
                                ) : (
                                  <Power className="h-3.5 w-3.5 text-emerald-300" />
                                )}
                              </button>
                            </div>
                          </td>
                        )}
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

          {/* Supplier Product Catalogue */}
          {selected && (
            <div className="glass-panel p-5">
              <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
                <div>
                  <h3 className="font-display text-base font-semibold text-white">
                    {selected.companyName} — Product Catalogue
                  </h3>
                  <p className="text-xs text-slate-400">
                    {selected.email} · {selected.phone}
                  </p>
                </div>
                {canManage && (
                  <button
                    onClick={() => {
                      setSpForm({
                        productId: products[0]?.id ?? '',
                        supplierSku: '',
                        unitCost: '20.00',
                        minimumOrderQuantity: '5',
                        leadTimeDays: '3',
                        availabilityStatus: 'AVAILABLE',
                      });
                      setSpModal({ open: true });
                    }}
                    disabled={products.length === 0}
                    className="btn-secondary text-xs"
                  >
                    <PackagePlus className="h-3.5 w-3.5" /> Add SKU
                  </button>
                )}
              </div>

              {catLoading ? (
                <LoadingState label="Loading catalogue…" className="py-8" />
              ) : catalogue.length === 0 ? (
                <p className="py-6 text-center text-xs text-slate-400">
                  No products mapped to this supplier yet.
                </p>
              ) : (
                <div className="space-y-2 text-xs">
                  {catalogue.map((sp) => (
                    <div
                      key={sp.id}
                      className="flex flex-wrap items-center justify-between gap-3 rounded-lg border border-slate-400/10 bg-sf-graphite/70 px-3.5 py-2.5"
                    >
                      <div>
                        <p className="font-mono font-semibold text-white">{sp.supplierSku}</p>
                        <p className="text-[10px] text-slate-400">
                          MOQ: {sp.minimumOrderQuantity} · Lead time: {sp.leadTimeDays}d
                        </p>
                      </div>
                      <div className="flex items-center gap-3">
                        <span className="font-mono font-semibold text-emerald-300 tabular-nums">
                          {formatCurrency(sp.unitCost)}
                        </span>
                        <StatusBadge status={sp.availabilityStatus} />
                        {canManage && (
                          <button
                            onClick={() => {
                              setSpForm({
                                productId: sp.productId,
                                supplierSku: sp.supplierSku,
                                unitCost: String(sp.unitCost),
                                minimumOrderQuantity: String(sp.minimumOrderQuantity),
                                leadTimeDays: String(sp.leadTimeDays),
                                availabilityStatus: sp.availabilityStatus,
                              });
                              setSpModal({ open: true, editing: sp });
                            }}
                            className="rounded p-1 text-slate-400 hover:bg-slate-800 hover:text-white"
                          >
                            <Edit3 className="h-3.5 w-3.5" />
                          </button>
                        )}
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </div>
          )}
        </div>

        {/* Right 3D Globe */}
        <div className="glass-panel p-5 xl:col-span-5">
          <h3 className="font-display text-base font-semibold text-white">Supplier Origin Globe</h3>
          <p className="mb-3 text-xs text-slate-400">
            Click a cyan node to focus a supplier (city-level approximate coordinates).
          </p>
          <Suspense fallback={<LoadingState label="Loading 3D Globe…" className="h-[420px]" />}>
            <GlobalSupplyGlobe
              nodes={globeNodes}
              selectedId={selected?.id}
              onSelectNode={(n) => {
                const found = suppliers.find((s) => s.id === n.id);
                if (found) setSelected(found);
              }}
              heightClass="h-[420px]"
            />
          </Suspense>
        </div>
      </div>

      {/* Supplier Modal */}
      <Modal
        open={supModal.open}
        onClose={() => setSupModal({ open: false })}
        title={supModal.editing ? `Edit ${supModal.editing.supplierCode}` : 'Register Supplier'}
      >
        <form onSubmit={handleSaveSupplier} className="grid grid-cols-1 gap-3.5 sm:grid-cols-2">
          {!supModal.editing && (
            <div>
              <label className="label-text">Supplier Code</label>
              <input
                required
                value={supForm.supplierCode}
                onChange={(e) => setSupForm({ ...supForm, supplierCode: e.target.value })}
                className="input-field font-mono"
                placeholder="SUP-001"
              />
            </div>
          )}
          <div>
            <label className="label-text">Company Name</label>
            <input
              required
              value={supForm.companyName}
              onChange={(e) => setSupForm({ ...supForm, companyName: e.target.value })}
              className="input-field"
            />
          </div>
          <div>
            <label className="label-text">Contact Person</label>
            <input
              required
              value={supForm.contactPerson}
              onChange={(e) => setSupForm({ ...supForm, contactPerson: e.target.value })}
              className="input-field"
            />
          </div>
          <div>
            <label className="label-text">Email</label>
            <input
              required
              type="email"
              value={supForm.email}
              onChange={(e) => setSupForm({ ...supForm, email: e.target.value })}
              className="input-field"
            />
          </div>
          <div>
            <label className="label-text">Phone</label>
            <input
              required
              value={supForm.phone}
              onChange={(e) => setSupForm({ ...supForm, phone: e.target.value })}
              className="input-field"
            />
          </div>
          <div>
            <label className="label-text">Address</label>
            <input
              required
              value={supForm.address}
              onChange={(e) => setSupForm({ ...supForm, address: e.target.value })}
              className="input-field"
            />
          </div>
          <div>
            <label className="label-text">City</label>
            <input
              required
              value={supForm.city}
              onChange={(e) => setSupForm({ ...supForm, city: e.target.value })}
              className="input-field"
            />
          </div>
          <div>
            <label className="label-text">Country</label>
            <input
              required
              value={supForm.country}
              onChange={(e) => setSupForm({ ...supForm, country: e.target.value })}
              className="input-field"
            />
          </div>
          <div className="flex justify-end gap-2 pt-2 sm:col-span-2">
            <button type="button" onClick={() => setSupModal({ open: false })} className="btn-secondary text-xs">
              Cancel
            </button>
            <button type="submit" disabled={saving} className="btn-primary text-xs">
              {saving ? 'Saving…' : 'Save Supplier'}
            </button>
          </div>
        </form>
      </Modal>

      {/* Supplier Product Modal */}
      <Modal
        open={spModal.open}
        onClose={() => setSpModal({ open: false })}
        title={spModal.editing ? `Update ${spModal.editing.supplierSku}` : 'Add Catalogue Product'}
        size="md"
      >
        <form onSubmit={handleSaveSupplierProduct} className="space-y-4">
          {!spModal.editing && (
            <>
              <div>
                <label className="label-text">Catalog Product</label>
                <select
                  required
                  value={spForm.productId}
                  onChange={(e) => setSpForm({ ...spForm, productId: e.target.value })}
                  className="input-field"
                >
                  {products.map((p) => (
                    <option key={p.id} value={p.id}>
                      {p.sku} — {p.name}
                    </option>
                  ))}
                </select>
              </div>
              <div>
                <label className="label-text">Supplier SKU</label>
                <input
                  required
                  value={spForm.supplierSku}
                  onChange={(e) => setSpForm({ ...spForm, supplierSku: e.target.value })}
                  className="input-field font-mono"
                />
              </div>
            </>
          )}
          <div className="grid grid-cols-3 gap-3">
            <div>
              <label className="label-text">Unit Cost</label>
              <input
                required
                type="number"
                step="0.01"
                min="0"
                value={spForm.unitCost}
                onChange={(e) => setSpForm({ ...spForm, unitCost: e.target.value })}
                className="input-field font-mono"
              />
            </div>
            <div>
              <label className="label-text">MOQ</label>
              <input
                required
                type="number"
                min={1}
                value={spForm.minimumOrderQuantity}
                onChange={(e) => setSpForm({ ...spForm, minimumOrderQuantity: e.target.value })}
                className="input-field font-mono"
              />
            </div>
            <div>
              <label className="label-text">Lead (Days)</label>
              <input
                required
                type="number"
                min={0}
                value={spForm.leadTimeDays}
                onChange={(e) => setSpForm({ ...spForm, leadTimeDays: e.target.value })}
                className="input-field font-mono"
              />
            </div>
          </div>
          <div>
            <label className="label-text">Availability</label>
            <select
              value={spForm.availabilityStatus}
              onChange={(e) =>
                setSpForm({ ...spForm, availabilityStatus: e.target.value as AvailabilityStatus })
              }
              className="input-field"
            >
              <option value="AVAILABLE">AVAILABLE</option>
              <option value="OUT_OF_STOCK">OUT_OF_STOCK</option>
              <option value="DISCONTINUED">DISCONTINUED</option>
            </select>
          </div>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setSpModal({ open: false })} className="btn-secondary text-xs">
              Cancel
            </button>
            <button type="submit" disabled={saving} className="btn-primary text-xs">
              {saving ? 'Saving…' : 'Save SKU'}
            </button>
          </div>
        </form>
      </Modal>
    </PageTransition>
  );
};
