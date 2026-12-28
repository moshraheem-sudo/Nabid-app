/** @type {import('tailwindcss').Config} */
export default {
  darkMode: "class",
  content: ["./index.html", "./src/**/*.{ts,tsx}"],
  theme: {
    extend: {
      fontFamily: {
        sans: ["Cairo", "Segoe UI", "Tahoma", "system-ui", "sans-serif"],
      },
      colors: {
        nabd: {
          bg: "rgb(var(--nabd-bg) / <alpha-value>)",
          surface: "rgb(var(--nabd-surface) / <alpha-value>)",
          surfaceHigh: "rgb(var(--nabd-surface-high) / <alpha-value>)",
          border: "rgb(var(--nabd-border) / <alpha-value>)",
          text: "rgb(var(--nabd-text) / <alpha-value>)",
          muted: "rgb(var(--nabd-muted) / <alpha-value>)",
          coral: "#FE2C55",
          coralHover: "#e11d48",
          cyan: "#25F4EE",
          success: "#10B981",
          warning: "#F59E0B",
          danger: "#EF4444",
          info: "#3B82F6",
        },
      },
    },
  },
  plugins: [],
};
