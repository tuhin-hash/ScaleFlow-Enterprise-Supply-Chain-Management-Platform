import React, { useCallback, useEffect, useState } from 'react';
import { Bell, CheckCheck, Eye, Mail, Plus, Power, PowerOff, RotateCw } from 'lucide-react';
import { notificationApi } from '../api/services';
import { extractApiError } from '../api/http';
import type {
  NotificationChannel,
  NotificationItem,
  NotificationStatus,
  NotificationTemplate,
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
import { formatDateTime } from '../utils/format';

export const NotificationsPage: React.FC = () => {
  const { user, refreshUnreadCount } = useAuth();
  const toast = useToast();
  const canManageTemplates = hasRole(user?.role, PERMISSIONS.manageTemplates);

  const [tab, setTab] = useState<'inbox' | 'templates'>('inbox');
  const [items, setItems] = useState<NotificationItem[]>([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [totalElements, setTotalElements] = useState(0);
  const [unreadOnly, setUnreadOnly] = useState(false);
  const [statusFilter, setStatusFilter] = useState<NotificationStatus | ''>('');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const [templates, setTemplates] = useState<NotificationTemplate[]>([]);
  const [tplLoading, setTplLoading] = useState(false);
  const [tplModal, setTplModal] = useState<{ open: boolean; editing?: NotificationTemplate }>({ open: false });
  const [tplForm, setTplForm] = useState({
    templateCode: '',
    name: '',
    channel: 'IN_APP' as NotificationChannel,
    subjectTemplate: 'Order {{orderNumber}} Confirmed',
    bodyTemplate: 'Hello {{name}}, your order {{orderNumber}} is confirmed.',
  });
  const [previewTarget, setPreviewTarget] = useState<NotificationTemplate | null>(null);
  const [previewVars, setPreviewVars] = useState('{"orderNumber":"ORD-1001","name":"Operator"}');
  const [previewOut, setPreviewOut] = useState<{ subject: string; body: string } | null>(null);
  const [saving, setSaving] = useState(false);

  const loadNotifications = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const res = await notificationApi.list({
        unreadOnly: unreadOnly || undefined,
        status: statusFilter || undefined,
        page,
        size: 10,
        sortBy: 'createdAt',
        sortDir: 'desc',
      });
      setItems(res.items);
      setTotalPages(res.totalPages);
      setTotalElements(res.totalElements);
    } catch (err) {
      setError(extractApiError(err).message);
    } finally {
      setLoading(false);
    }
  }, [unreadOnly, statusFilter, page]);

  const loadTemplates = useCallback(async () => {
    if (!canManageTemplates) return;
    setTplLoading(true);
    try {
      setTemplates(await notificationApi.listTemplates());
    } catch (err) {
      toast.error('Failed to load templates', extractApiError(err).message);
    } finally {
      setTplLoading(false);
    }
  }, [canManageTemplates, toast]);

  useEffect(() => {
    void loadNotifications();
  }, [loadNotifications]);

  useEffect(() => {
    if (tab === 'templates') void loadTemplates();
  }, [tab, loadTemplates]);

  const markRead = async (id: string) => {
    try {
      await notificationApi.markRead(id);
      await Promise.all([loadNotifications(), refreshUnreadCount()]);
    } catch (err) {
      toast.error('Could not mark read', extractApiError(err).message);
    }
  };

  const markAllRead = async () => {
    try {
      const count = await notificationApi.markAllRead();
      toast.success(`Marked ${count} notifications as read`);
      await Promise.all([loadNotifications(), refreshUnreadCount()]);
    } catch (err) {
      toast.error('Action failed', extractApiError(err).message);
    }
  };

  const retryFailed = async (id: string) => {
    try {
      await notificationApi.retryFailed(id, 'SUCCESS');
      toast.success('Retry dispatched');
      await loadNotifications();
    } catch (err) {
      toast.error('Retry failed', extractApiError(err).message);
    }
  };

  const handleSaveTemplate = async (e: React.FormEvent) => {
    e.preventDefault();
    setSaving(true);
    try {
      if (tplModal.editing) {
        await notificationApi.updateTemplate(tplModal.editing.id, {
          name: tplForm.name,
          channel: tplForm.channel,
          subjectTemplate: tplForm.subjectTemplate,
          bodyTemplate: tplForm.bodyTemplate,
        });
        toast.success('Template updated');
      } else {
        await notificationApi.createTemplate(tplForm);
        toast.success('Template created');
      }
      setTplModal({ open: false });
      await loadTemplates();
    } catch (err) {
      toast.error('Template save failed', extractApiError(err).message);
    } finally {
      setSaving(false);
    }
  };

  const handlePreview = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!previewTarget) return;
    try {
      const vars = JSON.parse(previewVars) as Record<string, string>;
      const res = await notificationApi.previewTemplate(previewTarget.id, vars);
      setPreviewOut({ subject: res.subject, body: res.body });
    } catch (err) {
      toast.error('Preview failed', err instanceof SyntaxError ? 'Invalid JSON variables' : extractApiError(err).message);
    }
  };

  return (
    <PageTransition>
      <PageHeader
        eyebrow="Notification Service · Port 8087 · Kafka Event Consumer"
        title="Notifications & Templates"
        subtitle="Real-time alerts consumed from Kafka domain topics, plus simulated email template administration."
        actions={
          <div className="flex items-center gap-2">
            {canManageTemplates && (
              <div className="inline-flex rounded-lg border border-slate-400/15 bg-sf-charcoal p-1 text-xs">
                <button
                  onClick={() => setTab('inbox')}
                  className={`rounded-md px-3 py-1.5 font-medium transition ${
                    tab === 'inbox' ? 'bg-sf-orange text-white' : 'text-slate-400 hover:text-white'
                  }`}
                >
                  My Inbox
                </button>
                <button
                  onClick={() => setTab('templates')}
                  className={`rounded-md px-3 py-1.5 font-medium transition ${
                    tab === 'templates'
                      ? 'bg-sf-orange text-white'
                      : 'text-slate-400 hover:text-white'
                  }`}
                >
                  Templates
                </button>
              </div>
            )}
            {tab === 'inbox' && (
              <button onClick={markAllRead} className="btn-secondary text-xs">
                <CheckCheck className="h-3.5 w-3.5" /> Mark All Read
              </button>
            )}
            {tab === 'templates' && canManageTemplates && (
              <button
                onClick={() => {
                  setTplForm({
                    templateCode: '',
                    name: '',
                    channel: 'IN_APP',
                    subjectTemplate: 'Order {{orderNumber}} Update',
                    bodyTemplate: 'Order {{orderNumber}} status: {{status}}.',
                  });
                  setTplModal({ open: true });
                }}
                className="btn-primary text-xs"
              >
                <Plus className="h-3.5 w-3.5" /> New Template
              </button>
            )}
          </div>
        }
      />

      {error && <ErrorBanner message={error} onRetry={loadNotifications} className="mb-5" />}

      {tab === 'inbox' ? (
        <div className="glass-panel p-5">
          <div className="mb-4 flex flex-wrap items-center gap-3">
            <label className="flex items-center gap-2 text-xs text-slate-300">
              <input
                type="checkbox"
                checked={unreadOnly}
                onChange={(e) => {
                  setUnreadOnly(e.target.checked);
                  setPage(0);
                }}
                className="accent-sf-orange"
              />
              Unread only
            </label>
            <select
              value={statusFilter}
              onChange={(e) => {
                setStatusFilter(e.target.value as NotificationStatus | '');
                setPage(0);
              }}
              className="input-field w-auto text-xs"
            >
              <option value="">All Statuses</option>
              {(['PENDING', 'PROCESSING', 'SENT', 'FAILED', 'READ'] as NotificationStatus[]).map(
                (s) => (
                  <option key={s} value={s}>
                    {s}
                  </option>
                )
              )}
            </select>
          </div>

          {loading ? (
            <LoadingState label="Loading inbox…" />
          ) : items.length === 0 ? (
            <EmptyState
              icon={<Bell className="h-6 w-6" />}
              title="Inbox is clear"
              description="Domain events from orders, payments, inventory, and shipments will appear here."
            />
          ) : (
            <div className="space-y-2.5">
              {items.map((n) => (
                <div
                  key={n.id}
                  className={`flex flex-wrap items-start justify-between gap-4 rounded-xl border p-4 transition ${
                    n.status === 'READ'
                      ? 'border-slate-400/10 bg-sf-graphite/45 opacity-80'
                      : 'border-sf-cyan/25 bg-sf-charcoal/80'
                  }`}
                >
                  <div className="min-w-0 flex-1">
                    <div className="flex flex-wrap items-center gap-2">
                      {n.channel === 'EMAIL' ? (
                        <Mail className="h-3.5 w-3.5 text-sf-orange" />
                      ) : (
                        <Bell className="h-3.5 w-3.5 text-sf-cyan" />
                      )}
                      <span className="font-semibold text-white">{n.title}</span>
                      <StatusBadge status={n.status} />
                      <span className="font-mono text-[10px] text-slate-500">
                        {n.notificationType}
                      </span>
                    </div>
                    <p className="mt-1.5 text-xs text-slate-300">{n.message}</p>
                    <p className="mt-1.5 font-mono text-[10px] text-slate-500">
                      {formatDateTime(n.createdAt)} · retries: {n.retryCount}/{n.maxRetries}
                    </p>
                  </div>
                  <div className="flex items-center gap-2">
                    {n.status === 'SENT' && (
                      <button
                        onClick={() => markRead(n.id)}
                        className="btn-secondary px-3 py-1.5 text-xs"
                      >
                        Mark Read
                      </button>
                    )}
                    {n.status === 'FAILED' && canManageTemplates && (
                      <button
                        onClick={() => retryFailed(n.id)}
                        className="btn-secondary px-3 py-1.5 text-xs"
                      >
                        <RotateCw className="h-3.5 w-3.5" /> Retry
                      </button>
                    )}
                  </div>
                </div>
              ))}
            </div>
          )}

          <PaginationBar
            page={page}
            totalPages={totalPages}
            totalElements={totalElements}
            onPageChange={setPage}
          />
        </div>
      ) : (
        <div className="glass-panel p-5">
          {tplLoading ? (
            <LoadingState label="Loading templates…" />
          ) : templates.length === 0 ? (
            <EmptyState
              title="No templates configured"
              description="Create a {{variable}} template for simulated email or in-app notifications."
            />
          ) : (
            <div className="grid grid-cols-1 gap-4 md:grid-cols-2">
              {templates.map((t) => (
                <div
                  key={t.id}
                  className="rounded-xl border border-slate-400/15 bg-sf-graphite/70 p-4 text-xs"
                >
                  <div className="flex items-start justify-between gap-2">
                    <div>
                      <p className="font-mono font-semibold text-sf-cyan">{t.templateCode}</p>
                      <h4 className="mt-0.5 text-sm font-semibold text-white">{t.name}</h4>
                    </div>
                    <StatusBadge status={t.active ? 'ACTIVE' : 'INACTIVE'} />
                  </div>
                  <p className="mt-2 font-mono text-[11px] text-slate-300">{t.subjectTemplate}</p>
                  <p className="mt-1 line-clamp-2 text-slate-400">{t.bodyTemplate}</p>
                  <div className="mt-3 flex flex-wrap items-center gap-2 border-t border-slate-400/10 pt-3">
                    <button
                      onClick={() => {
                        setPreviewTarget(t);
                        setPreviewOut(null);
                      }}
                      className="btn-secondary px-2.5 py-1 text-[11px]"
                    >
                      <Eye className="h-3 w-3" /> Preview
                    </button>
                    <button
                      onClick={() => {
                        setTplForm({
                          templateCode: t.templateCode,
                          name: t.name,
                          channel: t.channel,
                          subjectTemplate: t.subjectTemplate,
                          bodyTemplate: t.bodyTemplate,
                        });
                        setTplModal({ open: true, editing: t });
                      }}
                      className="btn-ghost px-2.5 py-1 text-[11px]"
                    >
                      Edit
                    </button>
                    <button
                      onClick={async () => {
                        if (t.active) await notificationApi.deactivateTemplate(t.id);
                        else await notificationApi.activateTemplate(t.id);
                        await loadTemplates();
                      }}
                      className="btn-ghost px-2.5 py-1 text-[11px]"
                    >
                      {t.active ? (
                        <>
                          <PowerOff className="h-3 w-3 text-amber-300" /> Deactivate
                        </>
                      ) : (
                        <>
                          <Power className="h-3 w-3 text-emerald-300" /> Activate
                        </>
                      )}
                    </button>
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      )}

      {/* Template Create/Edit Modal */}
      <Modal
        open={tplModal.open}
        onClose={() => setTplModal({ open: false })}
        title={tplModal.editing ? `Edit ${tplModal.editing.templateCode}` : 'New Notification Template'}
      >
        <form onSubmit={handleSaveTemplate} className="space-y-4">
          {!tplModal.editing && (
            <div>
              <label className="label-text">Template Code</label>
              <input
                required
                value={tplForm.templateCode}
                onChange={(e) => setTplForm({ ...tplForm, templateCode: e.target.value })}
                className="input-field font-mono"
                placeholder="ORDER_CONFIRMED_EMAIL"
              />
            </div>
          )}
          <div className="grid grid-cols-2 gap-4">
            <div>
              <label className="label-text">Name</label>
              <input
                required
                value={tplForm.name}
                onChange={(e) => setTplForm({ ...tplForm, name: e.target.value })}
                className="input-field"
              />
            </div>
            <div>
              <label className="label-text">Channel</label>
              <select
                value={tplForm.channel}
                onChange={(e) =>
                  setTplForm({ ...tplForm, channel: e.target.value as NotificationChannel })
                }
                className="input-field"
              >
                <option value="IN_APP">IN_APP</option>
                <option value="EMAIL">EMAIL (Simulated)</option>
              </select>
            </div>
          </div>
          <div>
            <label className="label-text">Subject Template</label>
            <input
              required
              value={tplForm.subjectTemplate}
              onChange={(e) => setTplForm({ ...tplForm, subjectTemplate: e.target.value })}
              className="input-field font-mono"
            />
          </div>
          <div>
            <label className="label-text">Body Template</label>
            <textarea
              required
              rows={3}
              value={tplForm.bodyTemplate}
              onChange={(e) => setTplForm({ ...tplForm, bodyTemplate: e.target.value })}
              className="input-field font-mono"
            />
          </div>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setTplModal({ open: false })} className="btn-secondary text-xs">
              Cancel
            </button>
            <button type="submit" disabled={saving} className="btn-primary text-xs">
              {saving ? 'Saving…' : 'Save Template'}
            </button>
          </div>
        </form>
      </Modal>

      {/* Preview Modal */}
      <Modal
        open={Boolean(previewTarget)}
        onClose={() => setPreviewTarget(null)}
        title={`Preview ${previewTarget?.templateCode ?? ''}`}
        size="md"
      >
        <form onSubmit={handlePreview} className="space-y-4">
          <div>
            <label className="label-text">Variables JSON</label>
            <textarea
              rows={3}
              value={previewVars}
              onChange={(e) => setPreviewVars(e.target.value)}
              className="input-field font-mono text-xs"
            />
          </div>
          <button type="submit" className="btn-primary w-full text-xs">
            Render Preview
          </button>
          {previewOut && (
            <div className="rounded-lg border border-sf-cyan/30 bg-sf-graphite p-3.5 text-xs">
              <p className="font-semibold text-white">{previewOut.subject}</p>
              <p className="mt-1.5 text-slate-300">{previewOut.body}</p>
            </div>
          )}
        </form>
      </Modal>
    </PageTransition>
  );
};
