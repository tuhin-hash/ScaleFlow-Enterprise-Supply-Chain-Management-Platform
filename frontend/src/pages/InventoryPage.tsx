import React, { Suspense, lazy, useCallback, useEffect, useState } from 'react';
import {
  Boxes,
  Edit3,
  FolderPlus,
  Plus,
  PowerOff,
  Search,
  SlidersHorizontal,
} from 'lucide-react';
import { categoryApi, inventoryApi, productApi, warehouseApi } from '../api/services';
import { extractApiError } from '../api/http';
import type {
  Category,
  Product,
  ProductInventorySummary,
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
import { formatCurrency } from '../utils/format';

const InventoryShowcase3D = lazy(() =>
  import('../three/InventoryShowcase3D').then((m) => ({ default: m.InventoryShowcase3D }))
);

export const InventoryPage: React.FC = () => {
  const { user } = useAuth();
  const toast = useToast();
  const canManage = hasRole(user?.role, PERMISSIONS.manageCatalog);

  const [categories, setCategories] = useState<Category[]>([]);
  const [warehouses, setWarehouses] = useState<Warehouse[]>([]);
  const [products, setProducts] = useState<Product[]>([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [totalElements, setTotalElements] = useState(0);
  const [query, setQuery] = useState('');
  const [categoryId, setCategoryId] = useState('');
  const [activeFilter, setActiveFilter] = useState<string>('');
  const [sortBy, setSortBy] = useState<'createdAt' | 'name' | 'sku' | 'unitPrice'>('createdAt');
  const [sortDir, setSortDir] = useState<'asc' | 'desc'>('desc');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const [selected, setSelected] = useState<Product | null>(null);
  const [summary, setSummary] = useState<ProductInventorySummary | null>(null);
  const [summaryLoading, setSummaryLoading] = useState(false);

  // Modals
  const [prodModal, setProdModal] = useState<{ open: boolean; editing?: Product }>({ open: false });
  const [catModal, setCatModal] = useState(false);
  const [adjModal, setAdjModal] = useState(false);

  // Forms
  const [pForm, setPForm] = useState({ sku: '', name: '', description: '', categoryId: '', unitPrice: '45.00', active: true });
  const [cForm, setCForm] = useState({ code: '', name: '', description: '' });
  const [aForm, setAForm] = useState({ warehouseId: '', delta: '25', reorderThreshold: '15' });
  const [saving, setSaving] = useState(false);

  const loadMeta = useCallback(async () => {
    const [cats, whs] = await Promise.allSettled([categoryApi.list(), warehouseApi.list()]);
    if (cats.status === 'fulfilled') setCategories(cats.value);
    if (whs.status === 'fulfilled') setWarehouses(whs.value);
  }, []);

  const loadProducts = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const res = await productApi.search({
        query: query.trim() || undefined,
        categoryId: categoryId || undefined,
        active: activeFilter === '' ? undefined : activeFilter === 'true',
        page,
        size: 10,
        sortBy,
        sortDir,
      });
      setProducts(res.items);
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
  }, [query, categoryId, activeFilter, page, sortBy, sortDir, selected]);

  useEffect(() => {
    void loadMeta();
  }, [loadMeta]);

  useEffect(() => {
    void loadProducts();
  }, [loadProducts]);

  const loadSummary = useCallback(async (productId: string) => {
    setSummaryLoading(true);
    try {
      const data = await inventoryApi.getSummary(productId);
      setSummary(data);
    } catch {
      setSummary(null);
    } finally {
      setSummaryLoading(false);
    }
  }, []);

  useEffect(() => {
    if (selected) void loadSummary(selected.id);
  }, [selected, loadSummary]);

  const openCreateProduct = () => {
    setPForm({
      sku: '',
      name: '',
      description: '',
      categoryId: categories[0]?.id ?? '',
      unitPrice: '49.99',
      active: true,
    });
    setProdModal({ open: true });
  };

  const openEditProduct = (p: Product) => {
    setPForm({
      sku: p.sku,
      name: p.name,
      description: p.description ?? '',
      categoryId: p.categoryId,
      unitPrice: String(p.unitPrice),
      active: p.active,
    });
    setProdModal({ open: true, editing: p });
  };

  const handleSaveProduct = async (e: React.FormEvent) => {
    e.preventDefault();
    setSaving(true);
    try {
      if (prodModal.editing) {
        const updated = await productApi.update(prodModal.editing.id, {
          name: pForm.name.trim(),
          description: pForm.description.trim() || undefined,
          categoryId: pForm.categoryId,
          unitPrice: Number(pForm.unitPrice),
          active: pForm.active,
        });
        toast.success('Product updated', updated.sku);
        setSelected(updated);
      } else {
        const created = await productApi.create({
          sku: pForm.sku.trim(),
          name: pForm.name.trim(),
          description: pForm.description.trim() || undefined,
          categoryId: pForm.categoryId,
          unitPrice: Number(pForm.unitPrice),
        });
        toast.success('Product created', created.sku);
        setSelected(created);
      }
      setProdModal({ open: false });
      await loadProducts();
    } catch (err) {
      toast.error('Product save failed', extractApiError(err).message);
    } finally {
      setSaving(false);
    }
  };

  const handleDeactivate = async (p: Product) => {
    try {
      await productApi.deactivate(p.id);
      toast.success('Product deactivated', p.sku);
      await loadProducts();
    } catch (err) {
      toast.error('Deactivation failed', extractApiError(err).message);
    }
  };

  const handleCreateCategory = async (e: React.FormEvent) => {
    e.preventDefault();
    setSaving(true);
    try {
      const cat = await categoryApi.create({
        code: cForm.code.trim(),
        name: cForm.name.trim(),
        description: cForm.description.trim() || undefined,
      });
      toast.success('Category created', cat.name);
      setCatModal(false);
      setCForm({ code: '', name: '', description: '' });
      await loadMeta();
    } catch (err) {
      toast.error('Category creation failed', extractApiError(err).message);
    } finally {
      setSaving(false);
    }
  };

  const handleAdjustStock = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selected) return;
    setSaving(true);
    try {
      await inventoryApi.adjust({
        productId: selected.id,
        warehouseId: aForm.warehouseId,
        delta: Number(aForm.delta),
        reorderThreshold: aForm.reorderThreshold !== '' ? Number(aForm.reorderThreshold) : undefined,
      });
      toast.success('Stock adjusted', `Updated ${selected.sku}`);
      setAdjModal(false);
      await loadSummary(selected.id);
    } catch (err) {
      toast.error('Stock adjustment failed', extractApiError(err).message);
    } finally {
      setSaving(false);
    }
  };

  const totalThreshold =
    summary?.warehouses?.reduce((acc, w) => Math.max(acc, w.reorderThreshold), 15) ?? 15;
  const isLowStock = Boolean(
    summary && summary.warehouses.some((w) => w.availableQty <= w.reorderThreshold)
  );

  return (
    <PageTransition>
      <PageHeader
        eyebrow="Inventory Service · Port 8082"
        title="Products & Stock Intelligence"
        subtitle="Manage SKUs, categories, and optimistic-locked stock levels with an interactive 3D containment pod."
        actions={
          canManage && (
            <>
              <button onClick={() => setCatModal(true)} className="btn-secondary text-xs">
                <FolderPlus className="h-3.5 w-3.5" /> New Category
              </button>
              <button
                onClick={openCreateProduct}
                disabled={categories.length === 0}
                className="btn-primary text-xs"
                title={categories.length === 0 ? 'Create a category first' : undefined}
              >
                <Plus className="h-3.5 w-3.5" /> New Product
              </button>
            </>
          )
        }
      />

      {error && <ErrorBanner message={error} onRetry={loadProducts} className="mb-5" />}

      <div className="grid grid-cols-1 gap-6 xl:grid-cols-12">
        {/* Left Table */}
        <div className="glass-panel p-5 xl:col-span-8">
          <div className="mb-4 flex flex-wrap items-center gap-3">
            <div className="relative min-w-[200px] flex-1">
              <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-500" />
              <input
                type="text"
                value={query}
                onChange={(e) => {
                  setQuery(e.target.value);
                  setPage(0);
                }}
                placeholder="Search SKU or product name…"
                className="input-field pl-9 text-xs"
              />
            </div>
            <select
              value={categoryId}
              onChange={(e) => {
                setCategoryId(e.target.value);
                setPage(0);
              }}
              className="input-field w-auto text-xs"
            >
              <option value="">All Categories</option>
              {categories.map((c) => (
                <option key={c.id} value={c.id}>
                  {c.name}
                </option>
              ))}
            </select>
            <select
              value={activeFilter}
              onChange={(e) => {
                setActiveFilter(e.target.value);
                setPage(0);
              }}
              className="input-field w-auto text-xs"
            >
              <option value="">All Statuses</option>
              <option value="true">Active</option>
              <option value="false">Inactive</option>
            </select>
            <select
              value={`${sortBy}:${sortDir}`}
              onChange={(e) => {
                const [f, d] = e.target.value.split(':') as [typeof sortBy, typeof sortDir];
                setSortBy(f);
                setSortDir(d);
              }}
              className="input-field w-auto text-xs"
            >
              <option value="createdAt:desc">Newest</option>
              <option value="name:asc">Name A–Z</option>
              <option value="unitPrice:asc">Price Low–High</option>
              <option value="unitPrice:desc">Price High–Low</option>
              <option value="sku:asc">SKU A–Z</option>
            </select>
          </div>

          {loading ? (
            <LoadingState label="Loading product catalog…" />
          ) : products.length === 0 ? (
            <EmptyState
              icon={<Boxes className="h-6 w-6" />}
              title="No products found"
              description="Adjust your filters or create your first SKU to populate the catalog."
            />
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full text-left text-xs">
                <thead className="border-b border-slate-400/10 font-mono text-[10px] uppercase tracking-wider text-slate-400">
                  <tr>
                    <th className="py-2.5 pr-4">SKU</th>
                    <th className="py-2.5 pr-4">Product</th>
                    <th className="py-2.5 pr-4">Category</th>
                    <th className="py-2.5 pr-4">Unit Price</th>
                    <th className="py-2.5 pr-4">Status</th>
                    {canManage && <th className="py-2.5 text-right">Actions</th>}
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-400/10">
                  {products.map((p) => {
                    const isSel = selected?.id === p.id;
                    return (
                      <tr
                        key={p.id}
                        onClick={() => setSelected(p)}
                        className={`cursor-pointer transition ${
                          isSel ? 'bg-sf-orange/10' : 'hover:bg-slate-800/40'
                        }`}
                      >
                        <td className="py-3 pr-4 font-mono font-semibold text-sf-cyan">{p.sku}</td>
                        <td className="py-3 pr-4">
                          <p className="font-medium text-white">{p.name}</p>
                        </td>
                        <td className="py-3 pr-4 text-slate-400">{p.categoryName}</td>
                        <td className="py-3 pr-4 font-mono text-slate-100 tabular-nums">
                          {formatCurrency(p.unitPrice)}
                        </td>
                        <td className="py-3 pr-4">
                          <StatusBadge status={p.active ? 'ACTIVE' : 'INACTIVE'} />
                        </td>
                        {canManage && (
                          <td
                            className="py-3 text-right"
                            onClick={(e) => e.stopPropagation()}
                          >
                            <div className="inline-flex items-center gap-1">
                              <button
                                onClick={() => openEditProduct(p)}
                                className="rounded p-1.5 text-slate-400 hover:bg-slate-800 hover:text-white"
                                title="Edit product"
                              >
                                <Edit3 className="h-3.5 w-3.5" />
                              </button>
                              {p.active && (
                                <button
                                  onClick={() => handleDeactivate(p)}
                                  className="rounded p-1.5 text-slate-400 hover:bg-red-500/20 hover:text-red-300"
                                  title="Deactivate"
                                >
                                  <PowerOff className="h-3.5 w-3.5" />
                                </button>
                              )}
                            </div>
                          </td>
                        )}
                      </tr>
                    );
                  })}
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

        {/* Right 3D Stock Pod Inspector */}
        <div className="glass-panel flex flex-col gap-4 p-5 xl:col-span-4">
          {selected ? (
            <>
              <div className="flex items-start justify-between gap-2">
                <div>
                  <p className="font-mono text-[10px] uppercase tracking-widest text-sf-cyan">
                    {selected.sku}
                  </p>
                  <h2 className="font-display text-lg font-bold text-white">{selected.name}</h2>
                  <p className="mt-0.5 text-xs text-slate-400">{selected.categoryName}</p>
                </div>
                {isLowStock && <StatusBadge status="LOW_STOCK" />}
              </div>

              <Suspense fallback={<LoadingState label="Rendering 3D pod…" className="h-[240px]" />}>
                <InventoryShowcase3D
                  available={summary?.totalAvailable ?? 0}
                  reserved={summary?.totalReserved ?? 0}
                  threshold={totalThreshold}
                  sku={selected.sku}
                />
              </Suspense>

              <div className="grid grid-cols-2 gap-3">
                <div className="rounded-lg border border-slate-400/15 bg-sf-graphite/80 p-3">
                  <p className="font-mono text-[10px] uppercase text-slate-400">Available</p>
                  <p className="mt-1 font-display text-2xl font-bold text-emerald-300 tabular-nums">
                    {summaryLoading ? '…' : (summary?.totalAvailable ?? 0)}
                  </p>
                </div>
                <div className="rounded-lg border border-slate-400/15 bg-sf-graphite/80 p-3">
                  <p className="font-mono text-[10px] uppercase text-slate-400">Reserved</p>
                  <p className="mt-1 font-display text-2xl font-bold text-sf-cyan tabular-nums">
                    {summaryLoading ? '…' : (summary?.totalReserved ?? 0)}
                  </p>
                </div>
              </div>

              <div className="space-y-2">
                <p className="font-mono text-[10px] uppercase tracking-wider text-slate-400">
                  Warehouse Allocations
                </p>
                {(summary?.warehouses ?? []).length === 0 ? (
                  <p className="rounded-lg border border-dashed border-slate-400/15 p-3 text-xs text-slate-500">
                    No stock rows assigned to warehouses yet.
                  </p>
                ) : (
                  summary?.warehouses.map((row) => {
                    const wh = warehouses.find((w) => w.id === row.warehouseId);
                    return (
                      <div
                        key={row.id}
                        className="flex items-center justify-between rounded-lg border border-slate-400/10 bg-sf-graphite/60 px-3 py-2 text-xs"
                      >
                        <div>
                          <p className="font-medium text-slate-200">
                            {wh ? `${wh.name} (${wh.code})` : row.warehouseId.slice(0, 8)}
                          </p>
                          <p className="text-[10px] text-slate-500">
                            Threshold: {row.reorderThreshold} · v{row.version}
                          </p>
                        </div>
                        <div className="text-right font-mono tabular-nums">
                          <span className="font-semibold text-emerald-300">{row.availableQty}</span>
                          <span className="text-slate-500"> / </span>
                          <span className="text-sf-cyan">{row.reservedQty}</span>
                        </div>
                      </div>
                    );
                  })
                )}
              </div>

              {canManage && (
                <button
                  onClick={() => {
                    setAForm({
                      warehouseId: warehouses[0]?.id ?? '',
                      delta: '25',
                      reorderThreshold: '15',
                    });
                    setAdjModal(true);
                  }}
                  disabled={warehouses.length === 0}
                  className="btn-primary mt-auto w-full text-xs"
                >
                  <SlidersHorizontal className="h-3.5 w-3.5" /> Adjust Stock Level
                </button>
              )}
            </>
          ) : (
            <EmptyState
              title="Select a product"
              description="Click any SKU in the table to inspect its live 3D stock pod."
            />
          )}
        </div>
      </div>

      {/* Create / Edit Product Modal */}
      <Modal
        open={prodModal.open}
        onClose={() => setProdModal({ open: false })}
        title={prodModal.editing ? `Edit ${prodModal.editing.sku}` : 'Create Product'}
        subtitle="Persisted in scaleflow_inventory PostgreSQL database."
      >
        <form onSubmit={handleSaveProduct} className="space-y-4">
          {!prodModal.editing && (
            <div>
              <label className="label-text">SKU</label>
              <input
                required
                value={pForm.sku}
                onChange={(e) => setPForm({ ...pForm, sku: e.target.value })}
                className="input-field font-mono"
                placeholder="VALVE-3000"
              />
            </div>
          )}
          <div>
            <label className="label-text">Name</label>
            <input
              required
              value={pForm.name}
              onChange={(e) => setPForm({ ...pForm, name: e.target.value })}
              className="input-field"
              placeholder="High-Pressure Control Valve"
            />
          </div>
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <div>
              <label className="label-text">Category</label>
              <select
                required
                value={pForm.categoryId}
                onChange={(e) => setPForm({ ...pForm, categoryId: e.target.value })}
                className="input-field"
              >
                {categories.map((c) => (
                  <option key={c.id} value={c.id}>
                    {c.name}
                  </option>
                ))}
              </select>
            </div>
            <div>
              <label className="label-text">Unit Price (USD)</label>
              <input
                required
                type="number"
                step="0.01"
                min="0"
                value={pForm.unitPrice}
                onChange={(e) => setPForm({ ...pForm, unitPrice: e.target.value })}
                className="input-field font-mono"
              />
            </div>
          </div>
          <div>
            <label className="label-text">Description</label>
            <textarea
              rows={2}
              value={pForm.description}
              onChange={(e) => setPForm({ ...pForm, description: e.target.value })}
              className="input-field"
            />
          </div>
          {prodModal.editing && (
            <label className="flex items-center gap-2 text-xs text-slate-300">
              <input
                type="checkbox"
                checked={pForm.active}
                onChange={(e) => setPForm({ ...pForm, active: e.target.checked })}
                className="accent-sf-orange"
              />
              Product active
            </label>
          )}
          <div className="flex justify-end gap-2 pt-2">
            <button type="button" onClick={() => setProdModal({ open: false })} className="btn-secondary text-xs">
              Cancel
            </button>
            <button type="submit" disabled={saving} className="btn-primary text-xs">
              {saving ? 'Saving…' : 'Save Product'}
            </button>
          </div>
        </form>
      </Modal>

      {/* Category Modal */}
      <Modal
        open={catModal}
        onClose={() => setCatModal(false)}
        title="Create Product Category"
        size="md"
      >
        <form onSubmit={handleCreateCategory} className="space-y-4">
          <div>
            <label className="label-text">Code</label>
            <input
              required
              value={cForm.code}
              onChange={(e) => setCForm({ ...cForm, code: e.target.value })}
              className="input-field font-mono"
              placeholder="HYDRAULICS"
            />
          </div>
          <div>
            <label className="label-text">Name</label>
            <input
              required
              value={cForm.name}
              onChange={(e) => setCForm({ ...cForm, name: e.target.value })}
              className="input-field"
              placeholder="Industrial Hydraulics"
            />
          </div>
          <div>
            <label className="label-text">Description</label>
            <input
              value={cForm.description}
              onChange={(e) => setCForm({ ...cForm, description: e.target.value })}
              className="input-field"
            />
          </div>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setCatModal(false)} className="btn-secondary text-xs">
              Cancel
            </button>
            <button type="submit" disabled={saving} className="btn-primary text-xs">
              {saving ? 'Creating…' : 'Create Category'}
            </button>
          </div>
        </form>
      </Modal>

      {/* Stock Adjustment Modal */}
      <Modal
        open={adjModal}
        onClose={() => setAdjModal(false)}
        title={`Adjust Stock — ${selected?.sku ?? ''}`}
        subtitle="Uses optimistic locking (@Version) and triggers low-stock Kafka event if below threshold."
        size="md"
      >
        <form onSubmit={handleAdjustStock} className="space-y-4">
          <div>
            <label className="label-text">Warehouse</label>
            <select
              required
              value={aForm.warehouseId}
              onChange={(e) => setAForm({ ...aForm, warehouseId: e.target.value })}
              className="input-field"
            >
              {warehouses.map((w) => (
                <option key={w.id} value={w.id}>
                  {w.name} ({w.code})
                </option>
              ))}
            </select>
          </div>
          <div className="grid grid-cols-2 gap-4">
            <div>
              <label className="label-text">Quantity Delta (+/-)</label>
              <input
                required
                type="number"
                value={aForm.delta}
                onChange={(e) => setAForm({ ...aForm, delta: e.target.value })}
                className="input-field font-mono"
              />
            </div>
            <div>
              <label className="label-text">Reorder Threshold</label>
              <input
                type="number"
                min={0}
                value={aForm.reorderThreshold}
                onChange={(e) => setAForm({ ...aForm, reorderThreshold: e.target.value })}
                className="input-field font-mono"
              />
            </div>
          </div>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setAdjModal(false)} className="btn-secondary text-xs">
              Cancel
            </button>
            <button type="submit" disabled={saving} className="btn-primary text-xs">
              {saving ? 'Applying…' : 'Apply Adjustment'}
            </button>
          </div>
        </form>
      </Modal>
    </PageTransition>
  );
};
