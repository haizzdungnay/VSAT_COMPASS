import { publishExam as publishExamApi } from './api/exams';

export {
  ApiError,
  clearAuthSession,
  formatFriendlyNetworkError,
  getStoredRefreshToken,
  getStoredToken,
  getStoredUser,
  mapBackendRoleToWebRole,
  refreshSession,
  setAuthSession
} from './api/session';
export type { AuthUser, LoginResult, WebRole } from './api/session';

export { resolveMediaUrl, triggerBlobDownload } from './api/client';

export * from './api/auth';
export * from './api/subjects';
export * from './api/dashboard';

export {
  addQuestionToExam,
  createExam,
  discardDraftExam,
  fetchExamDetail,
  fetchExamQuestions,
  fetchExams,
  fetchExamVariants,
  generateByMatrix,
  generateExamVariants,
  removeQuestionFromExam,
  submitExamForReview,
  updateExam
} from './api/exams';
export type { MatrixGenerationResult } from './api/exams';

export async function publishExam(id: number): Promise<boolean> {
  return publishExamApi(id);
}

export * from './api/questions';
export * from './api/blueprints';
export * from './api/media';
export * from './api/schedules';
export * from './api/adminSessions';
export * from './api/users';
export * from './api/tickets';
export * from './api/studentCbt';
export * from './api/admissions';
export * from './api/commerce';
export * from './api/auditLogs';
