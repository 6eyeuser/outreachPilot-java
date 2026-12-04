// One-time Gmail authorisation. Prints GOOGLE_REFRESH_TOKEN for .env.local.
//
//   1. Put GOOGLE_CLIENT_ID and GOOGLE_CLIENT_SECRET in .env.local
//      (or export them in this shell), and add the Gmail account as a test user.
//   2. cd outreachpilot-java && node scripts/gmail-auth.mjs
//   3. Open the printed URL, approve, and copy the token into .env.local.
//
// Google expires refresh tokens after 7 days while the OAuth app is in Testing,
// so re-run this when sending starts returning gmail_not_configured.
import http from 'node:http';
import fs from 'node:fs';
import path from 'node:path';

const file = path.resolve('.env.local');
if (fs.existsSync(file)) {
  for (const raw of fs.readFileSync(file, 'utf8').split(/\r?\n/)) {
    const line = raw.trim();
    if (!line || line.startsWith('#') || !line.includes('=')) continue;
    const index = line.indexOf('=');
    const key = line.slice(0, index).trim();
    const value = line.slice(index + 1).trim();
    if (process.env[key] === undefined) process.env[key] = value;
  }
}

const CLIENT_ID = process.env.GOOGLE_CLIENT_ID;
const CLIENT_SECRET = process.env.GOOGLE_CLIENT_SECRET;
const REDIRECT_URI = 'http://127.0.0.1:3000';
const SCOPES = [
  'https://www.googleapis.com/auth/gmail.send',
  'https://www.googleapis.com/auth/gmail.readonly',
].join(' ');

if (!CLIENT_ID || !CLIENT_SECRET) {
  console.error('Set GOOGLE_CLIENT_ID and GOOGLE_CLIENT_SECRET in .env.local first.');
  process.exit(1);
}

const authUrl = new URL('https://accounts.google.com/o/oauth2/v2/auth');
authUrl.searchParams.set('client_id', CLIENT_ID);
authUrl.searchParams.set('redirect_uri', REDIRECT_URI);
authUrl.searchParams.set('response_type', 'code');
authUrl.searchParams.set('scope', SCOPES);
authUrl.searchParams.set('access_type', 'offline');
authUrl.searchParams.set('prompt', 'consent');

const server = http.createServer(async (req, res) => {
  const url = new URL(req.url, REDIRECT_URI);
  const code = url.searchParams.get('code');

  if (!code) {
    res.end('No auth code received.');
    return;
  }

  const tokenRes = await fetch('https://oauth2.googleapis.com/token', {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({
      code,
      client_id: CLIENT_ID,
      client_secret: CLIENT_SECRET,
      redirect_uri: REDIRECT_URI,
      grant_type: 'authorization_code',
    }),
  });

  const data = await tokenRes.json();
  res.end('Done. You can close this tab and check your terminal.');
  server.close();

  if (data.refresh_token) {
    console.log('\nGOOGLE_REFRESH_TOKEN=' + data.refresh_token + '\n');
    console.log('Copy that line into .env.local, then restart the app.');
  } else {
    console.error('Failed to get refresh token:', data);
  }
});

server.listen(3000, '127.0.0.1', () => {
  console.log('\nOpen this URL in your browser:\n\n' + authUrl.toString() + '\n');
});
