"use client";

import { Satellite } from "lucide-react";
import { useEffect, useState } from "react";
import { Card, CardHeader } from "@/components/ui/primitives";

/** "The Council" — templated, typewriter-style transmissions. */
export function Council({ messages }: { messages: string[] }) {
  const [line, setLine] = useState(0);
  const [chars, setChars] = useState(0);
  const key = messages.join("|");

  useEffect(() => {
    let l = 0;
    let c = 0;
    const tick = setInterval(() => {
      if (l >= messages.length) {
        clearInterval(tick);
        return;
      }
      c += 1;
      if (c > messages[l].length) {
        l += 1;
        c = 0;
      }
      setLine(l);
      setChars(c);
    }, 22);
    return () => clearInterval(tick);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [key]);

  return (
    <Card className="overflow-hidden">
      <CardHeader icon={Satellite} kicker="Encrypted feed" title="The Council" action={<span className="font-mono text-[10px] text-neon">● REC</span>} />
      <div className="space-y-2 p-4 font-mono text-[13px] leading-relaxed sm:p-5" aria-live="polite">
        {messages.map((m, i) => {
          if (i > line) return null;
          const text = i < line ? m : m.slice(0, chars);
          return (
            <p key={i} className={i === 0 ? "text-neon" : "text-dim"}>
              <span className="text-faint">[{String(i + 1).padStart(2, "0")}]</span> {text}
              {i === line && line < messages.length && <span className="ml-0.5 inline-block h-3.5 w-1.5 translate-y-0.5 animate-blink bg-neon" aria-hidden />}
            </p>
          );
        })}
      </div>
    </Card>
  );
}
