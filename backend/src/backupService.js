import {
  DeleteObjectCommand,
  DeleteObjectsCommand,
  GetObjectCommand,
  HeadObjectCommand,
  ListObjectsV2Command,
  PutObjectCommand
} from '@aws-sdk/client-s3';
import { getSignedUrl as defaultGetSignedUrl } from '@aws-sdk/s3-request-presigner';

const SAFE_BACKUP_NAME_RE = /^[A-Za-z0-9_.-]+\.mamo\.enc$/;
const SHA256_HEX_RE = /^[a-f0-9]{64}$/;
const MAX_BACKUP_BYTES = 100 * 1024 * 1024; // 100 MB
const PRESIGNED_EXPIRY_SECONDS = 120;

export class BackupApiError extends Error {
  constructor(status, code, message) {
    super(message);
    this.status = status;
    this.code = code;
  }
}

export function validateBackupFileName(fileName) {
  if (typeof fileName !== 'string') {
    throw new BackupApiError(400, 'INVALID_FILE_NAME', 'اسم ملف النسخة غير صالح');
  }
  const trimmed = fileName.trim();
  if (
    !trimmed ||
    trimmed.includes('/') ||
    trimmed.includes('\\') ||
    trimmed.includes('..') ||
    !SAFE_BACKUP_NAME_RE.test(trimmed)
  ) {
    throw new BackupApiError(400, 'INVALID_FILE_NAME', 'اسم ملف النسخة يجب أن ينتهي بـ .mamo.enc بدون مسارات');
  }
  return trimmed;
}

export function buildUserPrefix(uid) {
  if (!uid || typeof uid !== 'string' || uid.includes('/') || uid.includes('..')) {
    throw new BackupApiError(403, 'FORBIDDEN_UID', 'معرف المستخدم غير مصرح به');
  }
  return `backups/${uid}/`;
}

export function buildUserBackupKey(uid, fileName) {
  const safeName = validateBackupFileName(fileName);
  const prefix = buildUserPrefix(uid);
  const key = `${prefix}${safeName}`;
  if (!key.startsWith(prefix)) {
    throw new BackupApiError(403, 'CROSS_USER_ACCESS_DENIED', 'غير مصرح بالوصول إلى مسار مستخدم آخر');
  }
  return { key, fileName: safeName, prefix };
}

export class TigrisBackupService {
  constructor({ s3Client, bucket, retentionCount = 7, signUrl = defaultGetSignedUrl }) {
    this.s3Client = s3Client;
    this.bucket = bucket;
    this.retentionCount = retentionCount;
    this.signUrl = signUrl;
  }

  async checkStatus(uid) {
    const prefix = buildUserPrefix(uid);
    const listRes = await this.s3Client.send(
      new ListObjectsV2Command({
        Bucket: this.bucket,
        Prefix: prefix,
        MaxKeys: 50
      })
    );
    const items = (listRes.Contents || []).filter((o) => o.Key && o.Key.endsWith('.mamo.enc'));
    const latest = items.sort((a, b) => new Date(b.LastModified || 0) - new Date(a.LastModified || 0))[0] || null;
    return {
      connected: true,
      provider: 'Tigris Object Storage',
      bucket: this.bucket,
      backupCount: items.length,
      retentionLimit: this.retentionCount,
      lastBackupAt: latest?.LastModified ? new Date(latest.LastModified).getTime() : null,
      lastBackupSizeBytes: latest?.Size ?? null
    };
  }

  async listBackups(uid) {
    const prefix = buildUserPrefix(uid);
    const listRes = await this.s3Client.send(
      new ListObjectsV2Command({
        Bucket: this.bucket,
        Prefix: prefix,
        MaxKeys: 100
      })
    );

    const rawObjects = (listRes.Contents || [])
      .filter((obj) => obj.Key && obj.Key.startsWith(prefix) && obj.Key.endsWith('.mamo.enc'))
      .sort((a, b) => new Date(b.LastModified || 0) - new Date(a.LastModified || 0));

    const enriched = await Promise.all(
      rawObjects.map(async (obj) => {
        const name = obj.Key.slice(prefix.length);
        let sha256 = null;
        try {
          const head = await this.s3Client.send(
            new HeadObjectCommand({
              Bucket: this.bucket,
              Key: obj.Key
            })
          );
          sha256 = head?.Metadata?.sha256 || null;
        } catch {
          sha256 = null;
        }
        return {
          name,
          fullPath: obj.Key,
          sizeBytes: Number(obj.Size || 0),
          updatedAt: obj.LastModified ? new Date(obj.LastModified).getTime() : 0,
          sha256
        };
      })
    );

    return enriched;
  }

