// Tests for the load tool's own logic (M24.9). No network beyond this machine, and no server.
//
//   node --test "scripts/load/*.test.mjs"
import assert from 'node:assert/strict';
import { mkdtempSync, readFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { test } from 'node:test';

import {
  AccountStore,
  createAccounts,
  gameScript,
  judge,
  Metrics,
  parsePhases,
  percentile,
  reconnectPause,
  requireSafeTarget,
  scriptProblem,
  tokenLifeSeconds,
} from './lib.mjs';
import { startIssuer } from './issuer.mjs';

test('a percentile is the smallest value that covers that share', () => {
  const values = Array.from({ length: 100 }, (_, i) => 100 - i);
  assert.equal(percentile(values, 50), 50);
  assert.equal(percentile(values, 95), 95);
  assert.equal(percentile(values, 100), 100);
  assert.equal(percentile([7], 95), 7);
  assert.equal(percentile([], 95), null);
});

test('phases are players and minutes, in pairs of players', () => {
  assert.deepEqual(parsePhases('20:30,40:15,100:2'), [
    { players: 20, minutes: 30 },
    { players: 40, minutes: 15 },
    { players: 100, minutes: 2 },
  ]);
  assert.deepEqual(parsePhases('2:0.5'), [{ players: 2, minutes: 0.5 }]);
  for (const bad of ['', '3:10', '0:10', '20', '20:0', '20:x', '40:5,20:5']) {
    assert.throws(() => parsePhases(bad), undefined, bad);
  }
});

test('only this machine or the stage hostname may be loaded', () => {
  const stage = { serverUrl: 'https://api-stage.example.com', supabaseUrl: 'https://abc.supabase.co' };
  requireSafeTarget(stage);
  requireSafeTarget({ serverUrl: 'http://127.0.0.1:8080', supabaseUrl: 'http://127.0.0.1:9999' });
  for (const serverUrl of [
    'https://api.example.com',
    'https://game.onrender.com',
    'http://api-stage.example.com',
    'https://api-stage.example.com.evil.test@api.example.com',
  ]) {
    assert.throws(() => requireSafeTarget({ ...stage, serverUrl }), undefined, serverUrl);
  }
});

test('the beta\'s Supabase project is refused, wherever the server is', () => {
  const supabaseUrl = 'https://rkwymrtqayyyfahfgmbm.supabase.co';
  assert.throws(() => requireSafeTarget({ serverUrl: 'https://api-stage.example.com', supabaseUrl }), /beta/);
  assert.throws(() => requireSafeTarget({ serverUrl: 'http://127.0.0.1:8080', supabaseUrl }), /beta/);
});

test('the scripted game is long, takes turns, and never repeats a position five times', () => {
  const script = gameScript();
  assert.equal(script.length, 84);
  // A small board is enough: every move is a pawn's single step or a knight going out and back.
  const board = new Map();
  for (const file of 'abcdefgh') {
    board.set(`${file}2`, 'P');
    board.set(`${file}7`, 'p');
  }
  board.set('b1', 'N');
  board.set('b8', 'n');
  const seen = new Map();
  script.forEach(({ from, to }, ply) => {
    const piece = board.get(from);
    assert.ok(piece, `${from} is empty at ply ${ply}`);
    assert.equal(piece === piece.toUpperCase(), ply % 2 === 0, `wrong side at ply ${ply}`);
    assert.ok(!board.has(to), `${to} is taken at ply ${ply}`);
    if (piece.toLowerCase() === 'p') {
      assert.equal(from[0], to[0]);
      assert.equal(Number(to[1]) - Number(from[1]), piece === 'P' ? 1 : -1);
    }
    board.delete(from);
    board.set(to, piece);
    const position = [...board].map(([s, p]) => s + p).sort().join() + (ply % 2);
    seen.set(position, (seen.get(position) ?? 0) + 1);
  });
  assert.ok(Math.max(...seen.values()) < 3, 'no draw can even be claimed');
});

test('a game that is not the script so far is a lost or duplicated move', () => {
  const script = gameScript();
  const played = script.slice(0, 5);
  assert.equal(scriptProblem(played, 5), null);
  assert.match(scriptProblem(played, 6), /5 moves.*6/);
  assert.match(scriptProblem([...played, played[4]], 6), /move 6/);
});

test('reconnecting waits as the app does: 3 seconds, doubling, at most a minute', () => {
  assert.deepEqual([0, 1, 2, 3, 6, 50].map(reconnectPause), [3000, 3000, 6000, 12000, 60000, 60000]);
});

test('the gates are the design\'s, and an error or a wrong game fails whatever the times are', () => {
  const metrics = new Metrics();
  for (let i = 0; i < 100; i += 1) {
    metrics.time('GET /games/{id}', 100);
    metrics.time('move to opponent', 300);
    metrics.time('reconnect and refresh', 4000);
  }
  assert.equal(judge(metrics.summary()).every((gate) => gate.passed), true);

  metrics.count('wrong games');
  assert.deepEqual(judge(metrics.summary()).filter((gate) => !gate.passed).map((gate) => gate.name), ['wrong games']);

  const slow = new Metrics();
  slow.time('GET /games/{id}', 501);
  slow.time('move to opponent', 1001);
  const failed = judge(slow.summary()).filter((gate) => !gate.passed).map((gate) => gate.name);
  assert.deepEqual(failed, ['warm read, p95', 'opponent\'s update, p95', 'reconnect and refresh, p95']);
});

test('accounts are created one at a time, saved at once, and a rate limit is waited out', async () => {
  const issuer = await startIssuer({ refuseSignups: 1 });
  try {
    const file = join(mkdtempSync(join(tmpdir(), 'load-')), 'accounts.local.json');
    const store = new AccountStore(file, { supabaseUrl: issuer.url, publishableKey: 'test' });
    const waits = [];
    const sleep = async (ms) => {
      waits.push({ ms, saved: store.accounts.length });
    };
    await createAccounts(store, 3, { everyMs: 150_000, limitedMs: 600_000, sleep, log: () => {} });

    assert.equal(store.accounts.length, 3);
    assert.deepEqual(waits, [
      { ms: 600_000, saved: 0 },
      { ms: 150_000, saved: 1 },
      { ms: 150_000, saved: 2 },
    ]);
    assert.equal(JSON.parse(readFileSync(file, 'utf8')).accounts.length, 3);

    // Started again, it only makes up the number.
    const again = new AccountStore(file, { supabaseUrl: issuer.url, publishableKey: 'test' });
    await createAccounts(again, 4, { everyMs: 1, limitedMs: 1, sleep: async () => {}, log: () => {} });
    assert.equal(issuer.signups, 4);
  } finally {
    await issuer.stop();
  }
});

test('an old token is refreshed once, and the new refresh token is saved', async () => {
  const issuer = await startIssuer({ tokenSeconds: 60 });
  try {
    const file = join(mkdtempSync(join(tmpdir(), 'load-')), 'accounts.local.json');
    const store = new AccountStore(file, { supabaseUrl: issuer.url, publishableKey: 'test', refreshSpacingMs: 0 });
    await createAccounts(store, 1, { everyMs: 0, limitedMs: 0, sleep: async () => {}, log: () => {} });
    const [account] = store.accounts;
    const before = account.refreshToken;

    assert.ok(tokenLifeSeconds(account.accessToken) <= 60);
    await store.fresh(account, 10);
    assert.equal(issuer.refreshes, 0);

    await Promise.all([store.fresh(account, 300), store.fresh(account, 300)]);
    assert.equal(issuer.refreshes, 1);
    assert.notEqual(account.refreshToken, before);
    assert.equal(JSON.parse(readFileSync(file, 'utf8')).accounts[0].refreshToken, account.refreshToken);
  } finally {
    await issuer.stop();
  }
});

test('accounts of another project are never used', async () => {
  const issuer = await startIssuer();
  try {
    const file = join(mkdtempSync(join(tmpdir(), 'load-')), 'accounts.local.json');
    const store = new AccountStore(file, { supabaseUrl: issuer.url, publishableKey: 'test' });
    await createAccounts(store, 1, { everyMs: 0, limitedMs: 0, sleep: async () => {}, log: () => {} });
    assert.throws(() => new AccountStore(file, { supabaseUrl: 'http://127.0.0.1:1', publishableKey: 'test' }), /belong/);
  } finally {
    await issuer.stop();
  }
});
