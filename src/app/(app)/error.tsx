"use client";

import { TriangleAlert } from "lucide-react";
import { Button, Card } from "@/components/ui/primitives";

export default function AppError({ error, reset }: { error: Error & { digest?: string }; reset: () => void }) {
  return (
    <Card glow="alert" className="mx-auto mt-10 max-w-md p-6 text-center">
      <TriangleAlert className="mx-auto size-8 text-alert" aria-hidden />
      <h1 className="mt-3 text-lg font-bold uppercase tracking-[0.12em]">Signal lost</h1>
      <p className="mt-2 text-sm text-dim">{error.message || "Something went wrong loading this section."}</p>
      {error.digest && <p className="mt-1 font-mono text-[10px] text-faint">ref {error.digest}</p>}
      <Button variant="outline" className="mt-5" onClick={reset}>
        Retry
      </Button>
    </Card>
  );
}
