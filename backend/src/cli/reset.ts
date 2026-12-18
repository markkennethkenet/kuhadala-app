import { dropSchema, runMigrations } from '../db/migrate.js';
import { pool } from '../db/pool.js';
import { seedDevData } from '../db/seed.js';

// Development only: wipes the database, re-applies migrations and seeds demo data.
try {
  await dropSchema();
  await runMigrations();
  await seedDevData();
  console.log('Database reset and seeded. See docs/SETUP.md for the test accounts.');
} catch (err) {
  console.error((err as Error).message);
  process.exitCode = 1;
} finally {
  await pool.end();
}
