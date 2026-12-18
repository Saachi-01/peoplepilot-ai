import { cn } from '@/utils/cn';

const PALETTES = [
  'bg-blue-100 text-blue-700 ring-blue-200/70',
  'bg-violet-100 text-violet-700 ring-violet-200/70',
  'bg-emerald-100 text-emerald-700 ring-emerald-200/70',
  'bg-amber-100 text-amber-700 ring-amber-200/70',
  'bg-indigo-100 text-indigo-700 ring-indigo-200/70',
  'bg-rose-100 text-rose-700 ring-rose-200/70',
];

function getInitials(name: string): string {
  const parts = name.trim().split(/\s+/).filter(Boolean);
  if (parts.length === 0) return 'PP';
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase();
  return (parts[0][0] + parts[parts.length - 1][0]).toUpperCase();
}

function getToneIndex(seed: string): number {
  let hash = 0;
  for (let i = 0; i < seed.length; i += 1) {
    hash = (hash * 31 + seed.charCodeAt(i)) | 0;
  }
  return Math.abs(hash) % PALETTES.length;
}

interface AvatarProps {
  name: string;
  size?: 'sm' | 'md';
  className?: string;
}

export function Avatar({ name, size = 'md', className }: AvatarProps) {
  const palette = PALETTES[getToneIndex(name)];
  return (
    <span
      aria-hidden="true"
      className={cn(
        'inline-flex shrink-0 items-center justify-center rounded-full font-semibold ring-1',
        size === 'sm' ? 'h-7 w-7 text-[11px]' : 'h-9 w-9 text-xs',
        palette,
        className
      )}
    >
      {getInitials(name)}
    </span>
  );
}
