import React from 'react';
import { STUDENT_NAV_ITEMS } from '../../routes/routeConfig';

interface StudentNavBarProps {
  currentTab: string;
  onNavigate: (path: string) => void;
}

export const StudentNavBar: React.FC<StudentNavBarProps> = ({ currentTab, onNavigate }) => {
  return (
    <div className="bg-surface-container-lowest border-b border-outline-variant/30 px-3 sm:px-margin py-2.5">
      <div className="max-w-7xl mx-auto flex items-center gap-2 overflow-x-auto pb-0.5">
        {STUDENT_NAV_ITEMS.map((item) => {
          const isActive = item.activeTabs.includes(currentTab);
          return (
            <button
              key={item.path}
              type="button"
              onClick={() => onNavigate(item.path)}
              className={`px-3 py-1.5 rounded-lg text-xs font-bold flex items-center gap-1.5 whitespace-nowrap transition-all ${
                isActive
                  ? 'bg-primary text-on-primary shadow-sm'
                  : 'bg-surface-container hover:bg-surface-container-high text-on-surface-variant'
              }`}
            >
              <span
                className="material-symbols-outlined text-[16px]"
                aria-hidden={item.iconAriaHidden}
              >
                {item.icon}
              </span>
              <span>{item.label}</span>
            </button>
          );
        })}
      </div>
    </div>
  );
};
