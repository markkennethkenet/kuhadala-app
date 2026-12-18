import { Router } from 'express';
import { rateLimit } from 'express-rate-limit';
import { z } from 'zod';
import { env } from '../../config/env.js';
import { pool } from '../../db/pool.js';
import { authenticate, getAuth } from '../../middleware/auth.js';
import { email, parse, password, phone, text } from '../../lib/validation.js';
import * as auth from './auth.service.js';

export const authRouter = Router();

const credentialLimiter = rateLimit({
  windowMs: 15 * 60 * 1000,
  limit: env.authRateLimitMax,
  standardHeaders: 'draft-8',
  legacyHeaders: false,
  message: { error: { code: 'RATE_LIMITED', message: 'Too many attempts. Please wait a few minutes and try again.' } },
});

const registerSchema = z.object({
  fullName: text(120),
  email,
  phone,
  password,
});

const loginSchema = z.object({
  email,
  password: z.string().min(1, 'Password is required').max(200),
});

const refreshSchema = z.object({ refreshToken: z.string().min(20).max(200) });

const changePasswordSchema = z.object({
  currentPassword: z.string().min(1).max(200),
  newPassword: password,
});

authRouter.post('/register', credentialLimiter, async (req, res) => {
  const input = parse(registerSchema, req.body);
  res.status(201).json(await auth.registerCustomer(input));
});

authRouter.post('/login', credentialLimiter, async (req, res) => {
  const input = parse(loginSchema, req.body);
  res.json(await auth.login(pool, input.email, input.password));
});

authRouter.post('/refresh', async (req, res) => {
  const { refreshToken } = parse(refreshSchema, req.body);
  res.json({ tokens: await auth.refresh(refreshToken) });
});

authRouter.post('/logout', async (req, res) => {
  const { refreshToken } = parse(refreshSchema, req.body);
  await auth.logout(pool, refreshToken);
  res.status(204).end();
});

authRouter.get('/me', authenticate, async (req, res) => {
  res.json(await auth.getSession(pool, getAuth(req).userId));
});

authRouter.post('/change-password', authenticate, credentialLimiter, async (req, res) => {
  const input = parse(changePasswordSchema, req.body);
  await auth.changePassword(getAuth(req).userId, input.currentPassword, input.newPassword);
  res.status(204).end();
});
