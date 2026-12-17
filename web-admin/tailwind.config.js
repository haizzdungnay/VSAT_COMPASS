/** @type {import('tailwindcss').Config} */
export default {
  content: [
    "./index.html",
    "./src/**/*.{js,ts,jsx,tsx}",
  ],
  darkMode: "class",
  theme: {
    extend: {
      colors: {
        // Authoritative Academic Navy & Warm Paper System
        "primary": "#1B3A6B",
        "primary-container": "#264D8A",
        "on-primary": "#FFFFFF",
        "on-primary-container": "#E8F0FA",
        "primary-fixed": "#E4ECF7",
        "primary-fixed-dim": "#B8CBE8",
        "on-primary-fixed": "#0E2142",
        "on-primary-fixed-variant": "#1B3A6B",
        "inverse-primary": "#9AB8E8",

        // Restrained Academic Slate-Teal
        "secondary": "#0F766E",
        "secondary-container": "#115E59",
        "on-secondary": "#FFFFFF",
        "on-secondary-container": "#F0FDFA",
        "secondary-fixed": "#CCFBF1",
        "secondary-fixed-dim": "#99F6E4",
        "on-secondary-fixed": "#0F3D39",
        "on-secondary-fixed-variant": "#115E59",

        // Warm Ink Slate
        "tertiary": "#334155",
        "tertiary-container": "#475569",
        "on-tertiary": "#FFFFFF",
        "on-tertiary-container": "#F1F5F9",
        "tertiary-fixed": "#E2E8F0",
        "tertiary-fixed-dim": "#CBD5E1",
        "on-tertiary-fixed": "#0F172A",
        "on-tertiary-fixed-variant": "#334155",

        // Paper-inspired Neutral Surfaces (zero lavender/purple wash)
        "surface": "#F7F8FA",
        "background": "#F7F8FA",
        "surface-bright": "#FFFFFF",
        "surface-container-lowest": "#FFFFFF",
        "surface-container-low": "#F3F5F8",
        "surface-container": "#ECEFF4",
        "surface-container-high": "#E2E7EF",
        "surface-container-highest": "#D8DFE9",
        "surface-variant": "#E5EAF1",
        "surface-dim": "#DCE2EA",
        "surface-tint": "#1B3A6B",
        "inverse-surface": "#1E293B",
        "inverse-on-surface": "#F8FAFC",

        // Text & Borders (WCAG AA+)
        "on-surface": "#111827",
        "on-background": "#111827",
        "on-surface-variant": "#475569",
        "outline": "#64748B",
        "outline-variant": "#CBD5E1",

        // Semantic Error
        "error": "#B91C1C",
        "on-error": "#FFFFFF",
        "error-container": "#FEE2E2",
        "on-error-container": "#7F1D1D"
      },
      borderRadius: {
        "DEFAULT": "0.125rem",
        "lg": "0.25rem",
        "xl": "0.5rem",
        "full": "9999px"
      },
      spacing: {
        "space-sm": "0.5rem",
        "space-xl": "2rem",
        "margin": "1.5rem",
        "margin-mobile": "1rem",
        "gutter": "1rem",
        "space-md": "0.75rem",
        "gutter-compact": "0.5rem",
        "space-lg": "1.25rem",
        "space-xs": "0.25rem"
      },
      fontFamily: {
        "sans": ["'Be Vietnam Pro'", "sans-serif"],
        "label-md": ["'Be Vietnam Pro'", "sans-serif"],
        "headline-lg": ["'Be Vietnam Pro'", "sans-serif"],
        "headline-sm": ["'Be Vietnam Pro'", "sans-serif"],
        "headline-lg-mobile": ["'Be Vietnam Pro'", "sans-serif"],
        "label-sm": ["'Be Vietnam Pro'", "sans-serif"],
        "label-lg": ["'Be Vietnam Pro'", "sans-serif"],
        "body-lg": ["'Be Vietnam Pro'", "sans-serif"],
        "body-sm": ["'Be Vietnam Pro'", "sans-serif"],
        "body-md": ["'Be Vietnam Pro'", "sans-serif"],
        "headline-md": ["'Be Vietnam Pro'", "sans-serif"]
      },
      fontSize: {
        "label-md": ["12px", { lineHeight: "16px", letterSpacing: "0.02em", fontWeight: "600" }],
        "headline-lg": ["30px", { lineHeight: "38px", letterSpacing: "-0.02em", fontWeight: "700" }],
        "headline-sm": ["18px", { lineHeight: "24px", fontWeight: "600" }],
        "headline-lg-mobile": ["24px", { lineHeight: "32px", letterSpacing: "-0.01em", fontWeight: "700" }],
        "label-sm": ["11px", { lineHeight: "14px", letterSpacing: "0.04em", fontWeight: "700" }],
        "label-lg": ["14px", { lineHeight: "20px", letterSpacing: "0.01em", fontWeight: "600" }],
        "body-lg": ["16px", { lineHeight: "24px", fontWeight: "400" }],
        "body-sm": ["12px", { lineHeight: "16px", fontWeight: "400" }],
        "body-md": ["14px", { lineHeight: "20px", fontWeight: "400" }],
        "headline-md": ["22px", { lineHeight: "28px", letterSpacing: "-0.01em", fontWeight: "600" }]
      }
    }
  },
  plugins: [],
}
