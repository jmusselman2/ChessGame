// Simulated players, who do what the app does (M24.9): one socket each, the game in a push shown at
// once (`D123`), or reloaded over HTTPS when the push has none (`D022`), unless the screen has its
// version or is about to (`D121`), and a command never sent again blindly (`D037`).
import http from 'node:http';
import https from 'node:https';

import { gameScript, reconnectPause, scriptProblem } from './lib.mjs';

const REQUEST_LIMIT_MS = 15_000;
const UPDATE_LIMIT_MS = 15_000;
const DASHBOARD_EVERY_MS = 60_000;
const TOKEN_SECONDS = 300;

/** How long a push waits for the answer to a command before the game is read anyway (`HeldGameUpdate`). */
const ANSWER_LIMIT_MS = 1500;
/** What a push without a version stands for: more than any answer or read can bring. */
const NO_VERSION = Infinity;

const SCRIPT = gameScript();
const pause = (ms) => new Promise((resolve) => setTimeout(resolve, ms));
/** A pause that does not keep the program running once the load has ended. */
const idle = (ms) => new Promise((resolve) => setTimeout(resolve, ms).unref());

export class Player {
  #waiters = new Set();

  #loading = null;

  /** The version a push asked for during a reload, or `null`. */
  #wanted = null;

  /** The game whose command waits for its answer, the highest version pushed meanwhile, and its limit. */
  #waiting = null;

  #held = null;

  #limit = null;

  /** Whether the last reload failed, or a command's answer was lost. */
  #inDoubt = false;

  #expectClose = false;

  constructor(account, store, serverUrl, load) {
    this.account = account;
    this.store = store;
    this.serverUrl = serverUrl;
    this.load = load;
    // A connection of its own, as each phone has.
    const secure = serverUrl.startsWith('https:');
    this.http = secure ? https : http;
    this.agent = new this.http.Agent({ keepAlive: true, maxSockets: 4 });
    this.game = null;
    this.connected = false;
    this.stopped = false;
  }

  get name() {
    return this.account.username;
  }

  /** One request. Its time is recorded under [label], and a failure is counted unless [quiet]. */
  async request(method, path, { label, body, text, quiet = false } = {}) {
    await this.store.fresh(this.account, TOKEN_SECONDS);
    const { metrics } = this.load;
    const started = performance.now();
    try {
      const answer = await this.#send(method, path, body === undefined ? text : JSON.stringify(body), body !== undefined);
      if (label) metrics.time(label, performance.now() - started);
      if (answer.status >= 400 && !quiet) this.#failed(`${label ?? `${method} ${path}`}: ${answer.status}`);
      return answer;
    } catch (error) {
      if (!quiet) this.#failed(`${label ?? `${method} ${path}`}: ${error.code ?? error.message}`);
      return { status: 0, body: null };
    }
  }

