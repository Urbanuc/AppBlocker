import Link from "next/link";
import { buttonClass } from "@/components/ui/primitives";

export default function NotFound() {
  return (
    <main className="grid min-h-dvh place-items-center px-6 text-center">
      <div>
        <p className="font-mono text-6xl font-bold text-neon text-glow">404</p>
        <h1 className="mt-3 text-xl font-bold uppercase tracking-[0.12em]">Sector not found</h1>
        <p className="mt-2 text-sm text-dim">This area is classified or does not exist.</p>
        <Link href="/" className={`${buttonClass("outline")} mt-6`}>
          Return to base
        </Link>
      </div>
    </main>
  );
}
