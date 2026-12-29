import crypto from 'node:crypto';
import fs from 'node:fs/promises';
import path from 'node:path';
import multer from 'multer';
import { env } from '../../config/env.js';
import { badRequest } from '../../lib/errors.js';
import { r2DeleteObject, r2PutObject } from './r2.js';

/** Accepts one in-memory image field named "image". Content is verified by signature, not by the client's MIME type. */
export const imageUpload = multer({
  storage: multer.memoryStorage(),
  limits: { fileSize: env.maxUploadBytes, files: 1, fields: 0 },
}).single('image');

type ImageKind = { ext: 'jpg' | 'png' | 'webp'; mime: string };

function detectImage(buf: Buffer): ImageKind | null {
  if (buf.length >= 3 && buf[0] === 0xff && buf[1] === 0xd8 && buf[2] === 0xff) return { ext: 'jpg', mime: 'image/jpeg' };
  if (buf.length >= 8 && buf.subarray(0, 8).equals(Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]))) {
    return { ext: 'png', mime: 'image/png' };
  }
  if (buf.length >= 12 && buf.toString('ascii', 0, 4) === 'RIFF' && buf.toString('ascii', 8, 12) === 'WEBP') {
    return { ext: 'webp', mime: 'image/webp' };
  }
  return null;
}

/**
 * Saves an uploaded image to Cloudflare R2 (when R2_* env vars are set) or to
 * local UPLOAD_DIR/<folder>/ in development, and returns its public URL/path.
 */
export async function saveImage(file: Express.Multer.File | undefined, folder: 'products' | 'stores' | 'proofs' | 'pabili'): Promise<string> {
  if (!file) throw badRequest('Attach an image in the "image" field', undefined, 'IMAGE_REQUIRED');
  const kind = detectImage(file.buffer);
  if (!kind) throw badRequest('Only JPEG, PNG or WebP images are allowed', undefined, 'UNSUPPORTED_IMAGE');

  const name = `${crypto.randomUUID()}.${kind.ext}`;
  if (env.r2) {
    return r2PutObject(env.r2, `${folder}/${name}`, file.buffer, kind.mime);
  }

  const dir = path.join(env.uploadDir, folder);
  await fs.mkdir(dir, { recursive: true });
  await fs.writeFile(path.join(dir, name), file.buffer, { flag: 'wx' });
  return `/uploads/${folder}/${name}`;
}

/** Best-effort removal of a previously saved image (supports both local uploads and Cloudflare R2). */
export async function deleteImage(publicPath: string | null | undefined): Promise<void> {
  if (!publicPath) return;
  if (env.r2 && publicPath.startsWith(`${env.r2.publicUrl}/`)) {
    const key = publicPath.slice(env.r2.publicUrl.length + 1);
    await r2DeleteObject(env.r2, key).catch(() => undefined);
    return;
  }
  if (!publicPath.startsWith('/uploads/')) return;
  const resolved = path.resolve(env.uploadDir, publicPath.slice('/uploads/'.length));
  if (!resolved.startsWith(env.uploadDir + path.sep)) return;
  await fs.unlink(resolved).catch(() => undefined);
}
