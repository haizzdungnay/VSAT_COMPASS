import React from 'react';

export interface PaginationBarProps {
  /** 0-indexed active page */
  page: number;
  totalPages: number;
  totalElements?: number;
  itemLabel?: string;
  disabled?: boolean;
  hideWhenSinglePage?: boolean;
  onPageChange: (nextPage: number) => void;
  className?: string;
}

export const PaginationBar: React.FC<PaginationBarProps> = ({
  page,
  totalPages,
  totalElements,
  itemLabel = 'bản ghi',
  disabled = false,
  hideWhenSinglePage = true,
  onPageChange,
  className = ''
}) => {
  const safeTotalPages = Math.max(1, totalPages);
  if (hideWhenSinglePage && safeTotalPages <= 1) {
    return null;
  }

  const canGoPrev = !disabled && page > 0;
  const canGoNext = !disabled && page + 1 < safeTotalPages;

  return (
    <div
      className={`p-4 border-t border-outline-variant/20 flex items-center justify-between gap-3 text-xs ${className}`.trim()}
    >
      <span className="text-outline">
        Trang {page + 1} / {safeTotalPages}
        {typeof totalElements === 'number' && (
          <span className="ml-2">
            · Tổng <strong className="text-on-surface">{totalElements.toLocaleString('vi-VN')}</strong> {itemLabel}
          </span>
        )}
      </span>
      <div className="flex items-center gap-2">
        <button
          type="button"
          disabled={!canGoPrev}
          onClick={() => onPageChange(Math.max(0, page - 1))}
          className="px-3 py-1.5 rounded-lg bg-surface-container-high hover:bg-surface-container-highest disabled:opacity-40 font-bold transition-colors"
        >
          Trang trước
        </button>
        <button
          type="button"
          disabled={!canGoNext}
          onClick={() => onPageChange(Math.min(safeTotalPages - 1, page + 1))}
          className="px-3 py-1.5 rounded-lg bg-surface-container-high hover:bg-surface-container-highest disabled:opacity-40 font-bold transition-colors"
        >
          Trang sau
        </button>
      </div>
    </div>
  );
};
