import React, { useRef, useState } from 'react';
import type { QuestionImportResult } from '../../types/exam';
import {
  downloadImportTemplate,
  triggerBlobDownload,
  uploadQuestionFile
} from '../../services/api';
import { getErrorMessage } from '../../utils/formatters';
import { ImportWordGuideCard } from './ImportWordGuideCard';
import { ImportDropzoneCard } from './ImportDropzoneCard';
import { ImportPreviewTable } from './ImportPreviewTable';

const SAMPLE_JSON_TEMPLATE = [
  {
    sheetName: 'PHAN_I_DUNG_SAI',
    rowNumber: 2,
    groupCode: 'GRP_ENG_L1',
    groupTitle: 'Bài nghe hội thoại 1',
    passageText: 'Ngữ liệu bài nghe tiếng Anh V-SAT...',
    subjectCode: 'ENG',
    questionType: 'TRUE_FALSE',
    difficulty: 'MEDIUM',
    questionText: 'Mệnh đề câu hỏi dựa trên bài nghe...',
    options: ['Ý a đúng', 'Ý b sai', 'Ý c đúng', 'Ý d sai'],
    correctAnswer: 'T,F,T,F',
    explanation: 'Giải thích chi tiết theo bài nghe',
    audioUrl: 'https://storage.vsatcompass.edu.vn/audio/eng_sample_01.mp3',
    maxPlays: 2
  }
];

