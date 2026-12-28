// The load tool's logic that needs no game server: targets, phases, the scripted game, accounts,
// measurements and gates (M24.9). See load.mjs.
import { existsSync, readFileSync, renameSync, writeFileSync } from 'node:fs';

/** The beta's Supabase project (`D035`, docs/DEVELOPMENT.md). Nothing here may ever touch it. */
const BETA_PROJECT = 'rkwymrtqayyyfahfgmbm';

const LOOPBACK = new Set(['127.0.0.1', 'localhost', '[::1]']);

/** Refuses any target but this machine or the stage hostname, and the beta's project always. */
export function requireSafeTarget({ serverUrl, supabaseUrl }) {
  const server = new URL(serverUrl);
  const supabase = new URL(supabaseUrl);
  if (supabase.href.includes(BETA_PROJECT)) throw new Error('That is the beta\'s Supabase project');
  if (LOOPBACK.has(server.hostname)) return;
  if (server.protocol !== 'https:' || server.username || !server.hostname.startsWith('api-stage.')) {
    throw new Error(`Only this machine or https://api-stage.<domain> may be loaded, not ${server.origin}`);
  }
}

/** `20:30,40:15` as 20 players for 30 minutes, then 40 for 15. Players never decrease. */
export function parsePhases(text) {
  let before = 0;
  return text.split(',').map((part) => {
    const match = /^(\d+):(\d+(?:\.\d+)?)$/.exec(part);
    const players = Number(match?.[1]);
    const minutes = Number(match?.[2]);
    if (!match || players < 2 || players % 2 !== 0 || minutes <= 0 || players < before) {
      throw new Error(`Not a phase: "${part}". Write players:minutes, an even number that never decreases`);
    }
    before = players;
    return { players, minutes };
  });
}

/**
 * A legal game of 84 plies, as long as a real one, so that a move's cost grows as it does in play.
 * Between two pawn steps the queen's knights go out and back, so no position comes up a third time.
 * There is no capture and no check.
 */
export function gameScript() {
  const moves = [];
  for (const [white, black] of [
    [2, 7],
    [3, 6],
  ]) {
    for (const file of 'bcdefgh') {
      moves.push({ from: `${file}${white}`, to: `${file}${white + 1}` });
      moves.push({ from: `${file}${black}`, to: `${file}${black - 1}` });
      moves.push({ from: 'b1', to: 'a3' }, { from: 'b8', to: 'a6' });
      moves.push({ from: 'a3', to: 'b1' }, { from: 'a6', to: 'b8' });
    }
  }
  return moves;
}

const SCRIPT = gameScript();

/** What is wrong with a game that should be the script's first [plies] moves, or `null`. */
export function scriptProblem(moves, plies) {
  const wrong = moves.findIndex((move, i) => move.from !== SCRIPT[i]?.from || move.to !== SCRIPT[i]?.to);
  if (wrong >= 0) return `move ${wrong + 1} is ${moves[wrong].from}${moves[wrong].to}, not the script's`;
  if (moves.length !== plies) return `the game has ${moves.length} moves, not ${plies}`;
  return null;
}

/** How long the app waits before a reconnect, after [failures] in a row (`ChessAppViewModel`). */
export function reconnectPause(failures) {
  return failures <= 1 ? 3000 : Math.min(3000 * 2 ** (failures - 1), 60_000);
}

export function percentile(values, share) {
  if (values.length === 0) return null;
  const sorted = [...values].sort((a, b) => a - b);
  return sorted[Math.max(0, Math.ceil((share / 100) * sorted.length) - 1)];
}

/** Times by name, and counts of what should not happen. */
export class Metrics {
  #times = new Map();

  #counts = new Map();

