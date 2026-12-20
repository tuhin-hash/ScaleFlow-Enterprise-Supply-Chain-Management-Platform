/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{ts,tsx}'],
  darkMode: 'class',
  theme: {
    extend: {
      colors: {
        sf: {
          obsidian: '#06070A',
          graphite: '#0C0F15',
          charcoal: '#121620',
          slate: '#1A2030',
          border: 'rgba(148, 163, 184, 0.14)',
          orange: '#FF6B1A',
          'orange-bright': '#FF8642',
          cyan: '#00D4FF',
          blue: '#3B82F6',
        },
      },
      fontFamily: {
        display: ['"Space Grotesk"', '"Segoe UI"', 'system-ui', 'sans-serif'],
        sans: ['Inter', '"Segoe UI"', 'system-ui', 'sans-serif'],
        mono: ['"JetBrains Mono"', 'ui-monospace', 'SFMono-Regular', 'monospace'],
      },
      boxShadow: {
        'glass': '0 12px 40px -16px rgba(0, 0, 0, 0.75), inset 0 1px 0 0 rgba(255, 255, 255, 0.05)',
        'orange-glow': '0 0 28px -6px rgba(255, 107, 26, 0.45)',
        'cyan-glow': '0 0 28px -6px rgba(0, 212, 255, 0.35)',
      },
      backgroundImage: {
        'industrial-grid':
          'linear-gradient(to right, rgba(148,163,184,0.045) 1px, transparent 1px), linear-gradient(to bottom, rgba(148,163,184,0.045) 1px, transparent 1px)',
      },
    },
  },
  plugins: [],
};
