import type { Metadata } from "next";
import { LoginForm } from "@/components/auth/AuthForms";

export const metadata: Metadata = { title: "Login" };

export default async function LoginPage({ searchParams }: PageProps<"/login">) {
  const params = await searchParams;
  return (
    <>
      <p className="font-mono text-[10px] uppercase tracking-[0.3em] text-neon/80">Secure channel</p>
      <h1 className="mb-6 mt-1 text-xl font-bold uppercase tracking-[0.1em]">Identify yourself</h1>
      <LoginForm linkError={params.error === "link"} />
    </>
  );
}
