import "server-only";
import { MEDIA_BUCKET } from "@/lib/env";
import type { ServerSupabase } from "@/lib/supabase/server";

export const MAX_UPLOAD_BYTES = 5 * 1024 * 1024;

const TYPES: Record<string, { ext: string; magic: (b: Uint8Array) => boolean }> = {
  "image/png": { ext: "png", magic: (b) => b[0] === 0x89 && b[1] === 0x50 && b[2] === 0x4e && b[3] === 0x47 },
  "image/jpeg": { ext: "jpg", magic: (b) => b[0] === 0xff && b[1] === 0xd8 && b[2] === 0xff },
  "image/gif": { ext: "gif", magic: (b) => b[0] === 0x47 && b[1] === 0x49 && b[2] === 0x46 && b[3] === 0x38 },
  "image/webp": {
    ext: "webp",
    magic: (b) =>
      b[0] === 0x52 && b[1] === 0x49 && b[2] === 0x46 && b[3] === 0x46 && b[8] === 0x57 && b[9] === 0x45 && b[10] === 0x42 && b[11] === 0x50,
  },
};

export type UploadResult = { ok: true; path: string } | { ok: false; message: string };

/** Returns the File from FormData if one was actually chosen. */
export function getFile(form: FormData, name: string): File | null {
  const f = form.get(name);
  return f instanceof File && f.size > 0 ? f : null;
}

/** Validates size, declared type AND file signature, then uploads with the user's session (storage RLS applies). */
export async function uploadImage(supabase: ServerSupabase, file: File, folder: string): Promise<UploadResult> {
  if (file.size > MAX_UPLOAD_BYTES) return { ok: false, message: "Image too large (max 5 MB)." };
  const type = TYPES[file.type];
  if (!type) return { ok: false, message: "Only PNG, JPEG, WEBP or GIF images are allowed." };
  const bytes = new Uint8Array(await file.arrayBuffer());
  if (bytes.length < 12 || !type.magic(bytes)) return { ok: false, message: "File content does not match an image type." };

  const path = `${folder}/${crypto.randomUUID()}.${type.ext}`;
  const { error } = await supabase.storage.from(MEDIA_BUCKET).upload(path, bytes, {
    contentType: file.type,
    cacheControl: "3600",
    upsert: false,
  });
  if (error) return { ok: false, message: "Upload rejected by storage. Check the bucket setup and permissions." };
  return { ok: true, path };
}

/** Deletes a stored object (best effort). */
export async function deleteObject(supabase: ServerSupabase, path: string | null | undefined) {
  if (!path) return;
  await supabase.storage.from(MEDIA_BUCKET).remove([path]);
}
