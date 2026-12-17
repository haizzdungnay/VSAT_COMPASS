export const ADMISSION_COMBOS = [
  { key: 'ALL', label: 'Tất cả tổ hợp' },
  { key: 'A00', label: 'A00 (Toán, Lí, Hóa)' },
  { key: 'A01', label: 'A01 (Toán, Lí, Anh)' },
  { key: 'D01', label: 'D01 (Toán, Văn, Anh)' },
  { key: 'B00', label: 'B00 (Toán, Hóa, Sinh)' },
  { key: 'C00', label: 'C00 (Văn, Sử, Địa)' }
] as const;

export const ADMISSION_UNIVERSITIES = [
  { code: 'ALL', name: 'Tất cả trường ĐH' },
  { code: 'HUB', name: 'HUB - ĐH Ngân hàng TP.HCM' },
  { code: 'UEL', name: 'UEL - ĐH Kinh tế - Luật (ĐHQG)' },
  { code: 'CTU', name: 'CTU - ĐH Cần Thơ' },
  { code: 'UFM', name: 'UFM - ĐH Tài chính - Marketing' },
  { code: 'HCMUS', name: 'HCMUS - ĐH Khoa học Tự nhiên' },
  { code: 'SGU', name: 'SGU - ĐH Sài Gòn' }
] as const;

export const ADMISSION_SCORE_PRESETS = [270, 300, 330, 360] as const;
