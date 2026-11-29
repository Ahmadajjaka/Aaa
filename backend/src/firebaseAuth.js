import admin from 'firebase-admin';

let initializedApp = null;

export function getFirebaseAuth(config) {
  if (!initializedApp) {
    if (admin.apps.length > 0) {
      initializedApp = admin.app();
    } else if (config.firebaseServiceAccountJson) {
      const serviceAccount = JSON.parse(config.firebaseServiceAccountJson);
      initializedApp = admin.initializeApp({
        credential: admin.credential.cert(serviceAccount),
        projectId: serviceAccount.project_id || config.firebaseProjectId
      });
    } else {
      initializedApp = admin.initializeApp({
        projectId: config.firebaseProjectId
      });
    }
  }
  return admin.auth(initializedApp);
}

/**
 * Express middleware verifying Firebase Auth ID Token on every backup endpoint.
 * Never trusts client-sent UID query/body parameters; derives UID strictly from verified token.
 */
export function createFirebaseAuthMiddleware(verifyTokenFn) {
  return async function requireFirebaseAuth(req, res, next) {
    const authHeader = req.headers.authorization || '';
    if (!authHeader.startsWith('Bearer ')) {
      return res.status(401).json({
        error: 'UNAUTHORIZED',
        message: 'رمز التحقق من Firebase Auth مفقود'
      });
    }

    const idToken = authHeader.slice('Bearer '.length).trim();
    if (!idToken) {
      return res.status(401).json({
        error: 'UNAUTHORIZED',
        message: 'رمز التحقق غير صالح'
      });
    }

    try {
      const decoded = await verifyTokenFn(idToken);
      if (!decoded || typeof decoded.uid !== 'string' || !/^[A-Za-z0-9:_-]{4,128}$/.test(decoded.uid)) {
        return res.status(401).json({
          error: 'INVALID_UID',
          message: 'تعذر التحقق من هوية المستخدم'
        });
      }
      req.authUid = decoded.uid;
      req.authEmail = decoded.email || null;
      return next();
    } catch (_err) {
      return res.status(401).json({
        error: 'TOKEN_VERIFICATION_FAILED',
        message: 'فشل التحقق من جلسة Google/Firebase، يرجى إعادة تسجيل الدخول'
      });
    }
  };
}
