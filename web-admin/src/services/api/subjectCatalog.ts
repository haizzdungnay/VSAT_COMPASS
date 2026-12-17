import type { SubjectCode } from '../../types/exam';

export interface SubjectCatalogItem {
  id: number;
  code: SubjectCode;
  name: string;
}

export const SUBJECTS: SubjectCatalogItem[] = [
  { id: 1, code: 'MATH', name: 'Toán học' },
  { id: 2, code: 'ENG', name: 'Tiếng Anh' },
  { id: 3, code: 'PHY', name: 'Vật lí' },
  { id: 4, code: 'CHEM', name: 'Hóa học' },
  { id: 5, code: 'BIO', name: 'Sinh học' },
  { id: 6, code: 'HIS', name: 'Lịch sử' },
  { id: 7, code: 'GEO', name: 'Địa lí' },
  { id: 8, code: 'LIT', name: 'Ngữ văn' }
];

export function getSubjectNameById(id: number): string {
  const subject = SUBJECTS.find(sub => sub.id === id);
  return subject ? subject.name : `Môn #${id}`;
}
