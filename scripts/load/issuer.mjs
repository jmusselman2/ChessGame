// A stand-in for Supabase Auth, for a local run and for the tests (M24.9). It signs anonymous
// sessions with a key made at each start, and publishes that key where the server looks for it.
// It listens on this machine only, so its tokens are worth nothing anywhere else.
import { generateKeyPairSync, randomUUID, sign } from 'node:crypto';
import { createServer } from 'node:http';

const base64url = (value) => Buffer.from(value).toString('base64url');

export async function startIssuer({ port = 0, tokenSeconds = 3600, refuseSignups = 0 } = {}) {
  const { privateKey, publicKey } = generateKeyPairSync('ec', { namedCurve: 'P-256' });
  const kid = randomUUID();
  const jwk = { ...publicKey.export({ format: 'jwk' }), kid, alg: 'ES256', use: 'sig' };
  const subjects = new Map();
  const issuer = { signups: 0, refreshes: 0 };

  const session = (subject) => {
    const now = Math.floor(Date.now() / 1000);
    const head = base64url(JSON.stringify({ alg: 'ES256', typ: 'JWT', kid }));
    const body = base64url(
      JSON.stringify({
        iss: `${issuer.url}/auth/v1`,
        aud: 'authenticated',
        sub: subject,
        is_anonymous: true,
        iat: now,
        exp: now + tokenSeconds,
      }),
    );
    const signature = sign('sha256', Buffer.from(`${head}.${body}`), { key: privateKey, dsaEncoding: 'ieee-p1363' });
    const refreshToken = randomUUID();
    subjects.set(refreshToken, subject);
    return {
      access_token: `${head}.${body}.${signature.toString('base64url')}`,
      refresh_token: refreshToken,
      expires_in: tokenSeconds,
    };
  };

  const server = createServer(async (request, response) => {
    let text = '';
    for await (const chunk of request) text += chunk;
    const reply = (status, value) => {
      response.writeHead(status, { 'content-type': 'application/json' });
      response.end(JSON.stringify(value));
    };
    const path = request.url;
    if (path === '/auth/v1/.well-known/jwks.json') return reply(200, { keys: [jwk] });
    if (request.method === 'POST' && path === '/auth/v1/signup') {
      if (refuseSignups > 0) {
        refuseSignups -= 1;
        return reply(429, { error_code: 'over_request_rate_limit' });
      }
      issuer.signups += 1;
      return reply(200, session(randomUUID()));
    }
    if (request.method === 'POST' && path === '/auth/v1/token?grant_type=refresh_token') {
      const { refresh_token: old } = JSON.parse(text);
      const subject = subjects.get(old);
      if (!subject) return reply(400, { error_code: 'refresh_token_not_found' });
      subjects.delete(old);
      issuer.refreshes += 1;
      return reply(200, session(subject));
    }
    return reply(404, {});
  });

  await new Promise((resolve) => server.listen(port, '127.0.0.1', resolve));
  issuer.url = `http://127.0.0.1:${server.address().port}`;
  issuer.stop = () =>
    new Promise((resolve) => {
      server.closeAllConnections();
      server.close(resolve);
    });
  return issuer;
}
