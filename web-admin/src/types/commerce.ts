export type PackageType = 'SINGLE_EXAM' | 'SUBJECT_PACK' | 'COMBO_PACK' | 'SUBSCRIPTION';

export type TransactionStatus =
  | 'PENDING'
  | 'COMPLETED'
  | 'SUCCESS'
  | 'FAILED'
  | 'REFUNDED'
  | 'EXPIRED'
  | 'MANUAL_REVIEW';

export interface PackageSummaryItem {
  id: number;
  code: string;
  name: string;
  description?: string | null;
  packageType: PackageType;
  subjectId?: number | null;
  price: number;
  originalPrice?: number | null;
  examCount: number;
  durationDays?: number | null;
  aiDailyQuota?: number | null;
  isActive: boolean;
  createdAt?: string | null;
  updatedAt?: string | null;
}

export interface IncludedExamItem {
  id: number;
  examCode: string;
  title: string;
  subjectId: number;
  difficulty?: string;
  pricingType?: string;
  price?: number;
}

export interface PackageDetailItem extends PackageSummaryItem {
  exams: IncludedExamItem[];
}

export interface AdminPackagePayload {
  code?: string;
  name: string;
  description?: string;
  packageType: PackageType;
  subjectId?: number | null;
  price: number;
  originalPrice?: number | null;
  durationDays?: number | null;
  aiDailyQuota?: number | null;
  isActive?: boolean;
  examIds?: number[];
}

export interface AdminPackageUpdateRequest extends AdminPackagePayload {
  clearOriginalPrice?: boolean;
  clearDurationDays?: boolean;
  clearAiDailyQuota?: boolean;
  clearSubjectId?: boolean;
}

export interface PaymentOrderItem {
  transactionId: number;
  orderCode: string;
  amount: number;
  status: TransactionStatus;
  examId?: number | null;
  packageId?: number | null;
  itemName?: string | null;
  paymentMethod?: string | null;
  provider?: string | null;
  bankCode?: string | null;
  accountNumber?: string | null;
  accountName?: string | null;
  transferContent?: string | null;
  qrImageUrl?: string | null;
  qrUrl?: string | null;
  expiresAt?: string | null;
  paidAt?: string | null;
  createdAt?: string | null;
}

export interface UserExamAccessItem {
  id: number;
  userId: number;
  examId: number;
  examCode?: string | null;
  examTitle?: string | null;
  packageId?: number | null;
  transactionId?: number | null;
  grantedBy?: number | null;
  grantedAt?: string | null;
  expiresAt?: string | null;
  maxAttempts?: number | null;
  usedAttempts?: number | null;
  revokedAt?: string | null;
  active: boolean;
}

export interface TransactionItem {
  id: number;
  transactionCode: string;
  userId: number;
  transactionType: string;
  amount: number;
  receivedAmount?: number | null;
  status: TransactionStatus;
  examId?: number | null;
  packageId?: number | null;
  description?: string | null;
  paymentMethod?: string | null;
  provider?: string | null;
  providerTxId?: string | null;
  expiresAt?: string | null;
  paidAt?: string | null;
  createdAt?: string | null;
}

export interface AuditLogItem {
  id: number;
  userId?: number | null;
  userEmail?: string | null;
  userFullName?: string | null;
  action: string;
  entityType: string;
  entityId?: number | null;
  oldValue?: unknown;
  newValue?: unknown;
  ipAddress?: string | null;
  userAgent?: string | null;
  description?: string | null;
  createdAt?: string | null;
}

export interface PageResult<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  page: number;
  size: number;
}
