import {
  getExpectedVsatDuration,
  type ExamDetail,
  type ExamItem
} from '../types/exam';

export interface StudentNavItem {
  path: string;
  activeTabs: readonly string[];
  icon: string;
  label: string;
  iconAriaHidden?: boolean;
}

export const TAB_TO_PATH: Record<string, string> = {
  dashboard: '/admin/dashboard',
  exams: '/admin/exams',
  'create-exam': '/admin/exams/new',
  blueprints: '/admin/blueprints',
  schedules: '/admin/schedules',
  sessions: '/admin/sessions',
  'question-bank': '/admin/question-bank',
  'review-queue': '/admin/review-queue',
  'import-questions': '/admin/import-questions',
  packages: '/admin/packages',
  transactions: '/admin/transactions',
  users: '/admin/users',
  tickets: '/admin/tickets',
  'audit-logs': '/admin/audit-logs',
  settings: '/admin/settings',
  'student-pricing': '/student/pricing',
  'student-billing': '/student/billing',
  'student-admission': '/student/admission',
  'student-settings': '/student/settings'
};

export const TAB_TITLES: Record<string, string> = {
  dashboard: 'Dashboard Tổng quan',
  exams: 'Quản lý đề thi V-SAT 2026',
  'create-exam': 'Tạo đề thi mới (Wizard 4 bước)',
  blueprints: 'Ma trận đề thi V-SAT',
  schedules: 'Ca thi & Lịch thi',
  sessions: 'Giám sát & Bảng điểm thi',
  'question-bank': 'Ngân hàng câu hỏi V-SAT 2026',
  'review-queue': 'Hàng đợi duyệt câu hỏi V-SAT',
  'import-questions': 'Import câu hỏi',
  packages: 'Quản lý Gói ôn thi',
  transactions: 'Đơn hàng & Đối soát VietQR',
  users: 'Quản lý người dùng',
  tickets: 'Báo lỗi & Phản hồi (Ticket)',
  'audit-logs': 'Nhật ký kiểm toán',
  settings: 'Cấu hình & Quy chuẩn',
  'student-lobby': 'Cổng thi trực tuyến (CBT)',
  'student-pricing': 'Gói ôn thi & Bảng giá',
  'student-billing': 'Lịch sử giao dịch & Đề đã mở khóa',
  'student-workspace': 'Phòng thi trực tuyến (CBT)',
  'student-scorecard': 'Bảng điểm & Rà soát kết quả',
  'student-admission': 'Dự đoán trúng tuyển Đại học',
  'student-settings': 'Hồ sơ & Bảo mật tài khoản'
};

export const STUDENT_NAV_ITEMS: readonly StudentNavItem[] = [
  {
    path: '/student/lobby',
    activeTabs: ['student-lobby', 'student-scorecard'],
    icon: 'laptop_mac',
    label: 'Cổng thi CBT'
  },
  {
    path: '/student/pricing',
    activeTabs: ['student-pricing'],
    icon: 'workspace_premium',
    label: 'Gói ôn thi'
  },
  {
    path: '/student/billing',
    activeTabs: ['student-billing'],
    icon: 'receipt_long',
    label: 'Lịch sử giao dịch'
  },
  {
    path: '/student/admission',
    activeTabs: ['student-admission'],
    icon: 'analytics',
    label: 'Dự đoán ĐH',
    iconAriaHidden: true
  },
  {
    path: '/student/settings',
    activeTabs: ['student-settings'],
    icon: 'manage_accounts',
    label: 'Tài khoản'
  }
];

export function getDocumentTitle(pathname: string, currentTab: string): string {
  const suffix = 'V-SAT Compass';
  if (currentTab && TAB_TITLES[currentTab]) {
    return `${TAB_TITLES[currentTab]} — ${suffix}`;
  }
  if (pathname === '/login') return `Đăng nhập — ${suffix}`;
  if (pathname === '/register') return `Đăng ký tài khoản — ${suffix}`;
  if (pathname === '/forgot-password' || pathname === '/reset-password') {
    return `Khôi phục mật khẩu — ${suffix}`;
  }
  if (pathname === '/pricing') return `Bảng giá Gói ôn thi — ${suffix}`;
  if (pathname === '/privacy') return `Chính sách bảo mật — ${suffix}`;
  if (pathname === '/terms') return `Điều khoản sử dụng — ${suffix}`;
  return 'V-SAT Compass — Nền tảng Ôn luyện & Thi thử V-SAT 2026';
}

export function getTabFromPath(pathname: string): string {
  if (pathname === '/student/lobby' || pathname.startsWith('/student/lobby/')) {
    return 'student-lobby';
  }
  if (pathname.startsWith('/student/sessions/') && pathname.endsWith('/result')) {
    return 'student-scorecard';
  }
  if (pathname.startsWith('/student/sessions/')) {
    return 'student-workspace';
  }
  if (pathname === '/admin/exams/new') {
    return 'create-exam';
  }
  const match = Object.entries(TAB_TO_PATH).find(
    ([, path]) => pathname === path || pathname.startsWith(`${path}/`)
  );
  return match ? match[0] : '';
}

export function buildFallbackExamDetail(examItem: ExamItem): ExamDetail {
  return {
    id: examItem.id,
    examCode: examItem.examCode,
    title: examItem.title,
    subjectId: examItem.subjectId,
    subjectName: examItem.subjectName,
    questionCount: examItem.questionCount ?? 0,
    durationMinutes:
      examItem.durationMinutes ||
      getExpectedVsatDuration(examItem.subjectId, examItem.subjectName, examItem.examCode),
    difficulty: examItem.difficulty || 'MEDIUM',
    pricingType: examItem.pricingType || 'FREE',
    price: examItem.price ?? 0,
    status: examItem.status || 'DRAFT',
    lockVersion: examItem.lockVersion ?? 0,
    deliveryMode: 'PRACTICE',
    scoringProfileCode: 'VSAT_2026_DRAFT_SPEC_150'
  };
}
