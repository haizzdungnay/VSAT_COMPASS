import React from 'react';
import { useEscapeKey } from '../../hooks/useEscapeKey';

export interface ModalShellProps {
  isOpen?: boolean;
  onClose: () => void;
  disableClose?: boolean;
  closeOnBackdropClick?: boolean;
  maxWidthClass?: string;
  zIndexClass?: string;
  backdropClassName?: string;
  panelClassName?: string;
  ariaLabelledBy?: string;
  ariaLabel?: string;
  header?: React.ReactNode;
  footer?: React.ReactNode;
  children: React.ReactNode;
}

/**
 * Shared accessible modal shell with Escape-key and backdrop dismissal.
 * Preserves outer `div.fixed.inset-0` contract required by acceptance checks (`WEB-005`).
 */
export const ModalShell: React.FC<ModalShellProps> = ({
  isOpen = true,
  onClose,
  disableClose = false,
  closeOnBackdropClick = true,
  maxWidthClass = 'max-w-lg',
  zIndexClass = 'z-50',
  backdropClassName = '',
  panelClassName = '',
  ariaLabelledBy,
  ariaLabel,
  header,
  footer,
  children
}) => {
  useEscapeKey(isOpen && !disableClose, () => {
    if (document.querySelector('[aria-labelledby="feedback-confirm-title"]')) {
      return;
    }
    onClose();
  });

  if (!isOpen) {
    return null;
  }

  return (
    <div
      className={`fixed inset-0 ${zIndexClass} bg-black/50 flex items-center justify-center p-4 ${backdropClassName}`.trim()}
      onClick={(event) => {
        if (closeOnBackdropClick && !disableClose && event.target === event.currentTarget) {
          onClose();
        }
      }}
    >
      <div
        role="dialog"
        aria-modal="true"
        aria-labelledby={ariaLabelledBy}
        aria-label={ariaLabel}
        className={`bg-surface-container-lowest w-full ${maxWidthClass} rounded-2xl border border-outline-variant/40 shadow-2xl overflow-hidden ${panelClassName}`.trim()}
      >
        {header}
        {children}
        {footer}
      </div>
    </div>
  );
};
