import fs from 'node:fs/promises';
import path from 'node:path';
import { env } from '../config/env.js';
import { pool } from './pool.js';

const MIGRATION_LOCK_ID = 727_274_001;

/**
 * Applies pending SQL files from MIGRATIONS_DIR in filename order. Each file
 * runs in its own transaction and is recorded in schema_migrations. An
 * advisory lock stops two processes from migrating at the same time.
 */
export async function runMigrations(log: (msg: string) => void = console.log): Promise<string[]> {
  const client = await pool.connect();
  const applied: string[] = [];
  try {
    await client.query('SELECT pg_advisory_lock($1)', [MIGRATION_LOCK_ID]);
    await client.query(
      'CREATE TABLE IF NOT EXISTS schema_migrations (name text PRIMARY KEY, applied_at timestamptz NOT NULL DEFAULT now())',
    );
    const done = new Set((await client.query<{ name: string }>('SELECT name FROM schema_migrations')).rows.map((r) => r.name));
    const files = (await fs.readdir(env.migrationsDir)).filter((f) => /^\d+_[\w-]+\.sql$/.test(f)).sort();

    for (const file of files) {
      if (done.has(file)) continue;
      const sql = await fs.readFile(path.join(env.migrationsDir, file), 'utf8');
      await client.query('BEGIN');
      try {
        await client.query(sql);
        await client.query('INSERT INTO schema_migrations (name) VALUES ($1)', [file]);
        await client.query('COMMIT');
      } catch (err) {
        await client.query('ROLLBACK');
        throw new Error(`Migration ${file} failed: ${(err as Error).message}`);
      }
      applied.push(file);
      log(`Applied migration ${file}`);
    }
    if (applied.length === 0) log('Database schema is up to date');
    return applied;
  } finally {
    await client.query('SELECT pg_advisory_unlock($1)', [MIGRATION_LOCK_ID]).catch(() => undefined);
    client.release();
  }
}

/** Drops everything in the public schema. Refuses to run in production. */
export async function dropSchema(): Promise<void> {
  if (env.isProduction) throw new Error('Refusing to drop the database schema in production');
  await pool.query('DROP SCHEMA public CASCADE; CREATE SCHEMA public;');
}
