import fs from 'node:fs';
import path from 'node:path';
import cors from 'cors';
import express from 'express';
import helmet from 'helmet';
import { env } from './config/env.js';
import { pool } from './db/pool.js';
import { errorHandler, notFoundHandler } from './middleware/error.js';
import { adminRouter } from './modules/admin/admin.routes.js';
import { authRouter } from './modules/auth/auth.routes.js';
import { getSettings } from './modules/business/settings.js';
import { catalogRouter, serviceAreaRouter } from './modules/catalog/catalog.routes.js';
import { customerRouter } from './modules/customer/customer.routes.js';
import { dispatchRouter } from './modules/dispatch/dispatch.routes.js';
import { notificationRouter } from './modules/notifications/notification.routes.js';
import { pabiliRouter } from './modules/pabili/pabili.routes.js';
import { partnerRouter } from './modules/partners/partner.routes.js';
import { webhookRouter } from './modules/payments/webhook.routes.js';
import { riderRouter } from './modules/rider/rider.routes.js';
import { storeRouter } from './modules/store/store.routes.js';

export function createApp() {
  const app = express();
  app.disable('x-powered-by');
  app.set('trust proxy', env.trustProxy);

  app.use(
    helmet({
      contentSecurityPolicy: {
        directives: {
          ...helmet.contentSecurityPolicy.getDefaultDirectives(),
          'upgrade-insecure-requests': env.isProduction ? [] : null,
        },
      },
    }),
  );
  app.use(cors({ origin: env.corsOrigins.length > 0 ? env.corsOrigins : false }));
  // PayMongo webhooks need the raw request body for HMAC signature verification.
  app.use('/api/v1/webhooks', express.raw({ type: 'application/json', limit: '256kb' }), webhookRouter);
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

  const publicDir = path.resolve(process.cwd(), 'public');
  const localApkPath = path.join(publicDir, 'downloads', 'kuhadala.apk');
  const getLocalApkInfo = () => {
    try {
      const stat = fs.statSync(localApkPath);
      if (!stat.isFile()) return null;
      return {
        available: true,
        downloadUrl: '/download/kuhadala.apk',
        fileName: 'kuhadala.apk',
        sizeBytes: stat.size,
        updatedAt: stat.mtime.toISOString(),
        versionName: '0.3.0-pilot',
        minAndroid: 'Android 8.0+',
      };
    } catch {
      return null;
    }
  };

  const api = express.Router();
  api.get('/apk-info', (_req, res) => {
    const info = getLocalApkInfo();
    if (!info) {
      res.json({ available: false });
      return;
    }
    res.json(info);
  });
  api.get('/app-config', async (_req, res) => {
    const s = await getSettings(pool);
    const localApk = getLocalApkInfo();
    res.json({
      defaultMinOrderCentavos: s.defaultMinOrderCentavos,
      supportPhone: s.supportPhone,
      supportFacebookUrl: s.supportFacebookUrl,
      latestAndroidVersionCode: s.latestAndroidVersionCode,
      androidDownloadUrl: s.androidDownloadUrl || (localApk ? localApk.downloadUrl : null),
      localApk,
      gcash: {
        enabled: s.gcashEnabled,
        mode: env.paymongoSecretKey ? 'PAYMONGO' : 'DIRECT',
        accountName: s.gcashAccountName,
        mobileNumber: s.gcashMobileNumber,
      },
      pabiliServiceFeeCentavos: s.pabiliServiceFeeCentavos,
      baseDeliveryFeeCentavos: s.baseDeliveryFeeCentavos,
      baseDeliveryDistanceKm: s.baseDeliveryDistanceKm,
      extraKmFeeCentavos: s.extraKmFeeCentavos,
      maxDeliveryDistanceKm: s.maxDeliveryDistanceKm,
    });
  });
  api.use('/auth', authRouter);
  api.use('/service-areas', serviceAreaRouter);
  api.use('/catalog', catalogRouter);
  api.use('/customer', customerRouter);
  api.use('/store', storeRouter);
  api.use('/dispatch', dispatchRouter);
  api.use('/rider', riderRouter);
  api.use('/notifications', notificationRouter);
  api.use('/pabili', pabiliRouter);
  api.use('/partners', partnerRouter);
  api.use('/admin', adminRouter);
  app.use('/api/v1', api);

  // Built-in web pages: landing page (/), admin dashboard (/admin) and public partner application form (/partner).
  app.use('/assets', express.static(path.join(publicDir, 'assets'), { maxAge: '1h', index: false }));
  app.get(['/download/kuhadala.apk', '/download/app'], (_req, res) => {
    if (!fs.existsSync(localApkPath)) {
      res.status(404).json({ error: 'APK file is not available yet.' });
      return;
    }
    res.type('application/vnd.android.package-archive');
    res.setHeader('Content-Disposition', 'attachment; filename="kuhadala.apk"');
    res.setHeader('Cache-Control', 'public, max-age=300');
    res.sendFile(localApkPath);
  });
  app.get('/', (_req, res) => res.sendFile(path.join(publicDir, 'index.html')));
  app.get(['/admin', '/admin/'], (_req, res) => res.sendFile(path.join(publicDir, 'admin.html')));
  app.get(['/partner', '/partner/'], (_req, res) => res.sendFile(path.join(publicDir, 'partner.html')));
  app.get(['/terms', '/terms/'], (_req, res) => res.sendFile(path.join(publicDir, 'terms.html')));
  app.get(['/privacy', '/privacy/'], (_req, res) => res.sendFile(path.join(publicDir, 'privacy.html')));
  app.get('/payment-result', (req, res) => {
    const ok = req.query.status === 'success';
    res.type('html').send(
      `<!doctype html><meta name="viewport" content="width=device-width,initial-scale=1"><title>Kuhadala Payment</title>` +
        `<body style="font-family:sans-serif;text-align:center;padding:48px 20px;background:#f2f4f2;color:#17201b">` +
        `<h2>${ok ? 'GCash payment received!' : 'Payment not completed'}</h2>` +
        `<p>${ok ? 'You can return to the Kuhadala app to track your order.' : 'Return to the Kuhadala app to try again.'}</p></body>`,
    );
  });

  app.use(notFoundHandler);
  app.use(errorHandler);
  return app;
}
