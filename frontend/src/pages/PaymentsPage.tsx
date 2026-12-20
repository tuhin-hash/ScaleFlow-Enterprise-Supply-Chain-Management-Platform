import React, { useCallback, useEffect, useState } from 'react';
import { CreditCard, History, RefreshCw, RotateCcw, Search, ShieldAlert } from 'lucide-react';
import { orderApi, paymentApi } from '../api/services';
import { extractApiError, newIdempotencyKey } from '../api/http';
import type { Payment, PaymentTransaction, SimulationMode } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { hasRole, PERMISSIONS } from '../auth/rbac';
import { useToast } from '../context/ToastContext';
import { Modal } from '../components/Modal';
import { PageTransition } from '../components/PageTransition';
import {
  AccessNotice,
  EmptyState,
  LoadingState,
  PageHeader,
} from '../components/StateViews';
import { StatusBadge } from '../components/StatusBadge';
import { formatCurrency, formatDateTime, shortId } from '../utils/format';

export const PaymentsPage: React.FC = () => {
  const { user } = useAuth();
  const toast = useToast();
  const allowed = hasRole(user?.role, PERMISSIONS.accessPayments);

  const [payments, setPayments] = useState<Payment[]>([]);
  const [loading, setLoading] = useState(true);
  const [lookupId, setLookupId] = useState('');
  const [lookupType, setLookupType] = useState<'order' | 'payment'>('order');

  const [txTarget, setTxTarget] = useState<Payment | null>(null);
  const [transactions, setTransactions] = useState<PaymentTransaction[]>([]);
  const [txLoading, setTxLoading] = useState(false);

  const [refundTarget, setRefundTarget] = useState<Payment | null>(null);
  const [refundAmount, setRefundAmount] = useState('');
  const [refundReason, setRefundReason] = useState('');
  const [refundMode, setRefundMode] = useState<SimulationMode>('SUCCESS');
  const [saving, setSaving] = useState(false);

  const loadPaymentsFromOrders = useCallback(async () => {
    if (!allowed) return;
    setLoading(true);
    try {
      const ordPage = await orderApi.list({ page: 0, size: 30, sortBy: 'createdAt', sortDir: 'desc' });
      const results = await Promise.allSettled(
        ordPage.items.map((o) => paymentApi.getByOrderId(o.id))
      );
      const list = results
        .filter((r): r is PromiseFulfilledResult<Payment> => r.status === 'fulfilled')
        .map((r) => r.value);
      setPayments(list);
    } catch (err) {
      toast.error('Failed to load payments', extractApiError(err).message);
    } finally {
      setLoading(false);
    }
  }, [allowed, toast]);

  useEffect(() => {
    void loadPaymentsFromOrders();
  }, [loadPaymentsFromOrders]);

  const handleLookup = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!lookupId.trim()) return;
    try {
      const p =
        lookupType === 'order'
          ? await paymentApi.getByOrderId(lookupId.trim())
          : await paymentApi.getById(lookupId.trim());
      setPayments((prev) => [p, ...prev.filter((x) => x.id !== p.id)]);
      toast.success('Payment located', p.paymentReference);
    } catch (err) {
      toast.error('Payment not found', extractApiError(err).message);
    }
  };

  const openTransactions = async (p: Payment) => {
    setTxTarget(p);
    setTxLoading(true);
    try {
      const txs = await paymentApi.getTransactions(p.id);
      setTransactions(txs);
    } catch (err) {
      toast.error('Failed to load audit trail', extractApiError(err).message);
    } finally {
      setTxLoading(false);
    }
  };

  const handleRefund = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!refundTarget) return;
    setSaving(true);
    try {
      const res = await paymentApi.refund(
        refundTarget.id,
        {
          amount: Number(refundAmount),
          reason: refundReason.trim() || undefined,
          simulationMode: refundMode,
        },
        newIdempotencyKey('ref')
      );
      toast.success(`Refund ${res.status}`, `${res.refundReference} · ${formatCurrency(res.amount, refundTarget.currency)}`);
      setRefundTarget(null);
      await loadPaymentsFromOrders();
    } catch (err) {
      toast.error('Refund failed', extractApiError(err).message);
    } finally {
      setSaving(false);
    }
  };

  if (!allowed) {
    return (
      <PageTransition>
        <PageHeader title="Payments" />
        <AccessNotice roleRequired="CUSTOMER or ADMIN" />
      </PageTransition>
    );
  }

  return (
    <PageTransition>
      <PageHeader
        eyebrow="Payment Simulation Service · Port 8084"
        title="Payments & Refund Ledger"
        subtitle="Inspect simulated settlement records, audit trails, and issue idempotent full or partial refunds."
        actions={
          <button onClick={loadPaymentsFromOrders} disabled={loading} className="btn-secondary text-xs">
            <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} /> Refresh
          </button>
        }
      />

      <div className="mb-5 flex items-start gap-3 rounded-xl border border-amber-500/30 bg-amber-950/25 px-4 py-3 text-xs text-amber-200">
        <ShieldAlert className="mt-0.5 h-4 w-4 shrink-0 text-amber-400" />
        <div>
          <strong>Simulation Environment Only:</strong> No real card numbers, CVVs, banking
          credentials, or money are processed. Payments shown below are resolved directly from your
          recent backend orders (the backend exposes lookup by Order ID and Payment ID rather than a
          global list-all endpoint).
        </div>
      </div>

      <div className="glass-panel p-5">
        <form onSubmit={handleLookup} className="mb-5 flex flex-wrap items-center gap-2.5">
          <select
            value={lookupType}
            onChange={(e) => setLookupType(e.target.value as 'order' | 'payment')}
            className="input-field w-auto text-xs"
          >
            <option value="order">Lookup by Order UUID</option>
            <option value="payment">Lookup by Payment UUID</option>
          </select>
          <div className="relative min-w-[240px] flex-1">
            <Search className="pointer-events-none absolute left-3 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-slate-500" />
            <input
              value={lookupId}
              onChange={(e) => setLookupId(e.target.value)}
              placeholder="Paste UUID…"
              className="input-field pl-8 font-mono text-xs"
            />
          </div>
          <button type="submit" className="btn-secondary text-xs">
            Find Payment
          </button>
        </form>

        {loading ? (
          <LoadingState label="Resolving payment records from recent orders…" />
        ) : payments.length === 0 ? (
          <EmptyState
            icon={<CreditCard className="h-6 w-6" />}
            title="No payment records yet"
            description="Submit an order on the Orders page to generate a simulated payment record."
          />
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-slate-400/10 font-mono text-[10px] uppercase tracking-wider text-slate-400">
                <tr>
                  <th className="py-2.5 pr-4">Reference</th>
                  <th className="py-2.5 pr-4">Order ID</th>
                  <th className="py-2.5 pr-4">Method</th>
                  <th className="py-2.5 pr-4">Amount</th>
                  <th className="py-2.5 pr-4">Status</th>
                  <th className="py-2.5 pr-4">Updated</th>
                  <th className="py-2.5 text-right">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-400/10">
                {payments.map((p) => (
                  <tr key={p.id} className="hover:bg-slate-800/35">
                    <td className="py-3 pr-4 font-mono font-semibold text-white">
                      {p.paymentReference}
                    </td>
                    <td className="py-3 pr-4 font-mono text-slate-400" title={p.orderId}>
                      {shortId(p.orderId)}
                    </td>
                    <td className="py-3 pr-4 text-slate-300">{p.paymentMethod}</td>
                    <td className="py-3 pr-4 font-mono text-white tabular-nums">
                      {formatCurrency(p.amount, p.currency)}
                    </td>
                    <td className="py-3 pr-4">
                      <StatusBadge status={p.status} />
                    </td>
                    <td className="py-3 pr-4 text-slate-400">{formatDateTime(p.updatedAt)}</td>
                    <td className="py-3 text-right">
                      <div className="inline-flex items-center gap-1.5">
                        <button
                          onClick={() => openTransactions(p)}
                          className="btn-ghost px-2 py-1 text-xs"
                        >
                          <History className="h-3.5 w-3.5" /> Trail
                        </button>
                        {(p.status === 'SUCCEEDED' || p.status === 'PARTIALLY_REFUNDED') && (
                          <button
                            onClick={() => {
                              setRefundTarget(p);
                              setRefundAmount(String(p.amount));
                              setRefundReason('');
                              setRefundMode('SUCCESS');
                            }}
                            className="btn-secondary px-2.5 py-1 text-xs"
                          >
                            <RotateCcw className="h-3.5 w-3.5" /> Refund
                          </button>
                        )}
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>

      {/* Transaction Trail Modal */}
      <Modal
        open={Boolean(txTarget)}
        onClose={() => setTxTarget(null)}
        title={`Transaction Trail — ${txTarget?.paymentReference ?? ''}`}
        size="lg"
      >
        {txLoading ? (
          <LoadingState label="Loading transactions…" />
        ) : transactions.length === 0 ? (
          <p className="text-xs text-slate-400">No transaction entries found.</p>
        ) : (
          <div className="space-y-2.5 text-xs">
            {transactions.map((t) => (
              <div
                key={t.id}
                className="flex flex-wrap items-center justify-between gap-3 rounded-lg border border-slate-400/15 bg-sf-graphite/70 p-3"
              >
                <div>
                  <div className="flex items-center gap-2">
                    <span className="font-mono font-semibold text-white">{t.transactionType}</span>
                    <StatusBadge status={t.transactionStatus} />
                  </div>
                  {t.providerResponse && (
                    <p className="mt-1 font-mono text-[11px] text-slate-400">{t.providerResponse}</p>
                  )}
                </div>
                <div className="text-right">
                  <p className="font-mono font-semibold text-white tabular-nums">
                    {formatCurrency(t.amount, txTarget?.currency)}
                  </p>
                  <p className="text-[10px] text-slate-500">{formatDateTime(t.createdAt)}</p>
                </div>
              </div>
            ))}
          </div>
        )}
      </Modal>

      {/* Refund Modal */}
      <Modal
        open={Boolean(refundTarget)}
        onClose={() => setRefundTarget(null)}
        title={`Refund ${refundTarget?.paymentReference ?? ''}`}
        subtitle="Full or partial simulated refund with idempotency protection."
        size="md"
      >
        <form onSubmit={handleRefund} className="space-y-4">
          <div className="grid grid-cols-2 gap-4">
            <div>
              <label className="label-text">Refund Amount</label>
              <input
                required
                type="number"
                step="0.01"
                min="0.01"
                max={refundTarget?.amount}
                value={refundAmount}
                onChange={(e) => setRefundAmount(e.target.value)}
                className="input-field font-mono"
              />
            </div>
            <div>
              <label className="label-text">Simulation Outcome</label>
              <select
                value={refundMode}
                onChange={(e) => setRefundMode(e.target.value as SimulationMode)}
                className="input-field"
              >
                <option value="SUCCESS">SUCCESS</option>
                <option value="FAILURE">FAILURE</option>
              </select>
            </div>
          </div>
          <div>
            <label className="label-text">Reason</label>
            <input
              value={refundReason}
              onChange={(e) => setRefundReason(e.target.value)}
              className="input-field"
              placeholder="Partial return adjustment"
            />
          </div>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setRefundTarget(null)} className="btn-secondary text-xs">
              Cancel
            </button>
            <button type="submit" disabled={saving} className="btn-primary text-xs">
              {saving ? 'Processing…' : 'Execute Refund'}
            </button>
          </div>
        </form>
      </Modal>
    </PageTransition>
  );
};
