import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { describe, expect, it } from 'vitest';
import { LegalPage } from './LegalPage';

describe('LegalPage standalone & embedded modes', () => {
  it('renders standalone sticky header and login button when embedded is false', () => {
    render(
      <MemoryRouter initialEntries={['/privacy']}>
        <LegalPage type="privacy" />
      </MemoryRouter>
    );

    expect(screen.getByRole('heading', { name: /Chính sách Bảo mật Dữ liệu Cá nhân/i })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Đăng nhập' })).toBeInTheDocument();
  });

  it('hides standalone sticky header and login button when embedded is true', () => {
    render(
      <MemoryRouter initialEntries={['/terms']}>
        <LegalPage type="terms" embedded />
      </MemoryRouter>
    );

    expect(screen.getByRole('heading', { name: /Điều khoản Sử dụng Dịch vụ V-SAT Compass/i })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Đăng nhập' })).not.toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Xem Chính sách bảo mật/i })).toBeInTheDocument();
  });
});
