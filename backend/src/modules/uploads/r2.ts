import crypto from 'node:crypto';

export interface R2Config {
  endpoint: string; // e.g. https://<account-id>.r2.cloudflarestorage.com
  bucket: string;
  accessKeyId: string;
  secretAccessKey: string;
  publicUrl: string; // e.g. https://pub-xxxx.r2.dev or https://media.kuhadala.ph
}

function sha256Hex(data: Buffer | string): string {
  return crypto.createHash('sha256').update(data).digest('hex');
}

function hmac(key: Buffer | string, data: string): Buffer {
  return crypto.createHmac('sha256', key).update(data).digest();
}

/**
 * Minimal AWS Signature V4 request helper for Cloudflare R2 (region = "auto",
 * service = "s3"). Avoids pulling in the full AWS SDK for two simple calls.
 */
async function signedRequest(
  cfg: R2Config,
  method: 'PUT' | 'DELETE',
  key: string,
  body: Buffer,
  contentType?: string,
): Promise<Response> {
  const cleanKey = key.replace(/^\/+/, '');
  const url = new URL(`${cfg.endpoint}/${cfg.bucket}/${cleanKey}`);
  const now = new Date();
  const amzDate = now.toISOString().replace(/[:-]|\.\d{3}/g, '');
  const dateStamp = amzDate.slice(0, 8);
  const region = 'auto';
  const service = 's3';
  const payloadHash = sha256Hex(body);

  const headers: Record<string, string> = {
    host: url.host,
    'x-amz-content-sha256': payloadHash,
    'x-amz-date': amzDate,
  };
  if (contentType) headers['content-type'] = contentType;
  if (method === 'PUT') headers['cache-control'] = 'public, max-age=31536000, immutable';

  const sortedKeys = Object.keys(headers).sort();
  const canonicalHeaders = sortedKeys.map((k) => `${k}:${headers[k]}\n`).join('');
  const signedHeaders = sortedKeys.join(';');
  const canonicalRequest = [method, url.pathname, '', canonicalHeaders, signedHeaders, payloadHash].join('\n');

  const scope = `${dateStamp}/${region}/${service}/aws4_request`;
  const stringToSign = ['AWS4-HMAC-SHA256', amzDate, scope, sha256Hex(canonicalRequest)].join('\n');

  const kDate = hmac(`AWS4${cfg.secretAccessKey}`, dateStamp);
  const kRegion = hmac(kDate, region);
  const kService = hmac(kRegion, service);
  const kSigning = hmac(kService, 'aws4_request');
  const signature = crypto.createHmac('sha256', kSigning).update(stringToSign).digest('hex');

  const fetchHeaders: Record<string, string> = {
    'x-amz-content-sha256': payloadHash,
    'x-amz-date': amzDate,
    Authorization: `AWS4-HMAC-SHA256 Credential=${cfg.accessKeyId}/${scope}, SignedHeaders=${signedHeaders}, Signature=${signature}`,
  };
  if (contentType) fetchHeaders['content-type'] = contentType;
  if (method === 'PUT') fetchHeaders['cache-control'] = 'public, max-age=31536000, immutable';

  return fetch(url.toString(), {
    method,
    headers: fetchHeaders,
    body: method === 'PUT' ? new Uint8Array(body) : undefined,
  });
}

export async function r2PutObject(cfg: R2Config, key: string, body: Buffer, contentType: string): Promise<string> {
  const res = await signedRequest(cfg, 'PUT', key, body, contentType);
  if (!res.ok) {
    const text = await res.text().catch(() => '');
    throw new Error(`R2 upload failed (${res.status}): ${text}`);
  }
  return `${cfg.publicUrl}/${key.replace(/^\/+/, '')}`;
}

export async function r2DeleteObject(cfg: R2Config, key: string): Promise<void> {
  const res = await signedRequest(cfg, 'DELETE', key, Buffer.alloc(0));
  if (!res.ok && res.status !== 404) {
    console.error(`[r2] delete failed (${res.status}) for ${key}`);
  }
}
