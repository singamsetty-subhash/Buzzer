/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{js,ts,jsx,tsx}'],
  theme: {
    extend: {
      colors: {
        navy: {
          950: '#060B17',
          900: '#0B1324',
          800: '#111C33',
          700: '#1A2947',
          600: '#253961',
        },
      },
      fontFamily: {
        sans: ['Inter', 'system-ui', '-apple-system', 'sans-serif'],
        mono: ['JetBrains Mono', 'Fira Code', 'Consolas', 'monospace'],
      },
      animation: {
        'pulse-red': 'pulseRed 1.8s cubic-bezier(0.4, 0, 0.6, 1) infinite',
      },
      keyframes: {
        pulseRed: {
          '0%, 100%': { boxShadow: '0 0 0 0 rgba(239, 68, 68, 0.65), 0 0 60px rgba(239, 68, 68, 0.5)' },
          '50%': { boxShadow: '0 0 0 22px rgba(239, 68, 68, 0), 0 0 90px rgba(239, 68, 68, 0.75)' },
        },
      },
    },
  },
  plugins: [],
};
