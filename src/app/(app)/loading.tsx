export default function Loading() {
  return (
    <div className="space-y-5" aria-busy="true" aria-label="Loading">
      <div className="h-6 w-40 animate-pulse rounded-lg bg-panel-2" />
      <div className="h-48 animate-pulse rounded-2xl border border-line bg-panel" />
      <div className="grid gap-4 md:grid-cols-2">
        <div className="h-40 animate-pulse rounded-2xl border border-line bg-panel" />
        <div className="h-40 animate-pulse rounded-2xl border border-line bg-panel" />
      </div>
      <p className="text-center font-mono text-[10px] uppercase tracking-[0.3em] text-faint">Decrypting intel…</p>
    </div>
  );
}
