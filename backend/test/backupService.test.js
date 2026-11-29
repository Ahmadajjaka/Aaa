import test from 'node:test';
import assert from 'node:assert/strict';
import http from 'node:http';
import {
  DeleteObjectCommand,
  DeleteObjectsCommand,
  GetObjectCommand,
  HeadObjectCommand,
  ListObjectsV2Command,
  PutObjectCommand,
  S3Client
} from '@aws-sdk/client-s3';
import { getSignedUrl } from '@aws-sdk/s3-request-presigner';
import { TigrisBackupService, validateBackupFileName, buildUserBackupKey } from '../src/backupService.js';
import { createApp } from '../src/server.js';

function createInMemoryS3Mock() {
  const store = new Map(); // key -> { bodySize, lastModified, metadata }
  return {
    store,
    async send(cmd) {
      if (cmd instanceof ListObjectsV2Command) {
        const prefix = cmd.input.Prefix || '';
        const contents = [];
        for (const [key, val] of store.entries()) {
          if (key.startsWith(prefix)) {
            contents.push({
              Key: key,
              Size: val.bodySize,
              LastModified: val.lastModified
            });
          }
        }
        return { Contents: contents };
      }
      if (cmd instanceof HeadObjectCommand) {
        const entry = store.get(cmd.input.Key);
        if (!entry) {
          const err = new Error('NotFound');
          err.name = 'NotFound';
          err.$metadata = { httpStatusCode: 404 };
          throw err;
        }
        return {
          ContentLength: entry.bodySize,
          LastModified: entry.lastModified,
          Metadata: entry.metadata
        };
      }
      if (cmd instanceof DeleteObjectCommand) {
        store.delete(cmd.input.Key);
        return {};
      }
      if (cmd instanceof DeleteObjectsCommand) {
        for (const obj of cmd.input.Delete.Objects || []) {
          store.delete(obj.Key);
        }
        return {};
      }
      throw new Error(`Unexpected command: ${cmd.constructor.name}`);
    }
  };
}

async function startTestServer(app) {
  return new Promise((resolve) => {
    const server = http.createServer(app);
    server.listen(0, '127.0.0.1', () => {
      const addr = server.address();
      resolve({ server, baseUrl: `http://127.0.0.1:${addr.port}` });
    });
  });
}

test('presigned URLs work with real @aws-sdk/client-s3 for Tigris t3.storage.dev', async () => {
  const realS3 = new S3Client({
    region: 'auto',
    endpoint: 'https://t3.storage.dev',
    credentials: {
      accessKeyId: 'tid_dummy_test_key_id',
      secretAccessKey: 'tsec_dummy_test_secret_key'
    }
  });
  const url = await getSignedUrl(
    realS3,
    new PutObjectCommand({
      Bucket: 'mamo-backups',
      Key: 'backups/user-123/mamo_backup_20261128_120000.mamo.enc',
      ContentType: 'application/octet-stream',
      Metadata: { sha256: 'a'.repeat(64), uid: 'user-123' }
    }),
    { expiresIn: 120 }
  );
  assert.ok(url.startsWith('https://'));
  assert.ok(url.includes('t3.storage.dev'));
  assert.ok(url.includes('X-Amz-Signature='));
  assert.ok(!url.includes('tsec_dummy_test_secret_key'));
});

test('path traversal and non-.mamo.enc filenames are rejected', () => {
  assert.throws(() => validateBackupFileName('../other/secret.mamo.enc'));
  assert.throws(() => validateBackupFileName('backups/u2/file.mamo.enc'));
  assert.throws(() => validateBackupFileName('backup.db'));
  const built = buildUserBackupKey('uid_ahmed', 'mamo_backup_20261128_120000.mamo.enc');
  assert.equal(built.key, 'backups/uid_ahmed/mamo_backup_20261128_120000.mamo.enc');
});

