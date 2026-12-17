import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { LoginPage } from '../Login';
import { RegisterPage } from './RegisterPage';
import { ForgotPasswordPage } from './ForgotPasswordPage';

describe('Auth Pages (LoginPage, RegisterPage, ForgotPasswordPage)', () => {
  const originalFetch = globalThis.fetch;

  afterEach(() => {
    globalThis.fetch = originalFetch;
    vi.restoreAllMocks();
  });

  it('LoginPage renders inline Vietnamese validation error on empty submit and preserves key navigation links', async () => {
    const onLoginSuccess = vi.fn();
    render(
      <MemoryRouter>
        <LoginPage onLoginSuccess={onLoginSuccess} />
      </MemoryRouter>
    );

    const submitBtn = screen.getByRole('button', { name: 'Đăng nhập' });
    fireEvent.click(submitBtn);

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Vui lòng nhập đầy đủ email và mật khẩu.'
    );
    expect(onLoginSuccess).not.toHaveBeenCalled();

    expect(screen.getByRole('link', { name: /Đăng ký miễn phí/i })).toHaveAttribute('href', '/register');
    expect(screen.getByRole('link', { name: /Quên mật khẩu/i })).toHaveAttribute('href', '/forgot-password');
    expect(screen.getByRole('link', { name: /Bảng giá/i })).toHaveAttribute('href', '/pricing');
    expect(screen.getByRole('link', { name: /Bảo mật/i })).toHaveAttribute('href', '/privacy');
    expect(screen.getByRole('link', { name: /Điều khoản/i })).toHaveAttribute('href', '/terms');
  });

  it('LoginPage calls onLoginSuccess when credentials succeed', async () => {
    const onLoginSuccess = vi.fn();
    globalThis.fetch = vi.fn().mockResolvedValue(
      new Response(
        JSON.stringify({
          success: true,
          data: {
            accessToken: 'jwt-ok',
            refreshToken: 'ref-ok',
            user: {
              id: 10,
              email: 'student@vsat.vn',
              fullName: 'Nguyễn Minh',
              role: 'STUDENT',
              emailVerified: true
            }
          }
        }),
        { status: 200, headers: { 'Content-Type': 'application/json' } }
      )
    );

    render(
      <MemoryRouter>
        <LoginPage onLoginSuccess={onLoginSuccess} />
      </MemoryRouter>
    );

    fireEvent.change(screen.getByPlaceholderText('name@domain.com'), {
      target: { value: 'student@vsat.vn' }
    });
    fireEvent.change(screen.getByPlaceholderText('••••••••'), {
      target: { value: 'Student123' }
    });
    fireEvent.click(screen.getByRole('button', { name: 'Đăng nhập' }));

    await waitFor(() => {
      expect(onLoginSuccess).toHaveBeenCalledWith(
        expect.objectContaining({ email: 'student@vsat.vn', role: 'STUDENT' })
      );
    });
  });

  it('RegisterPage validates name, password strength, password match, and terms checkbox', async () => {
    const onLoginSuccess = vi.fn();
    render(
      <MemoryRouter>
        <RegisterPage onLoginSuccess={onLoginSuccess} />
      </MemoryRouter>
    );

    const submitBtn = screen.getByRole('button', { name: /Đăng ký tài khoản/i });

    // Empty name
    fireEvent.click(submitBtn);
    expect(await screen.findByRole('alert')).toHaveTextContent('Họ và tên phải có ít nhất 2 ký tự.');

    // Fill name + email + weak password
    fireEvent.change(screen.getByPlaceholderText('Nguyễn Minh Khôi'), { target: { value: 'Trần Bảo An' } });
    fireEvent.change(screen.getByPlaceholderText('student@example.com'), { target: { value: 'an@vsat.vn' } });
    fireEvent.change(screen.getByPlaceholderText('Ít nhất 8 ký tự'), { target: { value: 'weak' } });
    fireEvent.change(screen.getByPlaceholderText('Nhập lại mật khẩu'), { target: { value: 'weak' } });
    fireEvent.click(submitBtn);
    expect(await screen.findByRole('alert')).toHaveTextContent('Mật khẩu phải có ít nhất 8 ký tự.');

    // Strong password but mismatch
    fireEvent.change(screen.getByPlaceholderText('Ít nhất 8 ký tự'), { target: { value: 'StrongPass1' } });
    fireEvent.change(screen.getByPlaceholderText('Nhập lại mật khẩu'), { target: { value: 'OtherPass2' } });
    fireEvent.click(submitBtn);
    expect(await screen.findByRole('alert')).toHaveTextContent('Mật khẩu xác nhận không khớp.');

    // Matching strong password but unchecked terms checkbox
    fireEvent.change(screen.getByPlaceholderText('Nhập lại mật khẩu'), { target: { value: 'StrongPass1' } });
    fireEvent.click(submitBtn);
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Vui lòng đồng ý với Điều khoản sử dụng và Chính sách bảo mật.'
    );

    // Check terms checkbox -> submits cleanly
    globalThis.fetch = vi.fn().mockResolvedValue(
      new Response(
        JSON.stringify({
          success: true,
          data: {
            accessToken: 'reg-jwt',
            refreshToken: 'reg-ref',
            user: { id: 12, email: 'an@vsat.vn', fullName: 'Trần Bảo An', role: 'STUDENT' }
          }
        }),
        { status: 201, headers: { 'Content-Type': 'application/json' } }
      )
    );

    const termsCheckbox = screen.getByRole('checkbox');
    fireEvent.click(termsCheckbox);
    expect(termsCheckbox).toBeChecked();

    fireEvent.click(submitBtn);
    await waitFor(() => {
      expect(onLoginSuccess).toHaveBeenCalledWith(expect.objectContaining({ email: 'an@vsat.vn' }));
    });
  });

  it('ForgotPasswordPage toggles between step 1 (request email) and step 2 (enter token & new password)', async () => {
    render(
      <MemoryRouter initialEntries={['/forgot-password']}>
        <ForgotPasswordPage />
      </MemoryRouter>
    );

    expect(screen.getByRole('heading', { name: 'Quên mật khẩu' })).toBeInTheDocument();

    // Empty submit shows inline Vietnamese error
    fireEvent.click(screen.getByRole('button', { name: /Gửi yêu cầu đặt lại mật khẩu/i }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Vui lòng nhập email đã đăng ký.');

    // Toggle to Step 2
    fireEvent.click(screen.getByRole('button', { name: /Đã có mã token\? Nhập mã ngay/i }));
    expect(screen.getByRole('heading', { name: 'Đặt lại mật khẩu mới' })).toBeInTheDocument();
    expect(screen.getByPlaceholderText('Dán mã token từ email...')).toBeInTheDocument();

    // Toggle back to Step 1
    fireEvent.click(screen.getByRole('button', { name: /Quay lại gửi lại email/i }));
    expect(screen.getByRole('heading', { name: 'Quên mật khẩu' })).toBeInTheDocument();
  });
});
