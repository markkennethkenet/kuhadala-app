/**
 * Rebuilds the test database schema from the migrations once per test run.
 * Requires DATABASE_URL in .env.test to point at a disposable database.
 */
export default async function setup() {
  process.env.NODE_ENV = 'test';
  const { env } = await import('../src/config/env.js');
  if (!/test/i.test(new URL(env.databaseUrl).pathname)) {
    throw new Error('Refusing to run tests: the DATABASE_URL database name must contain "test"');
  }
  const { dropSchema, runMigrations } = await import('../src/db/migrate.js');
  const { pool } = await import('../src/db/pool.js');
  await dropSchema();
  await runMigrations(() => undefined);
  await pool.end();
}
