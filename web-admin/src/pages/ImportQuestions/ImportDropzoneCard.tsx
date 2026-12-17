import React from 'react';

export interface ImportDropzoneCardProps {
  fileInputRef: React.RefObject<HTMLInputElement | null>;
  selectedFile: File | null;
  isDragging: boolean;
  loading: boolean;
  onDraggingChange: (dragging: boolean) => void;
  onFileChange: (e: React.ChangeEvent<HTMLInputElement>) => void;
  onDrop: (e: React.DragEvent<HTMLDivElement>) => void;
  onReset: () => void;
  onPreview: () => void;
}

export const ImportDropzoneCard: React.FC<ImportDropzoneCardProps> = ({
  fileInputRef,
  selectedFile,
  isDragging,
  loading,
  onDraggingChange,
  onFileChange,
  onDrop,
  onReset,
  onPreview
}) => {
  return (
    <div className="bg-surface-container-lowest p-6 rounded-2xl border border-outline-variant/30 space-y-4">
      <h2 className="font-headline-sm text-on-surface">
        1. Chọn file đề thi (.xlsx, .json, .docx, .txt)
      </h2>

      <div
        onClick={() => fileInputRef.current?.click()}
        onDragOver={(e) => {
          e.preventDefault();
          onDraggingChange(true);
        }}
        onDragLeave={() => onDraggingChange(false)}
        onDrop={onDrop}
        className={`border-2 border-dashed rounded-2xl p-8 text-center cursor-pointer transition-colors flex flex-col items-center justify-center gap-2 ${
          isDragging
            ? 'border-primary bg-primary/5'
            : 'border-outline-variant/60 hover:border-primary/60 bg-surface-container-low/30 hover:bg-surface-container-low/60'
        }`}
      >
        <input
          ref={fileInputRef}
          type="file"
          accept=".xlsx,.json,.docx,.txt"
          onChange={onFileChange}
          className="hidden"
        />
        <span className="material-symbols-outlined text-primary text-[48px]">upload_file</span>
        <div className="font-title-md text-on-surface">
          {selectedFile
            ? selectedFile.name
            : 'Nhấp hoặc kéo thả file (.xlsx, .json, .docx, .txt) vào đây'}
        </div>
        <div className="text-body-sm text-outline">
          {selectedFile
            ? `Kích thước: ${(selectedFile.size / 1024).toFixed(1)} KB`
            : 'Chấp nhận định dạng .xlsx, .json, .docx, hoặc .txt theo cấu trúc mẫu V-SAT'}
        </div>
      </div>

      <div className="flex justify-end gap-3 pt-2">
        {selectedFile && (
          <button
            type="button"
            onClick={onReset}
            disabled={loading}
            className="px-4 py-2 text-outline hover:text-on-surface font-label-md transition"
          >
            Hủy chọn
          </button>
        )}
        <button
          type="button"
          onClick={onPreview}
          disabled={!selectedFile || loading}
          className="flex items-center gap-2 px-6 py-2.5 bg-primary text-on-primary hover:bg-primary/90 disabled:opacity-50 rounded-xl font-label-md font-semibold transition shadow-sm"
        >
          <span className="material-symbols-outlined text-[20px]">
            {loading ? 'progress_activity' : 'fact_check'}
          </span>
          {loading ? 'Đang phân tích...' : 'Kiểm tra trước dữ liệu (Preview)'}
        </button>
      </div>
    </div>
  );
};
