import express from 'express';
import helmet from 'helmet';
import { pathToFileURL } from 'node:url';
import { loadConfig } from './config.js';
import { createFirebaseAuthMiddleware, getFirebaseAuth } from './firebaseAuth.js';
import { createTigrisS3Client } from './s3Client.js';
import { BackupApiError, TigrisBackupService } from './backupService.js';

export function createApp({
  config = loadConfig(),
  verifyTokenFn = null,
  backupService = null
} = {}) {
  const app = express();
  app.set('trust proxy', 1);
  app.disable('x-powered-by');
  app.use(helmet());
  app.use(express.json({ limit: '64kb' }));

  const resolvedVerifyToken =
    verifyTokenFn ||
    (async (idToken) => {
      const auth = getFirebaseAuth(config);
      return auth.verifyIdToken(idToken, true);
    });

  const requireAuth = createFirebaseAuthMiddleware(resolvedVerifyToken);

  function getService() {
    if (backupService) return backupService;
    if (!config.isTigrisConfigured) {
      throw new BackupApiError(
        503,
        'TIGRIS_NOT_CONFIGURED',
        'لم يتم ضبط متغيرات بيئة Tigris على الخادم (TIGRIS_ACCESS_KEY_ID / TIGRIS_SECRET_ACCESS_KEY)'
      );
    }
    const s3 = createTigrisS3Client(config);
    return new TigrisBackupService({
      s3Client: s3,
      bucket: config.tigrisBucket,
      retentionCount: config.retentionCount
    });
  }

  app.get('/api/health', (_req, res) => {
    res.json({
      ok: true,
      provider: 'Tigris Object Storage',
      bucket: config.tigrisBucket,
      endpoint: config.tigrisEndpoint,
      tigrisConfigured: config.isTigrisConfigured
    });
  });

  app.get('/api/backups/status', requireAuth, async (req, res, next) => {
    try {
      const status = await getService().checkStatus(req.authUid);
      res.json(status);
    } catch (err) {
      next(err);
    }
  });

  app.get('/api/backups', requireAuth, async (req, res, next) => {
    try {
      const items = await getService().listBackups(req.authUid);
      res.json({
        provider: 'Tigris Object Storage',
        count: items.length,
        retentionLimit: config.retentionCount,
        items
      });
    } catch (err) {
      next(err);
    }
  });

  app.post('/api/backups/presign-upload', requireAuth, async (req, res, next) => {
    try {
      const { fileName, sha256, sizeBytes } = req.body || {};
      const result = await getService().presignUpload(req.authUid, {
        fileName,
        sha256,
        sizeBytes
      });
      res.json(result);
    } catch (err) {
      next(err);
    }
  });

  app.post('/api/backups/finalize', requireAuth, async (req, res, next) => {
    try {
      const { fileName } = req.body || {};
      const result = await getService().finalizeAndPrune(req.authUid, fileName);
      res.json(result);
    } catch (err) {
      next(err);
    }
  });

  app.get('/api/backups/:fileName/download-url', requireAuth, async (req, res, next) => {
    try {
      const result = await getService().presignDownload(req.authUid, req.params.fileName);
      res.json(result);
    } catch (err) {
      next(err);
    }
  });

  app.delete('/api/backups/:fileName', requireAuth, async (req, res, next) => {
    try {
      const result = await getService().deleteBackup(req.authUid, req.params.fileName);
      res.json(result);
    } catch (err) {
      next(err);
    }
  });

  app.use((err, _req, res, _next) => {
    if (err instanceof BackupApiError) {
      return res.status(err.status).json({
        error: err.code,
        message: err.message
      });
    }
    const status = err?.$metadata?.httpStatusCode;
    console.error('[TigrisBackupAPI] Request failed:', err?.name || 'Error', status || '');
    return res.status(502).json({
      error: 'TIGRIS_STORAGE_ERROR',
      message: 'تعذر إتمام العملية مع Tigris Object Storage'
    });
  });

  return app;
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  const config = loadConfig();
  const app = createApp({ config });
  app.listen(config.port, () => {
    console.log(`MAMO Tigris Backup API listening on port ${config.port} (bucket: ${config.tigrisBucket})`);
  });
}
