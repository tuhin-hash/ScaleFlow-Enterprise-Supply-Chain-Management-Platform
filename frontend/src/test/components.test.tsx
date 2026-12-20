import { describe, expect, it } from 'vitest';
import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { PerformanceProvider } from '../context/PerformanceContext';
import { ToastProvider } from '../context/ToastContext';
import { AuthProvider } from '../auth/AuthContext';
import { StatusBadge } from '../components/StatusBadge';
import { Fallback2D } from '../three/Fallback2D';
import { AuthPage } from '../pages/AuthPage';

describe('ScaleFlow UI components & WebGL fallback', () => {
  it('renders StatusBadge formatting underscores cleanly', () => {
    render(<StatusBadge status="OUT_FOR_DELIVERY" />);
    expect(screen.getByText('OUT FOR DELIVERY')).toBeInTheDocument();
  });

  it('renders non-WebGL 2D fallback cleanly', () => {
    render(<Fallback2D title="3D Twin" subtitle="Fallback active" mode="warehouse" />);
    expect(screen.getByText('3D Twin')).toBeInTheDocument();
    expect(screen.getByText('Fallback active')).toBeInTheDocument();
  });

  it('renders AuthPage login & register forms', () => {
    render(
      <PerformanceProvider>
        <ToastProvider>
          <AuthProvider>
            <MemoryRouter>
              <AuthPage mode="login" />
            </MemoryRouter>
          </AuthProvider>
        </ToastProvider>
      </PerformanceProvider>
    );
    expect(screen.getByText('Sign In to ScaleFlow')).toBeInTheDocument();
    expect(screen.getByLabelText('Work Email')).toBeInTheDocument();
    expect(screen.getByLabelText('Password')).toBeInTheDocument();
  });
});
