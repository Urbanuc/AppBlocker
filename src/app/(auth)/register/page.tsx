import type { Metadata } from "next";
import { RegisterForm } from "@/components/auth/AuthForms";

export const metadata: Metadata = { title: "Enlist" };

export default function RegisterPage() {
  return (
    <>
      <p className="font-mono text-[10px] uppercase tracking-[0.3em] text-neon/80">Invite only</p>
      <h1 className="mb-1 mt-1 text-xl font-bold uppercase tracking-[0.1em]">Enlistment</h1>
      <p className="mb-6 text-sm text-dim">Two seats exist in this operation. You need a one-time invite code from command.</p>
      <RegisterForm />
    </>
  );
}
