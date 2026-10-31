import { Logo } from "@/components/shell/Logo";

export default function AuthLayout({ children }: { children: React.ReactNode }) {
  return (
    <main className="relative flex min-h-dvh items-center justify-center overflow-hidden px-4 py-10">
      <div className="pointer-events-none absolute inset-0 overflow-hidden" aria-hidden>
        <div className="absolute inset-x-0 h-40 animate-scan bg-gradient-to-b from-transparent via-neon/[0.04] to-transparent" />
      </div>
      <div className="relative w-full max-w-sm">
        <div className="mb-8 flex justify-center">
          <Logo />
        </div>
        <div className="brackets rounded-2xl border border-line bg-panel/95 p-6 shadow-2xl backdrop-blur">{children}</div>
        <p className="mt-6 text-center font-mono text-[10px] uppercase tracking-[0.3em] text-faint">
          Restricted system · Two operatives only
        </p>
      </div>
    </main>
  );
}
