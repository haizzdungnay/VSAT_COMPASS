import { describe, expect, it, vi } from 'vitest';
import { render, screen, fireEvent } from '@testing-library/react';
import { Sidebar } from './Sidebar';
import { MathView } from '../MathView';
import { isSafeInternalRedirectPath } from '../../utils/rbac';

describe('Sidebar RBAC visibility & interaction', () => {
  it('hides Users, Packages, Transactions, AuditLogs, and Exams for COLLABORATOR', () => {
    const onSelectTab = vi.fn();
    render(
      <Sidebar
        currentTab="question-bank"
        onSelectTab={onSelectTab}
        userRole="COLLABORATOR"
        isOpen={true}
      />
    );

    expect(screen.getByRole('button', { name: /Ngân hàng câu hỏi/i })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Cấu hình & Quy chuẩn/i })).toBeInTheDocument();

    expect(screen.queryByText('Quản lý người dùng')).not.toBeInTheDocument();
    expect(screen.queryByText('Gói ôn thi')).not.toBeInTheDocument();
    expect(screen.queryByText('Đơn hàng & Đối soát')).not.toBeInTheDocument();
    expect(screen.queryByText('Nhật ký kiểm toán')).not.toBeInTheDocument();
    expect(screen.queryByText('Danh sách đề thi')).not.toBeInTheDocument();
  });

  it('shows full commercial and audit navigation for SUPER_ADMIN and triggers tab callbacks', () => {
    const onSelectTab = vi.fn();
    render(
      <Sidebar
        currentTab="dashboard"
        onSelectTab={onSelectTab}
        userRole="SUPER_ADMIN"
        isOpen={true}
      />
    );

    expect(screen.getByText('Gói ôn thi')).toBeInTheDocument();
    expect(screen.getByText('Đơn hàng & Đối soát')).toBeInTheDocument();
    expect(screen.getByText('Nhật ký kiểm toán')).toBeInTheDocument();
    expect(screen.getByText('Quản lý người dùng')).toBeInTheDocument();

    fireEvent.click(screen.getByText('Đơn hàng & Đối soát'));
    expect(onSelectTab).toHaveBeenCalledWith('transactions');
  });

  it('hides SUPER_ADMIN-only tabs (Users, Transactions, AuditLogs) from CONTENT_ADMIN', () => {
    render(
      <Sidebar
        currentTab="exams"
        onSelectTab={vi.fn()}
        userRole="CONTENT_ADMIN"
        isOpen={true}
      />
    );

    expect(screen.getByText('Danh sách đề thi')).toBeInTheDocument();
    expect(screen.getByText('Gói ôn thi')).toBeInTheDocument();
    expect(screen.queryByText('Quản lý người dùng')).not.toBeInTheDocument();
    expect(screen.queryByText('Đơn hàng & Đối soát')).not.toBeInTheDocument();
    expect(screen.queryByText('Nhật ký kiểm toán')).not.toBeInTheDocument();
    expect(screen.queryByText('Cổng thi CBT')).not.toBeInTheDocument();
  });

  it('hides student CBT tab from SUPER_ADMIN sidebar', () => {
    render(
      <Sidebar
        currentTab="exams"
        onSelectTab={vi.fn()}
        userRole="SUPER_ADMIN"
        isOpen={true}
      />
    );
    expect(screen.queryByText('Cổng thi CBT')).not.toBeInTheDocument();
  });
});

describe('isSafeInternalRedirectPath security helper', () => {
  it('blocks protocol-relative, external URLs, auth pages, and cross-role routes', () => {
    expect(isSafeInternalRedirectPath('//evil.com/phish', 'STUDENT')).toBe(false);
    expect(isSafeInternalRedirectPath('https://evil.com', 'ADMIN')).toBe(false);
    expect(isSafeInternalRedirectPath('/login', 'STUDENT')).toBe(false);
    expect(isSafeInternalRedirectPath('/forgot-password', 'STUDENT')).toBe(false);
    expect(isSafeInternalRedirectPath('/admin/users', 'STUDENT')).toBe(false);
    expect(isSafeInternalRedirectPath('/student/lobby', 'ADMIN')).toBe(false);

    expect(isSafeInternalRedirectPath('/student/billing', 'STUDENT')).toBe(true);
    expect(isSafeInternalRedirectPath('/admin/exams', 'ADMIN')).toBe(true);
  });
});

describe('MathView React component', () => {
  it('renders plain Vietnamese text alongside inline LaTeX formulas', () => {
    const { container } = render(
      <MathView content="Cho hàm số $f(x) = x^2 + 1$ xác định trên $\mathbb{R}$." />
    );
    expect(container.textContent).toContain('Cho hàm số');
    expect(container.querySelector('.katex')).not.toBeNull();
  });
});
