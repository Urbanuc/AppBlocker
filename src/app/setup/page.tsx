import type { Metadata } from "next";
import { Database, KeyRound, TerminalSquare } from "lucide-react";
import { Logo } from "@/components/shell/Logo";
import { isSupabaseConfigured } from "@/lib/env";

export const metadata: Metadata = { title: "Setup required" };

const STEPS = [
  {
    icon: Database,
    title: "Create a Supabase project",
    body: "supabase.com → New project. Then open SQL Editor and run supabase/migrations/20261031000000_nnn_control_schema.sql.",
  },
  {
    icon: KeyRound,
    title: "Add environment variables",
    body: "Copy .env.example to .env.local and set NEXT_PUBLIC_SUPABASE_URL and NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY (Project Settings → API). Never use the service-role key here.",
  },
  {
    icon: TerminalSquare,
    title: "Create the admin invite",
    body: "In the SQL Editor run: select public.create_bootstrap_invite(); — then restart the dev server and enlist at /register with that code.",
  },
];

export default function SetupPage() {
  const configured = isSupabaseConfigured();
  return (
    <main className="mx-auto flex min-h-dvh max-w-2xl flex-col justify-center px-4 py-12">
      <Logo />
      <p className="mt-10 font-mono text-[10px] uppercase tracking-[0.3em] text-alert">
        {configured ? "Backend linked" : "Backend offline"}
      </p>
      <h1 className="mt-2 text-3xl font-bold uppercase tracking-[0.08em]">
        {configured ? "Configuration detected" : "Setup required"}
      </h1>
      <p className="mt-3 text-dim">
        {configured
          ? "Supabase variables are present. Head to the login screen."
          : "NNN CONTROL needs a Supabase backend for authentication, the database and realtime sync. Complete these steps — the full guide is in README.md."}
      </p>
      <ol className="mt-8 space-y-3">
        {STEPS.map((s, i) => (
          <li key={s.title} className="flex gap-4 rounded-2xl border border-line bg-panel p-4">
            <span className="grid size-10 shrink-0 place-items-center rounded-xl border border-line-strong bg-panel-2 text-neon">
              <s.icon className="size-5" aria-hidden />
            </span>
            <div>
              <p className="font-mono text-[10px] uppercase tracking-[0.2em] text-faint">Step {i + 1}</p>
              <p className="font-semibold uppercase tracking-wide">{s.title}</p>
              <p className="mt-1 text-sm text-dim">{s.body}</p>
            </div>
          </li>
        ))}
      </ol>
    </main>
  );
}
