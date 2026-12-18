import { pool } from '../db/pool.js';
import { seedDevData } from '../db/seed.js';

try {
  const seeded = await seedDevData();
  console.log(seeded ? 'Demo data seeded. See docs/SETUP.md for the test accounts.' : 'Database already has users; seed skipped.');
} catch (err) {
  console.error((err as Error).message);
  process.exitCode = 1;
} finally {
  await pool.end();
}