  #failed(what) {
    if (this.stopped) return;
    this.load.metrics.count('failed requests');
    this.load.note(`${this.name}: ${what}`);
  }

  #send(method, path, content, json) {
    return new Promise((resolve, reject) => {
      const headers = { authorization: `Bearer ${this.account.accessToken}` };
      if (content !== undefined) {
        headers['content-type'] = json ? 'application/json' : 'text/plain';
        headers['content-length'] = Buffer.byteLength(content);
      }
      const request = this.http.request(new URL(path, this.serverUrl), { method, headers, agent: this.agent }, (response) => {
        const parts = [];
        response.on('data', (part) => parts.push(part));
        response.on('error', reject);
        response.on('end', () => {
          const answer = Buffer.concat(parts).toString();
          const isJson = response.headers['content-type']?.includes('json');
          resolve({ status: response.statusCode, body: isJson ? JSON.parse(answer) : answer });
        });
      });
      // The whole exchange, not only silence, is limited, as in the app (`D074`).
      const limit = setTimeout(() => request.destroy(new Error('timed out')), REQUEST_LIMIT_MS);
      request.on('close', () => clearTimeout(limit));
      request.on('error', reject);
      request.end(content);
    });
  }

  async signIn() {
    const me = await this.request('GET', '/me', { label: 'GET /me' });
    if (me.status !== 200) throw new Error(`${this.name} cannot sign in: ${me.status}`);
    if (me.body.username === this.name) return;
    if (me.body.username) throw new Error(`${this.name} is already ${me.body.username}`);
    const claimed = await this.request('POST', '/username', { text: this.name });
    if (claimed.status !== 200) throw new Error(`${this.name} cannot claim its name: ${claimed.status}`);
  }

  /**
   * Reloads the game on screen. Calls that arrive during a reload share one more after it, unless it
   * brings the [version] they are about.
   */
  reload(version = NO_VERSION) {
    if (this.#loading) {
      this.#wanted = Math.max(this.#wanted ?? version, version);
      return this.#loading;
    }
    this.#loading = (async () => {
      do {
        this.#wanted = null;
        const id = this.game?.gameId;
        if (!id) return;
        const answer = await this.request('GET', `/games/${id}`, { label: 'GET /games/{id}' });
        this.#inDoubt = answer.status !== 200;
        if (answer.status === 200) this.take(answer.body);
      } while (this.#wanted !== null && !this.#shows(this.game.gameId, this.#wanted) && !this.stopped);
    })().finally(() => {
      this.#loading = null;
    });
    return this.#loading;
  }

  /** What a push leads to, by the app's rules (`D121`, `ChessAppViewModel.onGameOnScreenUpdated`). */
  updated({ gameId, version, game }) {
    const announced = version ?? NO_VERSION;
    if (gameId !== this.game?.gameId) this.dashboard();
    else if (this.game.result || this.#inDoubt) this.#readAfterPush();
    else if (this.#waiting === gameId) this.#hold(announced);
    else if (this.#shows(gameId, announced)) return;
    else if (game?.gameId === gameId && game.version === announced) {
      this.load.metrics.count('games pushed');
      this.take(game);
    } else this.#readAfterPush(announced);
  }

  #readAfterPush(version) {
    this.load.metrics.count('reads after a push');
    return this.reload(version);
  }

  #shows(gameId, version) {
    return this.game?.gameId === gameId && this.game.version >= version;
  }

  /** The limit runs from the first push held, not from the last. */
  #hold(version) {
    this.#held = Math.max(this.#held ?? version, version);
    this.#limit ??= setTimeout(() => {
      this.load.metrics.count('answer limits reached');
      this.#readHeld(this.#waiting, this.#release());
    }, ANSWER_LIMIT_MS);
  }

  #release() {
    clearTimeout(this.#limit);
    this.#limit = null;
    const held = this.#held;
    this.#held = null;
    return held;
  }

  #readHeld(gameId, version) {
    if (this.game?.gameId === gameId && !this.#shows(gameId, version)) this.#readAfterPush(version);
  }

  /** Sends one command about the game on screen, and shows what it answers. Pushes about it wait. */
  async command(name, body) {
    const { gameId, version } = this.game;
    this.#waiting = gameId;
    const answer = await this.request('POST', `/games/${gameId}/${name}`, {
      label: `POST /games/{id}/${name}`,
      body: { expectedVersion: version, ...body },
    });
    if (answer.status === 200) this.take(answer.body);
    else if (answer.status === 0) this.#inDoubt = true;

    const held = this.#release();
    this.#waiting = null;
    if (held === null || this.stopped) return answer;
    if (answer.status === 200) this.#readHeld(gameId, held);
    else if (this.game.gameId === gameId) this.#readAfterPush(held);
    return answer;
  }

  /** Opens the game in [view]. */
  show(view) {
    this.#inDoubt = false;
    this.game = view;
    this.#shown();
  }

  /** Brings the game on screen up to [view], unless it is an older one or another game's. */
  take(view) {
    if (this.game?.gameId !== view.gameId) return;
    this.#inDoubt = false;
    if (this.game.version > view.version) return;
    this.game = view;
    this.#shown();
  }

  #shown() {
    for (const waiter of this.#waiters) waiter();
  }

  /** Resolves with the time once this player sees [version] of a game, or `null` if it never does. */
  sees(gameId, version) {
    return new Promise((resolve) => {
      const done = (value) => {
        clearTimeout(limit);
        this.#waiters.delete(check);
        resolve(value);
      };
      const check = () => {
        if (this.game?.gameId === gameId && this.game.version >= version) done(performance.now());
      };
      const limit = setTimeout(() => done(null), UPDATE_LIMIT_MS);
      this.#waiters.add(check);
      check();
    });
  }

  dashboard() {
    return this.request('GET', '/dashboard', { label: 'GET /dashboard' });
  }

  /** Opens the socket, and resolves once it is live and what is on screen has been reloaded. */
  async connect() {
    await this.store.fresh(this.account, TOKEN_SECONDS);
    const url = new URL('/ws', this.serverUrl);
    url.protocol = url.protocol === 'https:' ? 'wss:' : 'ws:';
    const socket = new WebSocket(url, { headers: { authorization: `Bearer ${this.account.accessToken}` } });
    await new Promise((resolve, reject) => {
      const limit = setTimeout(() => {
        socket.close();
        reject(new Error('the socket did not open'));
      }, REQUEST_LIMIT_MS);
      socket.addEventListener('message', ({ data }) => {
        const message = JSON.parse(data);
        if (message.type === 'connected') {
          clearTimeout(limit);
          this.connected = true;
          resolve();
        } else if (message.type === 'game-updated') {
          this.updated(message);
        }
      });
      socket.addEventListener('close', () => {
        clearTimeout(limit);
        reject(new Error('the socket closed'));
        if (this.connected && this.socket === socket) this.#lost();
      });
      socket.addEventListener('error', () => {});
      this.socket = socket;
    });
    await Promise.all([this.dashboard(), this.reload()]);
  }

  async #lost() {
    this.connected = false;
    if (this.stopped) return;
    const asked = this.#expectClose;
    this.#expectClose = false;
    if (!asked) {
      this.load.metrics.count('dropped sockets');
      this.load.note(`${this.name}: the socket was dropped`);
    }
    const lost = performance.now();
    for (let failures = 1; !this.stopped; failures += 1) {
      await idle(reconnectPause(failures));
      if (this.stopped) return;
      try {
        await this.connect();
        this.load.metrics.time('reconnect and refresh', performance.now() - lost);
        return;
      } catch (error) {
        this.load.note(`${this.name}: reconnect ${failures}: ${error.message}`);
      }
    }
  }

  /** A phone that loses its network for a moment. */
  drop() {
    if (!this.connected) return;
    this.#expectClose = true;
    this.socket.close();
  }

  async lookAround() {
    await idle(Math.random() * DASHBOARD_EVERY_MS);
    while (!this.stopped) {
      await this.dashboard();
      await idle(DASHBOARD_EVERY_MS);
    }
  }

  stop() {
    this.stopped = true;
    this.#release();
    this.socket?.close();
    this.agent.destroy();
  }
}

