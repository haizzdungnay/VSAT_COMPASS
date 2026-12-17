import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AuditLogsPage } from './index';
import { clearAuthSession, setAuthSession } from '../../services/api';

describe('AuditLogsPage actor display & filter queries', () => {
  const originalFetch = globalThis.fetch;

  beforeEach(() => {
    setAuthSession('super-admin-jwt', undefined, {
      id: 1,
      email: 'superadmin@vsat.vn',
      fullName: 'Quản trị viên Hệ thống',
      role: 'SUPER_ADMIN',
      emailVerified: true
    });
  });

  afterEach(() => {
    globalThis.fetch = originalFetch;
    clearAuthSession();
    vi.restoreAllMocks();
  });

  it('renders actor full name and email from backend actor fields instead of "Hệ thống"', async () => {
    globalThis.fetch = vi.fn().mockResolvedValue(
      new Response(
        JSON.stringify({
          success: true,
          data: {
            content: [
              {
                id: 501,
                actorUserId: 7,
                actorFullName: 'Nguyễn Minh Quân',
                actorEmail: 'quan.admin@vsat.vn',
                action: 'ASSIGN_ROLE',
                entityType: 'USER',
                entityId: 42,
                ipAddress: '127.0.0.1',
                description: 'Cấp quyền CONTENT_ADMIN cho biên tập viên',
                createdAt: '2026-04-10T08:30:00Z'
              }
            ],
            totalElements: 1,
            totalPages: 1,
            number: 0,
            size: 25
          }
        }),
        { status: 200, headers: { 'Content-Type': 'application/json' } }
      )
    );

    render(<AuditLogsPage />);

    expect(await screen.findByText('Nguyễn Minh Quân')).toBeInTheDocument();
    expect(screen.getByText('quan.admin@vsat.vn')).toBeInTheDocument();
    expect(screen.queryByText('Hệ thống')).not.toBeInTheDocument();
  });

  it('sends valid action=ASSIGN_ROLE and entityType=EXAM_PACKAGE query params when filters change', async () => {
    const requestedUrls: string[] = [];

    globalThis.fetch = vi.fn(async (input: RequestInfo | URL) => {
      const url = String(input);
      requestedUrls.push(url);
      const parsed = new URL(url, 'http://localhost');
      const action = parsed.searchParams.get('action');
      const entityType = parsed.searchParams.get('entityType');

      const content =
        entityType === 'EXAM_PACKAGE'
          ? [
              {
                id: 602,
                actorUserId: 1,
                actorFullName: 'Super Admin',
                actorEmail: 'superadmin@vsat.vn',
                action: action || 'PACKAGE_UPDATE',
                entityType: 'EXAM_PACKAGE',
                entityId: 12,
                description: 'Cập nhật gói Combo V-SAT 2026',
                createdAt: '2026-04-11T09:00:00Z'
              }
            ]
          : [];

      return new Response(
        JSON.stringify({
          success: true,
          data: {
            content,
            totalElements: content.length,
            totalPages: 1,
            number: 0,
            size: 25
          }
        }),
        { status: 200, headers: { 'Content-Type': 'application/json' } }
      );
    });

    render(<AuditLogsPage />);

    await waitFor(() => {
      expect(requestedUrls.length).toBeGreaterThanOrEqual(1);
    });

    const actionSelect = screen.getByLabelText('Lọc theo hành động');
    fireEvent.change(actionSelect, { target: { value: 'ASSIGN_ROLE' } });

    await waitFor(() => {
      expect(
        requestedUrls.some((u) => {
          const params = new URL(u, 'http://localhost').searchParams;
          return params.get('action') === 'ASSIGN_ROLE';
        })
      ).toBe(true);
    });

    const entitySelect = screen.getByLabelText('Lọc theo đối tượng');
    fireEvent.change(entitySelect, { target: { value: 'EXAM_PACKAGE' } });

    await waitFor(() => {
      expect(
        requestedUrls.some((u) => {
          const params = new URL(u, 'http://localhost').searchParams;
          return params.get('action') === 'ASSIGN_ROLE' && params.get('entityType') === 'EXAM_PACKAGE';
        })
      ).toBe(true);
    });

    expect(await screen.findByText('Cập nhật gói Combo V-SAT 2026')).toBeInTheDocument();
  });
});
