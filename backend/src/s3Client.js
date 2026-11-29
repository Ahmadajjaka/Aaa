import { S3Client } from '@aws-sdk/client-s3';

export function createTigrisS3Client(config) {
  if (!config.isTigrisConfigured) {
    throw new Error('TIGRIS_CREDENTIALS_NOT_CONFIGURED');
  }
  return new S3Client({
    region: config.tigrisRegion,
    endpoint: config.tigrisEndpoint,
    credentials: {
      accessKeyId: config.tigrisAccessKeyId,
      secretAccessKey: config.tigrisSecretAccessKey
    }
  });
}
