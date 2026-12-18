import fs from 'node:fs';
import { createApp } from './app.js';
import { env } from './config/env.js';
import { pool } from './db/pool.js';

fs.mkdirSync(env.uploadDir, { recursive: true });

const server = createApp().listen(env.port, () => {
  console.log(`Kuhadala API listening on port ${env.port} (${env.nodeEnv})`);
});

function shutdown(signal: string) {
  console.log(`${signal} received, shutting down`);
  server.close(() => {
    pool.end().finally(() => process.exit(0));
  });
  setTimeout(() => process.exit(1), 10_000).unref();
}

process.on('SIGTERM', () => shutdown('SIGTERM'));
process.on('SIGINT', () => shutdown('SIGINT'));