  time(name, ms) {
    if (!this.#times.has(name)) this.#times.set(name, []);
    this.#times.get(name).push(ms);
  }

  count(name) {
    this.#counts.set(name, (this.#counts.get(name) ?? 0) + 1);
  }

  summary() {
    const times = {};
    for (const [name, values] of [...this.#times].sort(([a], [b]) => a.localeCompare(b))) {
      times[name] = {
        count: values.length,
        p50: Math.round(percentile(values, 50)),
        p95: Math.round(percentile(values, 95)),
        p99: Math.round(percentile(values, 99)),
        max: Math.round(percentile(values, 100)),
      };
    }
    return { times, counts: Object.fromEntries(this.#counts) };
  }
}

/** The design's latency gates (section 9), and that every game is right. A missing time fails. */
export function judge({ times, counts }) {
  const within = (name, label, limit) => {
    const value = times[label]?.p95 ?? null;
    return { name, value, limit, passed: value !== null && value <= limit };
  };
  const none = (name) => ({ name, value: counts[name] ?? 0, limit: 0, passed: !counts[name] });
  return [
    within('warm read, p95', 'GET /games/{id}', 500),
    within('opponent\'s update, p95', 'move to opponent', 1000),
    within('reconnect and refresh, p95', 'reconnect and refresh', 10_000),
    none('wrong games'),
    none('failed requests'),
    none('missed updates'),
    none('dropped sockets'),
  ];
}

export function tokenLifeSeconds(token) {
  const { exp } = JSON.parse(Buffer.from(token.split('.')[1], 'base64url').toString());
  return exp - Date.now() / 1000;
}

const pause = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

/**
 * Synthetic anonymous accounts of one Supabase project, kept in a git-ignored file. Their tokens
 * are credentials: they are never printed. A refresh token works once, so each new one is saved
 * before it is used.
 */
export class AccountStore {
  #refreshing = new Map();

  #turn = Promise.resolve();

  constructor(file, { supabaseUrl, publishableKey, refreshSpacingMs = 2100 }) {
    this.file = file;
    this.supabaseUrl = supabaseUrl;
    this.publishableKey = publishableKey;
    // Supabase allows 150 refreshes in 5 minutes from one address.
    this.refreshSpacingMs = refreshSpacingMs;
    this.accounts = [];
    if (existsSync(file)) {
      const saved = JSON.parse(readFileSync(file, 'utf8'));
      if (saved.supabaseUrl !== supabaseUrl) throw new Error(`The accounts in ${file} belong to another project`);
      this.accounts = saved.accounts;
    }
  }

  save() {
    // Replaced whole, so an interruption cannot leave half a file.
    const next = `${this.file}.new`;
    writeFileSync(next, JSON.stringify({ supabaseUrl: this.supabaseUrl, accounts: this.accounts }, null, 1));
    renameSync(next, this.file);
  }

  async #auth(path, body) {
    const response = await fetch(`${this.supabaseUrl}/auth/v1/${path}`, {
      method: 'POST',
      headers: { apikey: this.publishableKey, 'content-type': 'application/json' },
      body: JSON.stringify(body),
      signal: AbortSignal.timeout(20_000),
    });
    if (!response.ok) {
      await response.body?.cancel();
      throw Object.assign(new Error(`Supabase answered ${response.status}`), { status: response.status });
    }
    const session = await response.json();
    return { accessToken: session.access_token, refreshToken: session.refresh_token };
  }

  /** One more account. Its username is fixed by its place, so a repeated claim is harmless. */
  async create() {
    const session = await this.#auth('signup', {});
    this.accounts.push({ username: `load-${String(this.accounts.length + 1).padStart(3, '0')}`, ...session });
    this.save();
  }

  /** Makes sure that [account]'s token lasts at least [seconds] more. */
  async fresh(account, seconds) {
    if (tokenLifeSeconds(account.accessToken) >= seconds) return;
    if (!this.#refreshing.has(account)) {
      const refresh = this.#turn.then(async () => {
        Object.assign(account, await this.#auth('token?grant_type=refresh_token', { refresh_token: account.refreshToken }));
        this.save();
      });
      this.#turn = refresh.catch(() => {}).then(() => pause(this.refreshSpacingMs));
      this.#refreshing.set(account, refresh.finally(() => this.#refreshing.delete(account)));
    }
    await this.#refreshing.get(account);
  }
}

/** Creates accounts up to [total], [everyMs] apart. A rate limit is waited out, never worked around. */
export async function createAccounts(store, total, { everyMs, limitedMs, sleep = pause, log = console.log }) {
  while (store.accounts.length < total) {
    try {
      await store.create();
      log(`${new Date().toISOString()} ${store.accounts.length} of ${total} accounts`);
      if (store.accounts.length < total) await sleep(everyMs);
    } catch (error) {
      // A lost connection waits too: the account may exist, and asking again at once could go too fast.
      if (error.status && error.status !== 429) throw error;
      log(`${new Date().toISOString()} waiting: ${error.message}`);
      await sleep(limitedMs);
    }
  }
}
