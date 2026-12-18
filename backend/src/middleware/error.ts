import type { NextFunction, Request, Response } from 'express';
import multer from 'multer';
import { AppError } from '../lib/errors.js';

interface ErrorBody {
  error: { code: string; message: string; details?: unknown };
}

export function notFoundHandler(req: Request, res: Response<ErrorBody>): void {
  res.status(404).json({ error: { code: 'NOT_FOUND', message: `No route for ${req.method} ${req.path}` } });
}

export function errorHandler(err: unknown, req: Request, res: Response<ErrorBody>, _next: NextFunction): void {
  if (err instanceof AppError) {
    res.status(err.status).json({ error: { code: err.code, message: err.message, details: err.details } });
    return;
  }

  if (err instanceof multer.MulterError) {
    const tooLarge = err.code === 'LIMIT_FILE_SIZE';
    res.status(tooLarge ? 413 : 400).json({
      error: { code: tooLarge ? 'FILE_TOO_LARGE' : 'UPLOAD_ERROR', message: tooLarge ? 'Image is too large' : err.message },
    });
    return;
  }

  const e = err as { type?: string; status?: number; code?: string; constraint?: string };

  // Malformed JSON or an oversized body from express.json()
  if (e?.type === 'entity.parse.failed') {
    res.status(400).json({ error: { code: 'INVALID_JSON', message: 'Request body is not valid JSON' } });
    return;
  }
  if (e?.type === 'entity.too.large') {
    res.status(413).json({ error: { code: 'PAYLOAD_TOO_LARGE', message: 'Request body is too large' } });
    return;
  }

  // Database constraint violations that slipped past validation
  if (e?.code === '23505') {
    res.status(409).json({ error: { code: 'DUPLICATE', message: 'This record already exists' } });
    return;
  }
  if (e?.code === '23514' || e?.code === '23502' || e?.code === '22001') {
    res.status(400).json({ error: { code: 'VALIDATION_ERROR', message: 'Some values are not allowed' } });
    return;
  }
  if (e?.code === '23503') {
    res.status(409).json({ error: { code: 'REFERENCE_ERROR', message: 'A referenced record does not exist or is still in use' } });
    return;
  }

  console.error(`[error] ${req.method} ${req.originalUrl}`, err);
  res.status(500).json({ error: { code: 'INTERNAL_ERROR', message: 'Something went wrong. Please try again.' } });
}