export const ImportQuestions: React.FC = () => {
  const [selectedFile, setSelectedFile] = useState<File | null>(null);
  const [loading, setLoading] = useState(false);
  const [downloadingTemplate, setDownloadingTemplate] = useState(false);
  const [previewResult, setPreviewResult] = useState<QuestionImportResult | null>(null);
  const [commitResult, setCommitResult] = useState<QuestionImportResult | null>(null);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [showWordGuide, setShowWordGuide] = useState<boolean>(false);
  const [isDragging, setIsDragging] = useState<boolean>(false);
  const fileInputRef = useRef<HTMLInputElement>(null);

  const selectFile = (file: File) => {
    setSelectedFile(file);
    setPreviewResult(null);
    setCommitResult(null);
    setErrorMsg(null);
  };

  const handleFileChange = (e: React.ChangeEvent<HTMLInputElement>) => {
    if (e.target.files && e.target.files[0]) {
      selectFile(e.target.files[0]);
    }
  };

  const handleDrop = (e: React.DragEvent<HTMLDivElement>) => {
    e.preventDefault();
    setIsDragging(false);
    if (e.dataTransfer.files && e.dataTransfer.files[0]) {
      selectFile(e.dataTransfer.files[0]);
    }
  };

  const handleDownloadTemplate = async () => {
    try {
      setDownloadingTemplate(true);
      const blob = await downloadImportTemplate();
      triggerBlobDownload(blob, 'vsat_question_import_template.xlsx');
    } catch (err: unknown) {
      setErrorMsg(getErrorMessage(err, 'Không thể tải file mẫu'));
    } finally {
      setDownloadingTemplate(false);
    }
  };

  const handleDownloadJsonTemplate = () => {
    const blob = new Blob([JSON.stringify(SAMPLE_JSON_TEMPLATE, null, 2)], {
      type: 'application/json'
    });
    triggerBlobDownload(blob, 'vsat_question_import_template.json');
  };

  const handlePreview = async () => {
    if (!selectedFile) return;
    try {
      setLoading(true);
      setErrorMsg(null);
      const result = await uploadQuestionFile(selectedFile, true);
      setPreviewResult(result);
    } catch (err: unknown) {
      setErrorMsg(getErrorMessage(err, 'Lỗi khi kiểm tra file Excel'));
    } finally {
      setLoading(false);
    }
  };

  const handleCommit = async () => {
    if (!selectedFile) return;
    try {
      setLoading(true);
      setErrorMsg(null);
      const result = await uploadQuestionFile(selectedFile, false);
      setCommitResult(result);
    } catch (err: unknown) {
      setErrorMsg(getErrorMessage(err, 'Lỗi khi import câu hỏi vào cơ sở dữ liệu'));
    } finally {
      setLoading(false);
    }
  };

  const handleReset = () => {
    setSelectedFile(null);
    setPreviewResult(null);
    setCommitResult(null);
    setErrorMsg(null);
    if (fileInputRef.current) fileInputRef.current.value = '';
  };

  return (
    <div className="p-margin max-w-7xl mx-auto space-y-6">
      <div className="flex flex-col sm:flex-row justify-between items-start sm:items-center gap-4 bg-surface-container-lowest p-6 rounded-2xl border border-outline-variant/30 shadow-sm">
        <div>
          <h1 className="font-headline-lg text-on-surface flex items-center gap-2">
            <span className="material-symbols-outlined text-primary text-[32px]">cloud_upload</span>
            Import câu hỏi từ file Excel (.xlsx)
          </h1>
          <p className="text-body-md text-outline mt-1 flex items-center gap-2 flex-wrap">
            <span>
              Hỗ trợ nhập hàng loạt câu hỏi đơn và chùm câu hỏi đọc hiểu / ngữ liệu chung kèm KaTeX.
            </span>
            <span className="inline-flex items-center gap-1 px-2.5 py-0.5 rounded-full bg-primary/10 text-primary text-xs font-bold font-mono">
              Hỗ trợ: .xlsx, .json, .docx, .txt
            </span>
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={() => void handleDownloadTemplate()}
            disabled={downloadingTemplate}
            className="flex items-center gap-2 px-4 py-2.5 bg-secondary-container text-on-secondary-container hover:bg-secondary-container/80 rounded-xl font-label-md font-medium transition-colors border border-outline-variant/20 shadow-sm"
          >
            <span className="material-symbols-outlined text-[20px]">download</span>
            {downloadingTemplate ? 'Đang tải...' : 'Tải file Excel mẫu'}
          </button>

          <button
            type="button"
            onClick={handleDownloadJsonTemplate}
            className="flex items-center gap-1.5 px-3.5 py-2.5 bg-surface-container-high hover:bg-surface-container-highest text-on-surface rounded-xl font-label-md font-medium transition-colors border border-outline-variant/20 shadow-sm"
          >
            <span className="material-symbols-outlined text-[18px]">data_object</span>
            Tải mẫu JSON
          </button>

          <button
            type="button"
            onClick={() => setShowWordGuide((prev) => !prev)}
            className="flex items-center gap-1.5 px-3.5 py-2.5 bg-surface-container-high hover:bg-surface-container-highest text-on-surface rounded-xl font-label-md font-medium transition-colors border border-outline-variant/20 shadow-sm"
          >
            <span className="material-symbols-outlined text-[18px]">help_outline</span>
            {showWordGuide ? 'Ẩn hướng dẫn Word' : 'Hướng dẫn Word / TXT'}
          </button>
        </div>
      </div>

      {showWordGuide && <ImportWordGuideCard onClose={() => setShowWordGuide(false)} />}

      {errorMsg && (
        <div className="p-4 bg-error-container/20 border border-error/40 rounded-xl text-error flex items-start gap-3">
          <span className="material-symbols-outlined text-[22px] flex-shrink-0 mt-0.5">error</span>
          <div>
            <div className="font-bold text-body-md">Đã xảy ra lỗi</div>
            <div className="text-body-sm opacity-90">{errorMsg}</div>
          </div>
        </div>
      )}

      {commitResult && (
        <div className="p-6 bg-emerald-500/10 border border-emerald-500/30 rounded-2xl text-emerald-800 space-y-3">
          <div className="flex items-center gap-3">
            <span className="material-symbols-outlined text-emerald-600 text-[32px]">
              check_circle
            </span>
            <div>
              <h3 className="font-headline-sm text-emerald-900 font-bold">
                Import câu hỏi thành công!
              </h3>
              <p className="text-body-md text-emerald-700">
                Đã thêm thành công {commitResult.importedQuestions} câu hỏi
                {commitResult.createdGroups > 0
                  ? ` và tạo ${commitResult.createdGroups} chùm bài đọc`
                  : ''}{' '}
                vào ngân hàng câu hỏi.
              </p>
            </div>
          </div>
          <div className="flex gap-3 pt-2">
            <button
              type="button"
              onClick={handleReset}
              className="px-4 py-2 bg-emerald-600 text-white rounded-lg font-label-md font-semibold hover:bg-emerald-700 transition"
            >
              Tiếp tục import file khác
            </button>
          </div>
        </div>
      )}

      {!commitResult && (
        <ImportDropzoneCard
          fileInputRef={fileInputRef}
          selectedFile={selectedFile}
          isDragging={isDragging}
          loading={loading}
          onDraggingChange={setIsDragging}
          onFileChange={handleFileChange}
          onDrop={handleDrop}
          onReset={handleReset}
          onPreview={() => void handlePreview()}
        />
      )}

      {previewResult && !commitResult && (
        <ImportPreviewTable
          previewResult={previewResult}
          loading={loading}
          onReset={handleReset}
          onCommit={() => void handleCommit()}
        />
      )}
    </div>
  );
};
