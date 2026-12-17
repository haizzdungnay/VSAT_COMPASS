import React, { useState } from 'react';
import { resolveMediaUrl, uploadMediaFile } from '../../services/api';
import { getErrorMessage } from '../../utils/formatters';

export interface QuestionImageUploadFieldProps {
  imageUrl: string;
  onImageUrlChange: (value: string) => void;
}

export const QuestionImageUploadField: React.FC<QuestionImageUploadFieldProps> = ({
  imageUrl,
  onImageUrlChange
}) => {
  const [isUploadingImage, setIsUploadingImage] = useState(false);
  const [imageUploadError, setImageUploadError] = useState<string | null>(null);

  const handleUploadImage = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;
    setImageUploadError(null);
    setIsUploadingImage(true);
    try {
      const uploaded = await uploadMediaFile(file, 'QUESTION_IMAGE');
      onImageUrlChange(uploaded.url || uploaded.previewUrl || '');
    } catch (err: unknown) {
      setImageUploadError(getErrorMessage(err, 'Upload ảnh thất bại'));
    } finally {
      setIsUploadingImage(false);
    }
  };

  const trimmed = imageUrl.trim();
  const previewSrc = trimmed ? resolveMediaUrl(trimmed) || trimmed : null;

  return (
    <div className="p-3 rounded-xl bg-surface-container-low border border-outline-variant/30 space-y-2">
      <div className="flex items-center justify-between gap-2">
        <label className="font-label-md text-on-surface font-semibold">
          Hình ảnh minh họa câu hỏi (PNG/JPEG/WEBP, tối đa 5MB)
        </label>
        <label className="h-7 px-2.5 rounded border border-primary/40 bg-primary/10 text-primary hover:bg-primary/20 text-[11px] font-semibold inline-flex items-center gap-1 cursor-pointer">
          <span className="material-symbols-outlined text-[15px]">image</span>
          <span>{isUploadingImage ? 'Đang tải...' : 'Tải ảnh lên'}</span>
          <input
            type="file"
            accept="image/png,image/jpeg,image/webp"
            className="hidden"
            disabled={isUploadingImage}
            onChange={(e) => void handleUploadImage(e)}
          />
        </label>
      </div>
      <div className="flex items-center gap-2">
        <input
          type="text"
          value={imageUrl}
          onChange={(e) => onImageUrlChange(e.target.value)}
          placeholder="/api/v1/media/public/... hoặc https://cdn.vsatcompass.vn/images/questions/..."
          className="flex-1 h-8 px-2 text-body-sm bg-surface-container-lowest rounded border border-outline-variant/40 font-mono text-[12px]"
        />
        {imageUrl && (
          <button
            type="button"
            onClick={() => onImageUrlChange('')}
            className="h-8 px-2 rounded border border-outline-variant/40 text-[11px] text-outline hover:text-error"
          >
            Xóa
          </button>
        )}
      </div>
      {imageUploadError && (
        <p className="text-[11px] text-error font-medium">{imageUploadError}</p>
      )}
      {previewSrc && (
        <img
          src={previewSrc}
          alt="Preview câu hỏi"
          className="max-h-40 rounded-lg border border-outline-variant/30 object-contain bg-white"
        />
      )}
    </div>
  );
};
