import cors from 'cors';
import express from 'express';
import helmet from 'helmet';
import { env } from './config/env.js';
import { pool } from './db/pool.js';
import { errorHandler, notFoundHandler } from './middleware/error.js';
import { authRouter } from './modules/auth/auth.routes.js';
import { catalogRouter, serviceAreaRouter } from './modules/catalog/catalog.routes.js';
import { customerRouter } from './modules/customer/customer.routes.js';
import { dispatchRouter } from './modules/dispatch/dispatch.routes.js';
import { notificationRouter } from './modules/notifications/notification.routes.js';
import { riderRouter } from './modules/rider/rider.routes.js';
import { storeRouter } from './modules/store/store.routes.js';

export function createApp() {
  const app = express();
  app.disable('x-powered-by');
  app.set('trust proxy', env.trustProxy);

  app.use(helmet());
  app.use(cors({ origin: env.corsOrigins.length > 0 ? env.corsOrigins : false }));
  app.use(express.json({ limit: '100kb' }));

  if (!env.isTest) {
    app.use((req, res, next) => {
      const started = process.hrtime.bigint();
      res.on('finish', () => {
        const ms = Number(process.hrtime.bigint() - started) / 1e6;
        console.log(`${req.method} ${req.originalUrl} ${res.statusCode} ${ms.toFixed(1)}ms`);
      });
      next();
    });
  }

  app.get('/health', async (_req, res) => {
    try {
      await pool.query('SELECT 1');
      res.json({ status: 'ok' });
    } catch {
      res.status(503).json({ status: 'degraded', database: 'unreachable' });
    }
  });

  app.use(
    '/uploads',
    express.static(env.uploadDir, { index: false, dotfiles: 'deny', fallthrough: false, maxAge: '7d', immutable: true }),
  );

  const api = express.Router();
  api.use('/auth', authRouter);
  api.use('/service-areas', serviceAreaRouter);
  api.use('/catalog', catalogRouter);
  api.use('/customer', customerRouter);
  api.use('/store', storeRouter);
  api.use('/dispatch', dispatchRouter);
  api.use('/rider', riderRouter);
  api.use('/notifications', notificationRouter);
  app.use('/api/v1', api);

  app.use(notFoundHandler);
  app.use(errorHandler);
  return app;
}
