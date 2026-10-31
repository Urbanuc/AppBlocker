"use client";

import { AnimatePresence, motion } from "framer-motion";
import { ImageOff, LoaderCircle, Lock, PackageOpen } from "lucide-react";
import { useState, useTransition } from "react";
import { markDropViewed } from "@/app/actions/game";
import { useLive } from "@/components/shell/LiveProvider";
import { Card } from "@/components/ui/primitives";
import { formatDate } from "@/lib/game";
import type { DailyDrop } from "@/lib/types";

export function DropViewer({ drop, viewed, onOpened }: { drop: DailyDrop; viewed: boolean; onOpened?: () => void }) {
  const [open, setOpen] = useState(viewed);
  const [pending, start] = useTransition();
  const [error, setError] = useState<string | null>(null);
  const { celebrate } = useLive();

  const reveal = () =>
    start(async () => {
      setError(null);
      const res = await markDropViewed(drop.id);
      if (!res.ok) {
        setError(res.message);
        return;
      }
      setOpen(true);
      celebrate(res.data);
      onOpened?.();
    });

  return (
    <Card className="overflow-hidden">
      <AnimatePresence mode="wait" initial={false}>
        {!open ? (
          <motion.button
            key="sealed"
            type="button"
            onClick={reveal}
            disabled={pending}
            exit={{ opacity: 0, scale: 0.98 }}
            className="bg-grid-fine group relative flex aspect-[4/3] w-full flex-col items-center justify-center gap-4 p-6 text-center sm:aspect-[16/9]"
          >
            <span className="absolute inset-4 rounded-xl border border-dashed border-line-strong transition group-hover:border-neon/50" aria-hidden />
            <motion.span
              className="relative grid size-20 place-items-center rounded-2xl border border-neon/40 bg-neon-deep text-neon"
              animate={{ scale: [1, 1.05, 1] }}
              transition={{ repeat: Infinity, duration: 2.2 }}
            >
              {pending ? <LoaderCircle className="size-8 animate-spin" aria-hidden /> : <Lock className="size-8" aria-hidden />}
            </motion.span>
            <span className="relative">
              <span className="block font-mono text-[10px] uppercase tracking-[0.3em] text-alert">Classified · {formatDate(drop.publication_date)}</span>
              <span className="mt-2 block text-xl font-bold uppercase tracking-[0.12em]">Tap to open today&apos;s drop</span>
              <span className="mt-1 block text-sm text-dim">Opening is logged. Reporting in unlocks afterwards.</span>
            </span>
            {error && <span className="relative font-mono text-xs text-alert">{error}</span>}
          </motion.button>
        ) : (
          <motion.div key="open" initial={{ opacity: 0, filter: "blur(12px)" }} animate={{ opacity: 1, filter: "blur(0px)" }} transition={{ duration: 0.6 }}>
            {drop.image_signed ? (
              // eslint-disable-next-line @next/next/no-img-element
              <img src={drop.image_signed} alt={drop.title} className="max-h-[70vh] w-full bg-base object-contain" />
            ) : (
              <div className="bg-grid-fine grid aspect-[16/9] place-items-center text-faint">
                {drop.image_url ? <ImageOff className="size-8" aria-label="Image unavailable" /> : <PackageOpen className="size-10 text-neon" aria-hidden />}
              </div>
            )}
            <div className="border-t border-line p-4 sm:p-5">
              <p className="font-mono text-[10px] uppercase tracking-[0.3em] text-neon">Drop · {formatDate(drop.publication_date)}</p>
              <h2 className="mt-1 text-xl font-bold uppercase tracking-[0.08em]">{drop.title}</h2>
              {drop.caption && <p className="mt-2 whitespace-pre-line text-dim">{drop.caption}</p>}
            </div>
          </motion.div>
        )}
      </AnimatePresence>
    </Card>
  );
}
