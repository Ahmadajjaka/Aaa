export function loadConfig(env = process.env) {
  const tigrisAccessKeyId = (env.TIGRIS_ACCESS_KEY_ID || '').trim();
  const tigrisSecretAccessKey = (env.TIGRIS_SECRET_ACCESS_KEY || '').trim();
  const tigrisBucket = (env.TIGRIS_BUCKET || 'mamo-backups').trim();
  const tigrisEndpoint = (env.TIGRIS_ENDPOINT || 'https://t3.storage.dev').trim();
  const tigrisRegion = (env.TIGRIS_REGION || 'auto').trim();
  const firebaseProjectId = (env.FIREBASE_PROJECT_ID || 'gen-lang-client-0193390316').trim();
  const firebaseServiceAccountJson = (env.FIREBASE_SERVICE_ACCOUNT_JSON || '').trim();
  const port = Number.parseInt(env.PORT || '8080', 10) || 8080;
  const retentionCount = Math.max(1, Math.min(30, Number.parseInt(env.RETENTION_COUNT || '7', 10) || 7));

  return {
    tigrisAccessKeyId,
    tigrisSecretAccessKey,
    tigrisBucket,
    tigrisEndpoint,
    tigrisRegion,
    firebaseProjectId,
    firebaseServiceAccountJson,
    port,
    retentionCount,
    isTigrisConfigured: Boolean(tigrisAccessKeyId && tigrisSecretAccessKey && tigrisBucket && tigrisEndpoint)
  };
}
