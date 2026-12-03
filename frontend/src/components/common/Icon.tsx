const paths = {
  mark: 'M3 7l9-4 9 4-9 4-9-4zm4 3v6c3 3 7 3 10 0v-6m4-3v7',
  calendar: 'M4 6h16a1 1 0 011 1v13a1 1 0 01-1 1H4a1 1 0 01-1-1V7a1 1 0 011-1zm3-3v6m10-6v6M3 11h18m-13 5h2m4 0h2',
  file: 'M6 3h8l4 4v14H6V3zm8 0v5h4m-9 4h6m-6 4h6',
  sliders: 'M4 6h6m4 0h6M4 12h10m4 0h2M4 18h2m4 0h10M10 4v4m4 2v4m-8 2v4',
  search: 'M16 10a6 6 0 11-12 0 6 6 0 0112 0zm-2 4 6 6',
  plus: 'M12 5v14M5 12h14',
  upload: 'M12 15V3m-4 4 4-4 4 4M4 15v5h16v-5',
  user: 'M16 8a4 4 0 11-8 0 4 4 0 018 0zM4 21v-2a8 5 0 0116 0v2',
  check: 'M5 12l4 4L19 6',
  close: 'M6 6l12 12M18 6 6 18',
} as const

export default function Icon({ name, size = 20 }: { name: keyof typeof paths; size?: number }) {
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor"
      strokeWidth="1.65" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d={paths[name]} />
    </svg>
  )
}
