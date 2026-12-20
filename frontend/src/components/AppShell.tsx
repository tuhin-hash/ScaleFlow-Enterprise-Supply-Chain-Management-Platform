import React, { useEffect, useState } from 'react';
import { Link, NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom';
import {
  Bell,
  Box,
  Boxes,
  CreditCard,
  Factory,
  FileSpreadsheet,
  LayoutDashboard,
  LogOut,
  Menu,
  PackageCheck,
  Settings,
  Truck,
  Warehouse,
  X,
} from 'lucide-react';
import { useAuth } from '../auth/AuthContext';
import { checkGatewayHealth } from '../api/services';
import { usePerformance } from '../context/PerformanceContext';
import { cn } from '../utils/format';

interface NavItem {
  to: string;
  label: string;
  icon: React.ComponentType<{ className?: string }>;
  badge?: number;
}

export const AppShell: React.FC = () => {
  const { user, logout, unreadCount } = useAuth();
  const { effectiveQuality, webglSupported } = usePerformance();
  const navigate = useNavigate();
  const location = useLocation();
  const [sidebarOpen, setSidebarOpen] = useState(false);
  const [gwStatus, setGwStatus] = useState<'UP' | 'DOWN' | 'CHECKING'>('CHECKING');

  useEffect(() => {
    setSidebarOpen(false);
  }, [location.pathname]);

  useEffect(() => {
    let active = true;
    const probe = () => {
      checkGatewayHealth()
        .then((res) => {
          if (active) setGwStatus(res.status === 'UP' ? 'UP' : 'DOWN');
        })
        .catch(() => {
          if (active) setGwStatus('DOWN');
        });
    };
    probe();
    const id = window.setInterval(probe, 45000);
    return () => {
      active = false;
      window.clearInterval(id);
    };
  }, []);

  const navGroups: { title: string; items: NavItem[] }[] = [
    {
      title: 'Command',
      items: [
        { to: '/dashboard', label: 'Command Centre', icon: LayoutDashboard },
        { to: '/inventory', label: 'Products & Stock', icon: Boxes },
        { to: '/warehouses', label: 'Warehouses 3D', icon: Warehouse },
      ],
    },
    {
      title: 'Commerce',
      items: [
        { to: '/orders', label: 'Orders', icon: PackageCheck },
        { to: '/payments', label: 'Payments', icon: CreditCard },
      ],
    },
    {
      title: 'Supply Network',
      items: [
        { to: '/suppliers', label: 'Suppliers', icon: Factory },
        { to: '/purchase-orders', label: 'Purchase Orders', icon: FileSpreadsheet },
        { to: '/shipments', label: 'Shipments 3D', icon: Truck },
      ],
    },
    {
      title: 'System',
      items: [
        { to: '/notifications', label: 'Notifications', icon: Bell, badge: unreadCount },
        { to: '/profile', label: 'Profile & Settings', icon: Settings },
      ],
    },
  ];

  const handleLogout = async () => {
    await logout();
    navigate('/login');
  };

  return (
    <div className="flex min-h-screen bg-sf-obsidian text-slate-100">
      {/* Mobile overlay */}
      {sidebarOpen && (
        <div
          className="fixed inset-0 z-40 bg-black/70 backdrop-blur-xs lg:hidden"
          onClick={() => setSidebarOpen(false)}
        />
      )}

      {/* Sidebar */}
      <aside
        className={cn(
          'fixed inset-y-0 left-0 z-50 flex w-64 flex-col border-r border-slate-400/15 bg-sf-graphite/95 backdrop-blur-xl transition-transform duration-200 lg:sticky lg:top-0 lg:h-screen lg:translate-x-0',
          sidebarOpen ? 'translate-x-0' : '-translate-x-full'
        )}
      >
        <div className="flex h-16 items-center justify-between border-b border-slate-400/10 px-5">
          <Link to="/" className="flex items-center gap-2.5 group">
            <div className="flex h-9 w-9 items-center justify-center rounded-lg border border-sf-orange/40 bg-sf-orange/15 text-sf-orange shadow-orange-glow transition group-hover:scale-105">
              <Box className="h-5 w-5" />
            </div>
            <div>
              <p className="font-display text-base font-bold leading-none tracking-tight text-white">
                SCALE<span className="text-sf-orange">FLOW</span>
              </p>
              <p className="mt-0.5 font-mono text-[9px] uppercase tracking-[0.2em] text-slate-400">
                Digital Twin v1
              </p>
            </div>
          </Link>
          <button
            className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-800 lg:hidden"
            onClick={() => setSidebarOpen(false)}
            aria-label="Close navigation"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        <nav className="flex-1 overflow-y-auto px-3 py-4">
          {navGroups.map((group) => (
            <div key={group.title} className="mb-5">
              <p className="mb-1.5 px-3 font-mono text-[10px] font-semibold uppercase tracking-[0.18em] text-slate-500">
                {group.title}
              </p>
              <div className="space-y-0.5">
                {group.items.map((item) => {
                  const Icon = item.icon;
                  return (
                    <NavLink
                      key={item.to}
                      to={item.to}
                      className={({ isActive }) =>
                        cn(
                          'flex items-center justify-between rounded-lg px-3 py-2 text-sm font-medium transition-all',
                          isActive
                            ? 'border border-sf-orange/35 bg-sf-orange/15 text-white shadow-[inset_2px_0_0_#FF6B1A]'
                            : 'border border-transparent text-slate-400 hover:bg-slate-800/60 hover:text-slate-100'
                        )
                      }
                    >
                      <span className="flex items-center gap-2.5">
                        <Icon className="h-4 w-4 shrink-0" />
                        {item.label}
                      </span>
                      {item.badge !== undefined && item.badge > 0 && (
                        <span className="rounded-full bg-sf-orange px-2 py-0.5 text-[10px] font-bold text-white tabular-nums">
                          {item.badge > 99 ? '99+' : item.badge}
                        </span>
                      )}
                    </NavLink>
                  );
                })}
              </div>
            </div>
          ))}
        </nav>

        <div className="border-t border-slate-400/10 p-3">
          <div className="mb-2.5 rounded-lg border border-slate-400/10 bg-sf-charcoal/70 px-3 py-2.5">
            <p className="truncate text-xs font-semibold text-white">{user?.fullName}</p>
            <p className="truncate font-mono text-[10px] text-slate-400">{user?.email}</p>
            <span className="mt-1.5 inline-flex rounded border border-sf-cyan/30 bg-sf-cyan/10 px-1.5 py-0.5 font-mono text-[10px] font-semibold text-sf-cyan">
              {user?.role}
            </span>
          </div>
          <button
            onClick={handleLogout}
            className="flex w-full items-center justify-center gap-2 rounded-lg border border-slate-400/15 bg-slate-900/60 px-3 py-2 text-xs font-medium text-slate-300 transition hover:border-red-500/40 hover:bg-red-500/15 hover:text-red-200"
          >
            <LogOut className="h-3.5 w-3.5" /> Sign Out & Revoke JWT
          </button>
        </div>
      </aside>

      {/* Main Content */}
      <div className="flex min-w-0 flex-1 flex-col">
        <header className="sticky top-0 z-30 flex h-16 items-center justify-between gap-4 border-b border-slate-400/10 bg-sf-obsidian/80 px-4 backdrop-blur-xl sm:px-6 lg:px-8">
          <div className="flex items-center gap-3">
            <button
              className="rounded-lg border border-slate-400/20 bg-sf-charcoal/80 p-2 text-slate-300 lg:hidden"
              onClick={() => setSidebarOpen(true)}
              aria-label="Open navigation"
            >
              <Menu className="h-4 w-4" />
            </button>
            <div className="hidden items-center gap-2 text-xs text-slate-400 sm:flex">
              <span
                className={cn(
                  'h-2 w-2 rounded-full',
                  gwStatus === 'UP'
                    ? 'bg-emerald-400 shadow-[0_0_8px_#34d399]'
                    : gwStatus === 'DOWN'
                      ? 'bg-red-400 shadow-[0_0_8px_#f87171]'
                      : 'bg-amber-400 animate-pulse'
                )}
              />
              <span className="font-mono text-[11px]">
                API Gateway:{' '}
                <strong className={gwStatus === 'UP' ? 'text-emerald-300' : gwStatus === 'DOWN' ? 'text-red-300' : 'text-amber-300'}>
                  {gwStatus}
                </strong>
              </span>
            </div>
          </div>

          <div className="flex items-center gap-3">
            <Link
              to="/profile"
              className="hidden rounded-full border border-slate-400/15 bg-sf-charcoal/70 px-3 py-1 font-mono text-[10px] uppercase tracking-wider text-slate-300 transition hover:border-sf-cyan/40 sm:inline-flex"
              title="3D Engine Quality"
            >
              {webglSupported ? `3D ${effectiveQuality}` : '2D Fallback'}
            </Link>
            <Link
              to="/notifications"
              className="relative rounded-lg border border-slate-400/15 bg-sf-charcoal/80 p-2 text-slate-300 transition hover:border-sf-orange/40 hover:text-white"
              aria-label="Notifications"
            >
              <Bell className="h-4 w-4" />
              {unreadCount > 0 && (
                <span className="absolute -right-1 -top-1 flex h-4 min-w-[16px] items-center justify-center rounded-full bg-sf-orange px-1 text-[10px] font-bold text-white tabular-nums">
                  {unreadCount > 9 ? '9+' : unreadCount}
                </span>
              )}
            </Link>
          </div>
        </header>

        <main className="industrial-bg-grid flex-1 bg-industrial-grid px-4 py-6 sm:px-6 lg:px-8">
          <div className="mx-auto max-w-[1440px]">
            <Outlet />
          </div>
        </main>
      </div>
    </div>
  );
};
