import React, { useState } from 'react';
import { resolveMediaUrl, uploadMediaFile } from '../../services/api';
import { getErrorMessage } from '../../utils/formatters';

export interface QuestionGroupMediaSectionProps {
  hasGroup: boolean;
  onHasGroupChange: (checked: boolean) => void;
  groupTitle: string;
  onGroupTitleChange: (value: string) => void;
  passageText: string;
  onPassageTextChange: (value: string) => void;
  audioUrl: string;
  onAudioUrlChange: (value: string) => void;
  audioObjectKey: string;
  onAudioObjectKeyChange: (value: string) => void;
  audioPreviewUrl: string;
  onAudioPreviewUrlChange: (value: string) => void;
  maxPlays: number;
  onMaxPlaysChange: (value: number) => void;
}

export const QuestionGroupMediaSection: React.FC<QuestionGroupMediaSectionProps> = ({
  hasGroup,
  onHasGroupChange,
  groupTitle,
  onGroupTitleChange,
  passageText,
  onPassageTextChange,
  audioUrl,
  onAudioUrlChange,
  audioObjectKey,
  onAudioObjectKeyChange,
  audioPreviewUrl,
  onAudioPreviewUrlChange,
  maxPlays,
  onMaxPlaysChange
}) => {
  const [isUploadingAudio, setIsUploadingAudio] = useState(false);
  const [audioUploadError, setAudioUploadError] = useState<string | null>(null);

  const previewSource = audioObjectKey ? audioPreviewUrl : audioUrl.trim();
  const resolvedAudioPreview = previewSource
    ? resolveMediaUrl(previewSource) || previewSource
    : null;

  const handleUploadAudio = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;
    setAudioUploadError(null);
    setIsUploadingAudio(true);
    try {
      const uploaded = await uploadMediaFile(file, 'EXAM_AUDIO');
      onAudioObjectKeyChange(uploaded.objectKey);
      onAudioPreviewUrlChange(uploaded.previewUrl || '');
      onAudioUrlChange('');
    } catch (err: unknown) {
      setAudioUploadError(getErrorMessage(err, 'Upload MP3 thất bại'));
    } finally {
      setIsUploadingAudio(false);
    }
  };

  return (
    <div className="p-4 rounded-xl bg-surface-container-low border border-outline-variant/30 space-y-3">
      <div className="flex items-center justify-between">
        <label className="flex items-center gap-2 cursor-pointer font-label-md text-on-surface font-semibold">
          <input
            type="checkbox"
            checked={hasGroup}
            onChange={(e) => onHasGroupChange(e.target.checked)}
            className="rounded border-outline-variant/40 text-primary focus:ring-primary h-4 w-4"
          />
          <span>Câu hỏi có ngữ liệu nhóm / bài đọc / file nghe Tiếng Anh (Question Group)</span>
        </label>
        {hasGroup && (
          <span className="text-[11px] text-primary font-medium">
            Hỗ trợ Audio Listening V-SAT
          </span>
        )}
      </div>

      {hasGroup && (
        <div className="space-y-3 pt-2 border-t border-outline-variant/20">
          <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
            <div className="space-y-1">
              <label className="font-label-sm text-outline">Tiêu đề ngữ liệu chung</label>
              <input
                type="text"
                value={groupTitle}
                onChange={(e) => onGroupTitleChange(e.target.value)}
                placeholder="VD: Part 1 - Short Conversations"
                className="w-full h-8 px-2 text-body-sm bg-surface-container-lowest rounded border border-outline-variant/40"
              />
            </div>

            <div className="space-y-1">
              <div className="flex items-center justify-between gap-2">
                <label className="font-label-sm text-outline">
                  File nghe Tiếng Anh (Audio URL hoặc Upload MP3)
                </label>
                {audioObjectKey && (
                  <span className="text-[10px] font-bold px-2 py-0.5 rounded-full bg-emerald-100 text-emerald-800">
                    Audio bảo vệ (Presigned URL)
                  </span>
                )}
              </div>
              <div className="flex items-center gap-2">
                {audioObjectKey ? (
                  <div
                    className="flex-1 h-8 px-2.5 bg-emerald-50/70 rounded border border-emerald-300 flex items-center text-[12px] font-mono text-emerald-900 truncate"
                    title={audioObjectKey}
                  >
                    {audioObjectKey}
                  </div>
                ) : (
                  <input
                    type="text"
                    value={audioUrl}
                    onChange={(e) => onAudioUrlChange(e.target.value)}
                    placeholder="https://cdn.vsatcompass.vn/audio/part1.mp3"
                    className="flex-1 h-8 px-2 text-body-sm bg-surface-container-lowest rounded border border-outline-variant/40 font-mono text-[12px]"
                  />
                )}
                <label className="h-8 px-2.5 rounded border border-primary/40 bg-primary/10 text-primary hover:bg-primary/20 text-[11px] font-semibold inline-flex items-center gap-1 cursor-pointer shrink-0">
                  <span className="material-symbols-outlined text-[15px]">upload_file</span>
                  <span>
                    {isUploadingAudio ? 'Đang tải...' : audioObjectKey ? 'Đổi MP3' : 'Upload MP3'}
                  </span>
                  <input
                    type="file"
                    accept="audio/mpeg,.mp3"
                    className="hidden"
                    disabled={isUploadingAudio}
                    onChange={(e) => void handleUploadAudio(e)}
                  />
                </label>
                {(audioUrl || audioObjectKey) && (
                  <button
                    type="button"
                    onClick={() => {
                      onAudioUrlChange('');
                      onAudioObjectKeyChange('');
                      onAudioPreviewUrlChange('');
                    }}
                    className="h-8 px-2 rounded border border-outline-variant/40 text-[11px] text-outline hover:text-error"
                    title="Xóa file nghe"
                  >
                    Xóa
                  </button>
                )}
              </div>
            </div>
          </div>

          {resolvedAudioPreview && (
            <div className="p-2.5 rounded-lg bg-surface-container-lowest border border-outline-variant/30 space-y-1">
              <div className="text-[11px] font-bold text-primary flex items-center gap-1">
                <span className="material-symbols-outlined text-[16px]">headphones</span>
                <span>Nghe thử Audio Listening:</span>
              </div>
              <audio controls preload="none" src={resolvedAudioPreview} className="w-full h-8" />
            </div>
          )}

          <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
            <div className="space-y-1">
              <label className="font-label-sm text-outline">
                Số lượt nghe tối đa (maxPlays, mặc định: 2)
              </label>
              <input
                type="number"
                min={1}
                max={10}
                value={maxPlays}
                onChange={(e) => onMaxPlaysChange(Math.max(1, parseInt(e.target.value, 10) || 2))}
                className="w-full h-8 px-2 text-body-sm bg-surface-container-lowest rounded border border-outline-variant/40 font-mono"
              />
            </div>

            <div className="space-y-1">
              <label className="font-label-sm text-outline">
                Đoạn văn đọc hiểu chung (Passage Text, tùy chọn)
              </label>
              <textarea
                rows={2}
                value={passageText}
                onChange={(e) => onPassageTextChange(e.target.value)}
                placeholder="Nội dung bài đọc chung..."
                className="w-full p-2 text-body-sm bg-surface-container-lowest rounded border border-outline-variant/40"
              />
            </div>
          </div>

          {audioUploadError && (
            <p className="text-[11px] text-error font-medium">{audioUploadError}</p>
          )}
        </div>
      )}
    </div>
  );
};