test('API enforces Firebase Auth, user isolation, deduplication, 7-backup retention, download & delete', async () => {
  const s3Mock = createInMemoryS3Mock();
  const service = new TigrisBackupService({
    s3Client: s3Mock,
    bucket: 'mamo-backups',
    retentionCount: 7,
    signUrl: async (_client, cmd, { expiresIn }) => {
      const op = cmd instanceof PutObjectCommand ? 'put' : cmd instanceof GetObjectCommand ? 'get' : 'other';
      return `https://t3.storage.dev/signed/${op}/${encodeURIComponent(cmd.input.Key)}?exp=${expiresIn}`;
    }
  });

  const tokens = {
    'token-ahmed': { uid: 'uid_ahmed', email: 'ahmed@example.com' },
    'token-other': { uid: 'uid_other', email: 'other@example.com' }
  };

  const app = createApp({
    config: {
      tigrisBucket: 'mamo-backups',
      tigrisEndpoint: 'https://t3.storage.dev',
      isTigrisConfigured: true,
      retentionCount: 7
    },
    verifyTokenFn: async (token) => {
      if (!tokens[token]) throw new Error('Invalid token');
      return tokens[token];
    },
    backupService: service
  });

  const { server, baseUrl } = await startTestServer(app);

  try {
    // 1. Unauthenticated request blocked with 401
    const unauthRes = await fetch(`${baseUrl}/api/backups`);
    assert.equal(unauthRes.status, 401);

    // 2. Upload 8 distinct backups for uid_ahmed -> retention keeps latest 7
    const hashes = [];
    for (let i = 1; i <= 8; i++) {
      const fileName = `mamo_backup_20261128_00000${i}.mamo.enc`;
      const sha = `${i}`.repeat(64);
      hashes.push({ fileName, sha });

      const presignRes = await fetch(`${baseUrl}/api/backups/presign-upload`, {
        method: 'POST',
        headers: {
          Authorization: 'Bearer token-ahmed',
          'Content-Type': 'application/json'
        },
        body: JSON.stringify({ fileName, sha256: sha, sizeBytes: 1024 + i })
      });
      assert.equal(presignRes.status, 200);
      const presignJson = await presignRes.json();
      assert.equal(presignJson.alreadyExists, false);
      assert.ok(presignJson.key === `backups/uid_ahmed/${fileName}`);

      // Simulate S3 PUT succeeding
      s3Mock.store.set(presignJson.key, {
        bodySize: 1024 + i,
        lastModified: new Date(1700000000000 + i * 1000),
        metadata: { sha256: sha, uid: 'uid_ahmed' }
      });

      const finRes = await fetch(`${baseUrl}/api/backups/finalize`, {
        method: 'POST',
        headers: {
          Authorization: 'Bearer token-ahmed',
          'Content-Type': 'application/json'
        },
        body: JSON.stringify({ fileName })
      });
      assert.equal(finRes.status, 200);
    }

    // 3. Verify only 7 backups remain for uid_ahmed (oldest #1 pruned)
    const listRes = await fetch(`${baseUrl}/api/backups`, {
      headers: { Authorization: 'Bearer token-ahmed' }
    });
    assert.equal(listRes.status, 200);
    const listJson = await listRes.json();
    assert.equal(listJson.count, 7);
    assert.ok(!listJson.items.some((x) => x.name === 'mamo_backup_20261128_000001.mamo.enc'));

    // 4. Duplicate upload prevention on retry
    const dupRes = await fetch(`${baseUrl}/api/backups/presign-upload`, {
      method: 'POST',
      headers: {
        Authorization: 'Bearer token-ahmed',
        'Content-Type': 'application/json'
      },
      body: JSON.stringify({
        fileName: 'mamo_backup_20261128_retry.mamo.enc',
        sha256: hashes[7].sha,
        sizeBytes: 1032
      })
    });
    const dupJson = await dupRes.json();
    assert.equal(dupJson.alreadyExists, true);

    // 5. Cross-user isolation: uid_other cannot see, download, or delete uid_ahmed's backups
    const otherListRes = await fetch(`${baseUrl}/api/backups`, {
      headers: { Authorization: 'Bearer token-other' }
    });
    const otherListJson = await otherListRes.json();
    assert.equal(otherListJson.count, 0);

    const otherDownloadRes = await fetch(
      `${baseUrl}/api/backups/mamo_backup_20261128_000008.mamo.enc/download-url`,
      { headers: { Authorization: 'Bearer token-other' } }
    );
    assert.equal(otherDownloadRes.status, 404);

    const otherDeleteRes = await fetch(
      `${baseUrl}/api/backups/mamo_backup_20261128_000008.mamo.enc`,
      { method: 'DELETE', headers: { Authorization: 'Bearer token-other' } }
    );
    assert.equal(otherDeleteRes.status, 404);

    const otherTraversalRes = await fetch(
      `${baseUrl}/api/backups/${encodeURIComponent('../uid_ahmed/mamo_backup_20261128_000008.mamo.enc')}/download-url`,
      { headers: { Authorization: 'Bearer token-other' } }
    );
    assert.equal(otherTraversalRes.status, 400);

    // 6. Owner download URL & delete succeed
    const dlRes = await fetch(
      `${baseUrl}/api/backups/mamo_backup_20261128_000008.mamo.enc/download-url`,
      { headers: { Authorization: 'Bearer token-ahmed' } }
    );
    assert.equal(dlRes.status, 200);
    const dlJson = await dlRes.json();
    assert.ok(dlJson.downloadUrl.includes('backups%2Fuid_ahmed%2Fmamo_backup_20261128_000008.mamo.enc'));

    const delRes = await fetch(
      `${baseUrl}/api/backups/mamo_backup_20261128_000008.mamo.enc`,
      { method: 'DELETE', headers: { Authorization: 'Bearer token-ahmed' } }
    );
    assert.equal(delRes.status, 200);
  } finally {
    server.close();
  }
});
