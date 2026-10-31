"use client";

import { AnimatePresence, motion } from "framer-motion";
import { Eye, PackageOpen, X } from "lucide-react";
import { useState } from "react";
import { formatDate } from "@/lib/game";
import type { DailyDrop } from "@/lib/types";

export function DropHistory({ drops, viewedIds }: { drops: DailyDrop[]; viewedIds: string[] }) {
  const [active, setActive] = useState<DailyDrop | null>(null);
  const viewed = new Set(viewedIds);
  return (
    <>
      <ul className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-4">
        {drops.map((d) => (
          <li key={d.id}>
            <button
              type="button"
              onClick={() => setActive(d)}
              className="group block w-full overflow-hidden rounded-xl border border-line bg-panel text-left transition hover:border-neon/40"
            >
              <span className="relative block aspect-square overflow-hidden bg-base">
                {d.image_signed ? (
                  // eslint-disable-next-line @next/next/no-img-element
                  <img src={d.image_signed} alt="" loading="lazy" className="size-full object-cover transition duration-500 group-hover:scale-105" />
                ) : (
                  <span className="bg-grid-fine grid size-full place-items-center text-faint">
                    <PackageOpen className="size-6" aria-hidden />
                  </span>
                )}
                {viewed.has(d.id) && (
                  <span className="absolute right-2 top-2 rounded-md bg-void/80 p-1 text-neon" title="Opened">
                    <Eye className="size-3" aria-label="Opened" />
                  </span>
                )}
              </span>
              <span className="block p-3">
                <span className="block font-mono text-[10px] uppercase tracking-[0.2em] text-faint">{formatDate(d.publication_date)}</span>
                <span className="mt-0.5 block truncate text-sm font-semibold">{d.title}</span>
              </span>
            </button>
          </li>
        ))}
      </ul>

      <AnimatePresence>
        {active && (
          <motion.div
            className="fixed inset-0 z-[65] flex items-end justify-center bg-void/80 backdrop-blur-sm sm:items-center sm:p-6"
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            onClick={() => setActive(null)}
          >
            <motion.div
              role="dialog"
              aria-label={active.title}
              initial={{ y: 40, opacity: 0 }}
              animate={{ y: 0, opacity: 1 }}
              exit={{ y: 40, opacity: 0 }}
              onClick={(e) => e.stopPropagation()}
              className="max-h-[92dvh] w-full max-w-2xl overflow-y-auto rounded-t-3xl border border-line-strong bg-panel sm:rounded-3xl"
            >
              <div className="flex items-center justify-between border-b border-line px-4 py-3">
                <span className="font-mono text-[10px] uppercase tracking-[0.25em] text-neon">Archive · {formatDate(active.publication_date)}</span>
                <button type="button" onClick={() => setActive(null)} className="grid size-9 place-items-center rounded-lg text-dim hover:bg-panel-2" aria-label="Close">
                  <X className="size-4" />
                </button>
              </div>
              {active.image_signed && (
                // eslint-disable-next-line @next/next/no-img-element
                <img src={active.image_signed} alt={active.title} className="max-h-[60dvh] w-full bg-base object-contain" />
              )}
              <div className="p-5">
                <h3 className="text-lg font-bold uppercase tracking-[0.08em]">{active.title}</h3>
                {active.caption && <p className="mt-2 whitespace-pre-line text-dim">{active.caption}</p>}
              </div>
            </motion.div>
          </motion.div>
        )}
      </AnimatePresence>
    </>
  );
}
