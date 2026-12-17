import type {
  PackageDetailItem,
  PackageSummaryItem,
  PackageType,
  PaymentOrderItem,
  TransactionItem,
  TransactionStatus,
  UserExamAccessItem
} from '../../types/commerce';

interface RawIncludedExamPayload {
  id: number | string;
  examCode?: string;
  title?: string;
  subjectId?: number | string;
  difficulty?: string;
  pricingType?: string;
  price?: number | string | null;
}

export interface RawPackageSummaryPayload {
  id: number | string;
  code?: string;
  name?: string;
  description?: string | null;
  packageType?: PackageType;
  subjectId?: number | string | null;
  price?: number | string | null;
  originalPrice?: number | string | null;
  examCount?: number | string | null;
  durationDays?: number | string | null;
  aiDailyQuota?: number | string | null;
  isActive?: boolean;
  createdAt?: string | null;
  updatedAt?: string | null;
}

export interface RawPackageDetailPayload extends RawPackageSummaryPayload {
  exams?: RawIncludedExamPayload[];
}

export interface RawPaymentOrderPayload {
  transactionId?: number | string;
  id?: number | string;
  orderCode?: string;
  transactionCode?: string;
  amount?: number | string | null;
  status?: TransactionStatus;
  examId?: number | string | null;
  packageId?: number | string | null;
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

export interface RawTransactionPayload {
  id: number | string;
  transactionCode?: string;
  userId?: number | string;
  transactionType?: string;
  amount?: number | string | null;
  receivedAmount?: number | string | null;
  status?: TransactionStatus;
  examId?: number | string | null;
  packageId?: number | string | null;
  description?: string | null;
  paymentMethod?: string | null;
  provider?: string | null;
  providerTxId?: string | null;
  expiresAt?: string | null;
  paidAt?: string | null;
  createdAt?: string | null;
}

export interface RawEntitlementPayload {
  id: number | string;
  userId?: number | string;
  examId?: number | string;
  examCode?: string | null;
  examTitle?: string | null;
  packageId?: number | string | null;
  transactionId?: number | string | null;
  grantedBy?: number | string | null;
  grantedAt?: string | null;
  expiresAt?: string | null;
  maxAttempts?: number | string | null;
  usedAttempts?: number | string | null;
  revokedAt?: string | null;
  active?: boolean;
}

function toNullableNumber(value: number | string | null | undefined): number | null {
  return value !== undefined && value !== null ? Number(value) : null;
}

export function mapPackageSummary(p: RawPackageSummaryPayload): PackageSummaryItem {
  return {
    id: Number(p.id),
    code: String(p.code || ''),
    name: String(p.name || ''),
    description: p.description ?? null,
    packageType: p.packageType || 'COMBO_PACK',
    subjectId: toNullableNumber(p.subjectId),
    price: Number(p.price ?? 0),
    originalPrice: toNullableNumber(p.originalPrice),
    examCount: Number(p.examCount ?? 0),
    durationDays: toNullableNumber(p.durationDays),
    aiDailyQuota: toNullableNumber(p.aiDailyQuota),
    isActive: p.isActive !== undefined ? Boolean(p.isActive) : true,
    createdAt: p.createdAt ?? null,
    updatedAt: p.updatedAt ?? null
  };
}

export function mapPackageDetail(p: RawPackageDetailPayload): PackageDetailItem {
  return {
    ...mapPackageSummary(p),
    exams: Array.isArray(p.exams)
      ? p.exams.map(ex => ({
          id: Number(ex.id),
          examCode: String(ex.examCode || `VSAT_${ex.id}`),
          title: String(ex.title || ''),
          subjectId: Number(ex.subjectId ?? 1),
          difficulty: ex.difficulty,
          pricingType: ex.pricingType,
          price: ex.price !== undefined && ex.price !== null ? Number(ex.price) : 0
        }))
      : []
  };
}

export function mapPaymentOrder(o: RawPaymentOrderPayload): PaymentOrderItem {
  return {
    transactionId: Number(o.transactionId ?? o.id ?? 0),
    orderCode: String(o.orderCode || o.transactionCode || ''),
    amount: Number(o.amount ?? 0),
    status: o.status || 'PENDING',
    examId: toNullableNumber(o.examId),
    packageId: toNullableNumber(o.packageId),
    itemName: o.itemName ?? null,
    paymentMethod: o.paymentMethod ?? 'VIETQR',
    provider: o.provider ?? 'VIETQR',
    bankCode: o.bankCode ?? null,
    accountNumber: o.accountNumber ?? null,
    accountName: o.accountName ?? null,
    transferContent: o.transferContent ?? o.orderCode ?? null,
    qrImageUrl: o.qrImageUrl ?? o.qrUrl ?? null,
    qrUrl: o.qrUrl ?? o.qrImageUrl ?? null,
    expiresAt: o.expiresAt ?? null,
    paidAt: o.paidAt ?? null,
    createdAt: o.createdAt ?? null
  };
}

export function mapTransaction(t: RawTransactionPayload): TransactionItem {
  return {
    id: Number(t.id),
    transactionCode: String(t.transactionCode || ''),
    userId: Number(t.userId ?? 0),
    transactionType: String(t.transactionType || 'PACKAGE'),
    amount: Number(t.amount ?? 0),
    receivedAmount: toNullableNumber(t.receivedAmount),
    status: t.status || 'PENDING',
    examId: toNullableNumber(t.examId),
    packageId: toNullableNumber(t.packageId),
    description: t.description ?? null,
    paymentMethod: t.paymentMethod ?? null,
    provider: t.provider ?? null,
    providerTxId: t.providerTxId ?? null,
    expiresAt: t.expiresAt ?? null,
    paidAt: t.paidAt ?? null,
    createdAt: t.createdAt ?? null
  };
}

export function mapEntitlement(a: RawEntitlementPayload): UserExamAccessItem {
  return {
    id: Number(a.id),
    userId: Number(a.userId ?? 0),
    examId: Number(a.examId ?? 0),
    examCode: a.examCode ?? null,
    examTitle: a.examTitle ?? null,
    packageId: toNullableNumber(a.packageId),
    transactionId: toNullableNumber(a.transactionId),
    grantedBy: toNullableNumber(a.grantedBy),
    grantedAt: a.grantedAt ?? null,
    expiresAt: a.expiresAt ?? null,
    maxAttempts: toNullableNumber(a.maxAttempts),
    usedAttempts:
      a.usedAttempts !== undefined && a.usedAttempts !== null ? Number(a.usedAttempts) : 0,
    revokedAt: a.revokedAt ?? null,
    active: Boolean(a.active)
  };
}
