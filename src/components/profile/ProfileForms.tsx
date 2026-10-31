"use client";

import { ImagePlus, Trash2 } from "lucide-react";
import { useActionState, useRef, useState, useTransition } from "react";
import { removeAvatar, updateProfile, uploadAvatar } from "@/app/actions/profile";
import { useLive } from "@/components/shell/LiveProvider";
import { Form, FormMessage, SubmitButton } from "@/components/ui/client";
import { Avatar, Button, Input, Label, Select } from "@/components/ui/primitives";
import { PLAYER_TITLES } from "@/lib/game";

export function ProfileForm({ username, title }: { username: string; title: string }) {
  const [state, action, busy] = useActionState(updateProfile, null);
  return (
    <Form action={action} busy={busy} state={state} className="space-y-4">
      <div>
        <Label htmlFor="username">Callsign</Label>
        <Input id="username" name="username" defaultValue={username} required minLength={3} maxLength={20} pattern="[A-Za-z0-9_\-]{3,20}" />
      </div>
      <div>
        <Label htmlFor="player_title">Player title</Label>
        <Select id="player_title" name="player_title" defaultValue={title}>
          {PLAYER_TITLES.map((t) => (
            <option key={t} value={t}>
              {t}
            </option>
          ))}
        </Select>
      </div>
      <FormMessage state={state} />
      <SubmitButton>Save dossier</SubmitButton>
    </Form>
  );
}

export function AvatarForm({ username, src }: { username: string; src: string | null }) {
  const [state, action, busy] = useActionState(uploadAvatar, null);
  const [preview, setPreview] = useState<string | null>(null);
  const [pending, start] = useTransition();
  const { toast } = useLive();
  const input = useRef<HTMLInputElement>(null);

  return (
    <Form action={action} busy={busy} state={state} className="flex flex-wrap items-center gap-4">
      <Avatar name={username} src={preview ?? src} size="xl" me />
      <div className="space-y-2">
        <input
          ref={input}
          type="file"
          name="avatar"
          accept="image/png,image/jpeg,image/webp,image/gif"
          className="sr-only"
          id="avatar-file"
          onChange={(e) => {
            const f = e.target.files?.[0];
            setPreview(f ? URL.createObjectURL(f) : null);
          }}
        />
        <div className="flex flex-wrap gap-2">
          <Button type="button" variant="outline" size="sm" onClick={() => input.current?.click()}>
            <ImagePlus className="size-3.5" aria-hidden /> Choose image
          </Button>
          {preview && <SubmitButton size="sm">Upload</SubmitButton>}
          {src && !preview && (
            <Button
              type="button"
              variant="ghost"
              size="sm"
              disabled={pending}
              onClick={() =>
                start(async () => {
                  const r = await removeAvatar();
                  toast({ title: r.ok ? "Avatar removed" : "Error", message: r.ok ? undefined : r.message, tone: r.ok ? "ok" : "danger" });
                })
              }
            >
              <Trash2 className="size-3.5" aria-hidden /> Remove
            </Button>
          )}
        </div>
        <p className="font-mono text-[10px] uppercase tracking-wider text-faint">PNG · JPG · WEBP · GIF · max 5 MB</p>
        <FormMessage state={state} />
      </div>
    </Form>
  );
}