  async presignUpload(uid, { fileName, sha256, sizeBytes }) {
    const { key, fileName: safeName } = buildUserBackupKey(uid, fileName);
    if (typeof sha256 !== 'string' || !SHA256_HEX_RE.test(sha256.toLowerCase())) {
      throw new BackupApiError(400, 'INVALID_SHA256', 'بصمة SHA-256 مطلوبة للتحقق من عدم التكرار');
    }
    const normalizedSha = sha256.toLowerCase();
    const numericSize = Number(sizeBytes);
    if (!Number.isFinite(numericSize) || numericSize <= 0 || numericSize > MAX_BACKUP_BYTES) {
      throw new BackupApiError(400, 'INVALID_SIZE', 'حجم النسخة الاحتياطية غير صالح');
    }

    // Deduplication: prevent re-uploading the exact same snapshot on retry
    const existing = await this.listBackups(uid);
    const duplicate = existing.find((item) => item.sha256 === normalizedSha);
    if (duplicate) {
      return {
        alreadyExists: true,
        duplicateItem: duplicate
      };
    }

    const requiredHeaders = {
      'Content-Type': 'application/octet-stream',
      'x-amz-meta-sha256': normalizedSha,
      'x-amz-meta-uid': uid
    };

    const putCmd = new PutObjectCommand({
      Bucket: this.bucket,
      Key: key,
      ContentType: 'application/octet-stream',
      Metadata: {
        sha256: normalizedSha,
        uid
      }
    });

    const uploadUrl = await this.signUrl(this.s3Client, putCmd, {
      expiresIn: PRESIGNED_EXPIRY_SECONDS
    });

    return {
      alreadyExists: false,
      uploadUrl,
      key,
      fileName: safeName,
      expiresInSeconds: PRESIGNED_EXPIRY_SECONDS,
      requiredHeaders
    };
  }

  async finalizeAndPrune(uid, fileName) {
    const { key, fileName: safeName, prefix } = buildUserBackupKey(uid, fileName);
    let head;
    try {
      head = await this.s3Client.send(
        new HeadObjectCommand({
          Bucket: this.bucket,
          Key: key
        })
      );
    } catch (err) {
      if (err?.$metadata?.httpStatusCode === 404 || err?.name === 'NotFound') {
        throw new BackupApiError(404, 'BACKUP_NOT_FOUND', 'لم يتم العثور على الملف المرفوع في Tigris');
      }
      throw err;
    }

    // Keep latest N (7) backups per user and automatically delete older ones
    const listRes = await this.s3Client.send(
      new ListObjectsV2Command({
        Bucket: this.bucket,
        Prefix: prefix,
        MaxKeys: 100
      })
    );

    const sorted = (listRes.Contents || [])
      .filter((o) => o.Key && o.Key.startsWith(prefix) && o.Key.endsWith('.mamo.enc'))
      .sort((a, b) => {
        const timeDiff = new Date(b.LastModified || 0) - new Date(a.LastModified || 0);
        if (timeDiff !== 0) return timeDiff;
        return String(b.Key).localeCompare(String(a.Key));
      });

    let prunedCount = 0;
    if (sorted.length > this.retentionCount) {
      const toDelete = sorted.slice(this.retentionCount).map((o) => ({ Key: o.Key }));
      await this.s3Client.send(
        new DeleteObjectsCommand({
          Bucket: this.bucket,
          Delete: { Objects: toDelete, Quiet: true }
        })
      );
      prunedCount = toDelete.length;
    }

    return {
      item: {
        name: safeName,
        fullPath: key,
        sizeBytes: Number(head.ContentLength || 0),
        updatedAt: head.LastModified ? new Date(head.LastModified).getTime() : Date.now(),
        sha256: head.Metadata?.sha256 || null
      },
      prunedCount
    };
  }

  async presignDownload(uid, fileName) {
    const { key, fileName: safeName } = buildUserBackupKey(uid, fileName);
    let head;
    try {
      head = await this.s3Client.send(
        new HeadObjectCommand({
          Bucket: this.bucket,
          Key: key
        })
      );
    } catch (err) {
      if (err?.$metadata?.httpStatusCode === 404 || err?.name === 'NotFound') {
        throw new BackupApiError(404, 'BACKUP_NOT_FOUND', 'النسخة الاحتياطية غير موجودة');
      }
      throw err;
    }

    const downloadUrl = await this.signUrl(
      this.s3Client,
      new GetObjectCommand({
        Bucket: this.bucket,
        Key: key
      }),
      { expiresIn: PRESIGNED_EXPIRY_SECONDS }
    );

    return {
      downloadUrl,
      fileName: safeName,
      fullPath: key,
      sizeBytes: Number(head.ContentLength || 0),
      sha256: head.Metadata?.sha256 || null,
      expiresInSeconds: PRESIGNED_EXPIRY_SECONDS
    };
  }

  async deleteBackup(uid, fileName) {
    const { key, fileName: safeName } = buildUserBackupKey(uid, fileName);
    try {
      await this.s3Client.send(
        new HeadObjectCommand({
          Bucket: this.bucket,
          Key: key
        })
      );
    } catch (err) {
      if (err?.$metadata?.httpStatusCode === 404 || err?.name === 'NotFound') {
        throw new BackupApiError(404, 'BACKUP_NOT_FOUND', 'النسخة المطلوب حذفها غير موجودة');
      }
      throw err;
    }

    await this.s3Client.send(
      new DeleteObjectCommand({
        Bucket: this.bucket,
        Key: key
      })
    );

    return { deleted: true, fileName: safeName, fullPath: key };
  }
}
