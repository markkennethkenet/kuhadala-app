import request from 'supertest';
import { afterAll, beforeEach, describe, expect, it } from 'vitest';
import { pool } from '../src/db/pool.js';
import { PASSWORD, app, as, resetDb } from './helpers.js';

beforeEach(async () => {
  await resetDb();
});
afterAll(() => pool.end());

const register = (body: object) => request(app).post('/api/v1/auth/register').send(body);
const valid = { fullName: 'Maria Santos', email: 'Maria@Example.com', phone: '+63 917 555 0101', password: 'Secret123' };

describe('registration', () => {
  it('creates a customer account and signs it in', async () => {
    const res = await register(valid).expect(201);
    expect(res.body.user).toMatchObject({ email: 'maria@example.com', phone: '09175550101', role: 'CUSTOMER' });
    expect(res.body.tokens.accessToken).toBeTruthy();
    expect(res.body.tokens.refreshToken).toBeTruthy();
    const stored = await pool.query('SELECT password_hash FROM users WHERE email = $1', ['maria@example.com']);
    expect(stored.rows[0].password_hash).not.toContain('Secret123');
    expect(stored.rows[0].password_hash).toMatch(/^\$2[aby]\$/);
  });

  it('cannot be used to create staff accounts', async () => {
    const res = await register({ ...valid, role: 'DISPATCHER' }).expect(201);
    expect(res.body.user.role).toBe('CUSTOMER');
  });

  it('rejects duplicate emails regardless of case', async () => {
    await register(valid).expect(201);
    const res = await register({ ...valid, email: 'MARIA@example.com' }).expect(409);
    expect(res.body.error.code).toBe('EMAIL_TAKEN');
  });

  it('validates input', async () => {
    const weak = await register({ ...valid, password: 'short' }).expect(400);
    expect(weak.body.error.details.fields.password).toBeTruthy();
    await register({ ...valid, password: 'lettersonly' }).expect(400);
    await register({ ...valid, email: 'not-an-email' }).expect(400);
    await register({ ...valid, phone: '12345' }).expect(400);
    await register({ ...valid, fullName: '   ' }).expect(400);
    const badJson = await request(app).post('/api/v1/auth/register').set('Content-Type', 'application/json').send('{oops');
    expect(badJson.status).toBe(400);
    expect(badJson.body.error.code).toBe('INVALID_JSON');
  });

  it('strips control characters from text', async () => {
    const res = await register({ ...valid, fullName: 'Maria\u0000 Santos\u0007' }).expect(201);
    expect(res.body.user.fullName).toBe('Maria Santos');
  });
});

describe('login and sessions', () => {
  it('logs in with correct credentials only', async () => {
    await register({ ...valid, password: PASSWORD }).expect(201);
    const ok = await request(app).post('/api/v1/auth/login').send({ email: 'maria@example.com', password: PASSWORD }).expect(200);
    expect(ok.body.user.role).toBe('CUSTOMER');
    const bad = await request(app).post('/api/v1/auth/login').send({ email: 'maria@example.com', password: 'Wrong123' }).expect(401);
    expect(bad.body.error.code).toBe('INVALID_CREDENTIALS');
    const unknown = await request(app).post('/api/v1/auth/login').send({ email: 'nobody@example.com', password: PASSWORD }).expect(401);
    expect(unknown.body.error.code).toBe('INVALID_CREDENTIALS');
  });

  it('returns the session for the current user', async () => {
    const reg = await register(valid).expect(201);
    const me = await as(reg.body.tokens.accessToken).get('/api/v1/auth/me').expect(200);
    expect(me.body.user.email).toBe('maria@example.com');
  });

  it('rotates refresh tokens and revokes all sessions when an old one is reused', async () => {
    const reg = await register(valid).expect(201);
    const first = reg.body.tokens.refreshToken;

    const rotated = await request(app).post('/api/v1/auth/refresh').send({ refreshToken: first }).expect(200);
    const second = rotated.body.tokens.refreshToken;
    expect(second).not.toBe(first);
    await as(rotated.body.tokens.accessToken).get('/api/v1/auth/me').expect(200);

    // Reusing the rotated token looks like theft: it fails and kills the newer token too.
    await request(app).post('/api/v1/auth/refresh').send({ refreshToken: first }).expect(401);
    await request(app).post('/api/v1/auth/refresh').send({ refreshToken: second }).expect(401);
  });

  it('logout revokes the refresh token', async () => {
    const reg = await register(valid).expect(201);
    await request(app).post('/api/v1/auth/logout').send({ refreshToken: reg.body.tokens.refreshToken }).expect(204);
    await request(app).post('/api/v1/auth/refresh').send({ refreshToken: reg.body.tokens.refreshToken }).expect(401);
  });

  it('changing the password requires the current one and signs out other sessions', async () => {
    const reg = await register(valid).expect(201);
    const token = reg.body.tokens.accessToken;
    await as(token).post('/api/v1/auth/change-password', { currentPassword: 'Wrong999', newPassword: 'NewSecret456' }).expect(400);
    await as(token).post('/api/v1/auth/change-password', { currentPassword: 'Secret123', newPassword: 'NewSecret456' }).expect(204);
    await request(app).post('/api/v1/auth/refresh').send({ refreshToken: reg.body.tokens.refreshToken }).expect(401);
    await request(app).post('/api/v1/auth/login').send({ email: valid.email, password: 'NewSecret456' }).expect(200);
  });
});