/** Two players and their series: the scripted game, a resignation, and the rematch, over and over. */
export class Pair {
  constructor(first, second, load, everyMs) {
    this.players = [first, second];
    this.load = load;
    this.everyMs = everyMs;
    this.stopped = false;
  }

  async start() {
    const [first, second] = this.players;
    await Promise.all(this.players.map((player) => player.signIn()));
    const series = await first.request('POST', '/series', { label: 'POST /series', text: second.name });
    if (series.status !== 200 && series.status !== 201) throw new Error(`no series for ${first.name}: ${series.status}`);
    await this.#show(series.body.currentGameId);
    await Promise.all(this.players.map((player) => player.connect()));
    // A game from an earlier run is carried on, if it is still the script.
    if (scriptProblem(first.game.moves, first.game.moves.length)) await this.#nextGame();
  }

  /** Both players open [gameId], or catch up with it. */
  async #show(gameId) {
    await Promise.all(
      this.players.map(async (player) => {
        for (let failures = 1; !this.stopped; failures += 1) {
          const answer = await player.request('GET', `/games/${gameId}`, { label: 'GET /games/{id}' });
          if (answer.status === 200) {
            // Already open when it is only caught up, and then it must not go back.
            if (player.game?.gameId === gameId) player.take(answer.body);
            else player.show(answer.body);
            return;
          }
          await pause(reconnectPause(failures));
        }
      }),
    );
  }

  /** The side to move resigns, and both find the rematch on their dashboards. */
  async #nextGame() {
    const [first] = this.players;
    const over = first.game.gameId;
    const loser = this.players.find((player) => player.game.yourSide === player.game.sideToMove);
    await loser.command('resignation');
    for (let failures = 1; !this.stopped; failures += 1) {
      const answer = await first.dashboard();
      const entry = answer.status === 200 ? answer.body.find(({ opponent }) => opponent.username === this.players[1].name) : null;
      if (entry && entry.gameId !== over) {
        await this.#show(entry.gameId);
        this.load.metrics.count('games finished');
        return;
      }
      await pause(reconnectPause(failures));
    }
  }

  async #move() {
    const mover = this.players.find((player) => player.game.yourSide === player.game.sideToMove);
    const opponent = this.players.find((player) => player !== mover);
    const { gameId, version, moves } = mover.game;
    const ply = moves.length;
    const wasLive = opponent.connected;
    const seen = opponent.sees(gameId, version + 1);
    const started = performance.now();
    const answer = await mover.command('moves', SCRIPT[ply]);
    if (answer.status === 200) {
      this.load.metrics.count('moves');
    } else {
      // The answer may be lost and the move still made: look, and never send it again blindly.
      await this.#show(gameId);
      if (mover.game.moves.length === ply) return;
    }
    this.#check(mover, ply + 1);
    const at = await seen;
    // A player who was away for part of it catches up by reconnecting, which has its own gate.
    const stayedLive = wasLive && opponent.connected;
    if (at !== null && stayedLive) this.load.metrics.time('move to opponent', at - started);
    if (at === null) {
      if (stayedLive) {
        this.load.metrics.count('missed updates');
        this.load.note(`${opponent.name}: never heard of move ${ply + 1}`);
      }
      await this.#show(gameId);
    }
    this.#check(opponent, ply + 1);
  }

  #check(player, plies) {
    const problem = scriptProblem(player.game.moves, plies);
    if (!problem) return;
    this.load.metrics.count('wrong games');
    this.load.note(`${player.name}: ${problem}`);
  }

  async play() {
    // Spread out, so that the games do not all move together.
    let next = performance.now() + Math.random() * this.everyMs;
    while (!this.stopped) {
      await pause(Math.max(0, next - performance.now()));
      if (this.stopped) return;
      next = Math.max(next + this.everyMs, performance.now());
      if (this.players[0].game.moves.length >= SCRIPT.length) await this.#nextGame();
      else await this.#move();
    }
  }

  stop() {
    this.stopped = true;
    this.players.forEach((player) => player.stop());
  }
}
