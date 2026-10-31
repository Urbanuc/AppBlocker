import { cn } from "@/lib/cn";

export function LogoMark({ className }: { className?: string }) {
  return (
    <svg viewBox="0 0 64 64" className={cn("size-8", className)} aria-hidden>
      <rect x="2" y="2" width="60" height="60" rx="14" fill="#050706" stroke="#3dff8b" strokeOpacity=".45" />
      <circle cx="32" cy="32" r="15" fill="none" stroke="#3dff8b" strokeWidth="3" />
      <path d="M32 10v10M32 44v10M10 32h10M44 32h10" stroke="#3dff8b" strokeWidth="3" strokeLinecap="round" />
      <circle cx="32" cy="32" r="4" fill="#ff4458" />
    </svg>
  );
}

export function Logo({ compact }: { compact?: boolean }) {
  return (
    <span className="flex items-center gap-2.5">
      <LogoMark />
      <span className="leading-none">
        <span className="block font-mono text-[15px] font-bold tracking-[0.22em] text-ink">
          NNN<span className="text-neon"> CONTROL</span>
        </span>
        {!compact && <span className="mt-1 block font-mono text-[9px] tracking-[0.3em] text-faint">COMMAND · CENTER · v1</span>}
      </span>
    </span>
  );
}
