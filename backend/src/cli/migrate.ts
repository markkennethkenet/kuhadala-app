import { runMigrations } from '../db/migrate.js';
import { pool } from '../db/pool.js';

try {
  await runMigrations();
} catch (err) {
  console.error((err as Error).message);
  process.exitCode = 1;
} finally {
  await pool.end();
}
