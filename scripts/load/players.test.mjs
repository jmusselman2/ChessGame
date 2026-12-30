// Tests for what a simulated player shows, and when it reads (M24.9). Playing is tested by a run
// against the local server: docs/DEVELOPMENT.md.
import assert from 'node:assert/strict';
import { test } from 'node:test';

import { Metrics } from './lib.mjs';
import { Player } from './players.mjs';

const player = () => new Player({ username: 'load-001' }, null, 'http://127.0.0.1:1', null);

test('a late answer never replaces a newer view, or the rematch that is already on screen', () => {
  const one = player();
  one.show({ gameId: 'a', version: 1 });
  one.take({ gameId: 'a', version: 3 });
  one.take({ gameId: 'a', version: 2 });
  assert.equal(one.game.version, 3);

  one.show({ gameId: 'b', version: 0 });
  one.take({ gameId: 'a', version: 9 });
  assert.deepEqual(one.game, { gameId: 'b', version: 0 });
});

test('a player sees a version when it arrives, or has already arrived', async () => {
  const one = player();
  one.show({ gameId: 'a', version: 1 });
  assert.equal(typeof (await one.sees('a', 1)), 'number');

  const later = one.sees('a', 2);
  one.take({ gameId: 'a', version: 2 });
  assert.equal(typeof (await later), 'number');
});

// When a push leads to a read (`D121`), as in the app's GameUpdateReadsTest. Nothing here waits: the
// 1.5 seconds pass on the test's own clock.

const LIMIT = 1500;
const game = (version, more = {}) => ({ gameId: 'a', version, ...more });
const settle = () => new Promise((resolve) => setImmediate(resolve));

/** A player showing [view], whose requests are answered by the test. */
function playing(t, view) {
  t.mock.timers.enable({ apis: ['setTimeout'] });
  const metrics = new Metrics();
  const one = new Player({ username: 'load-001' }, null, 'http://127.0.0.1:1', { metrics, note: () => {} });
  one.show(view);
  const asked = [];
  let server = view;
  let answer = Promise.withResolvers();
  let read = null;
  one.request = async (method, path) => {
    asked.push(`${method} ${path}`);
    if (method === 'POST') return answer.promise;
    if (path === '/dashboard') return { status: 200, body: [] };
    // What a read answers is decided when it arrives.
    const answered = server ? { status: 200, body: server } : { status: 0, body: null };
    await read;
    return answered;
  };
  return {
    one,
    metrics,
    reads: () => asked.filter((request) => request === 'GET /games/a').length,
    asked,
    serverHas: (now) => { server = now; },
    move: () => one.command('moves', { from: 'e2', to: 'e4' }),
    async push(version, gameId = 'a', pushed = undefined) {
      one.updated({ type: 'game-updated', gameId, version, game: pushed });
      await settle();
    },
    async answers(body, status = 200) {
      answer.resolve({ status, body });
      await settle();
      answer = Promise.withResolvers();
    },
    async passes(ms) {
      t.mock.timers.tick(ms);
      await settle();
    },
    holdReads() {
      const held = Promise.withResolvers();
      read = held.promise;
      return async () => {
        read = null;
        held.resolve();
        await settle();
      };
    },
  };
}

test('the player who moved reads nothing, whenever and however often the push comes', async (t) => {
  const { move, push, answers, passes, reads, one, metrics } = playing(t, game(1));
  move();
  await push(2);
  await push(2);
  await answers(game(2));
  await push(2);
  await passes(LIMIT * 2);
  assert.equal(one.game.version, 2);
  assert.equal(reads(), 0);
  assert.equal(metrics.summary().counts['answer limits reached'], undefined);
});

test('the opponent reads once, straight away', async (t) => {
  const { push, serverHas, reads, one } = playing(t, game(1));
  serverHas(game(2));
  await push(2);
  assert.equal(reads(), 1);
  assert.equal(one.game.version, 2);
});

test('an answer older than a held push is followed by one read at once', async (t) => {
  const { move, push, answers, passes, serverHas, reads, one } = playing(t, game(1));
  move();
  serverHas(game(3));
  await push(3);
  await push(2);
  assert.equal(reads(), 0);
  await answers(game(2));
  assert.equal(reads(), 1);
  assert.equal(one.game.version, 3);
  await passes(LIMIT * 2);
  assert.equal(reads(), 1);
});

test('an answer newer than the push is enough', async (t) => {
  const { move, push, answers, reads, one } = playing(t, game(1));
  move();
  await push(2);
  await answers(game(3));
  await push(3);
  assert.equal(one.game.version, 3);
  assert.equal(reads(), 0);
});

test('a refused or lost command with a push held is followed by one read', async (t) => {
  for (const status of [409, 0]) {
    await t.test(String(status), async (inner) => {
      const { move, push, answers, passes, serverHas, reads, one } = playing(inner, game(1));
      move();
      serverHas(game(2));
      await push(2);
      assert.equal(reads(), 0);
      await answers(null, status);
      await passes(LIMIT * 2);
      assert.equal(reads(), 1);
      assert.equal(one.game.version, 2);
    });
  }
});

test('a slow answer is waited for 1.5 seconds from the first push, and never goes back', async (t) => {
  const { move, push, answers, passes, serverHas, reads, one, metrics } = playing(t, game(1));
  move();
  await passes(LIMIT * 2);
  await push(2);
  await passes(1000);
  serverHas(game(3));
  await push(3);
  await passes(499);
  assert.equal(reads(), 0);
  await passes(1);
  assert.equal(reads(), 1);
  assert.equal(one.game.version, 3);
  assert.equal(metrics.summary().counts['answer limits reached'], 1);
  await answers(game(2));
  await passes(LIMIT * 2);
  assert.equal(one.game.version, 3);
  assert.equal(reads(), 1);
});

test('a push during a read leads to one more, unless that read brings its version', async (t) => {
  await t.test('brings it', async (inner) => {
    const { push, holdReads, serverHas, reads } = playing(inner, game(1));
    const finish = holdReads();
    serverHas(game(2));
    await push(2);
    await push(2);
    await finish();
    assert.equal(reads(), 1);
  });
  await t.test('does not', async (inner) => {
    const { one, push, holdReads, serverHas, reads } = playing(inner, game(1));
    const finish = holdReads();
    one.reload();
    serverHas(game(2));
    await push(2);
    await push(2);
    await finish();
    assert.equal(reads(), 2);
    assert.equal(one.game.version, 2);
  });
});

// The game in the push (`D123`).

test('a game in a push is shown without a read, once, and is counted apart from the reads', async (t) => {
  const { one, push, serverHas, asked, metrics } = playing(t, game(1));
  serverHas(game(4));
  await push(2, 'a', game(2, { board: 'pushed' }));
  await push(2, 'a', game(2, { board: 'again' }));
  assert.deepEqual(one.game, game(2, { board: 'pushed' }));
  assert.deepEqual(asked, []);
  assert.deepEqual(metrics.summary().counts, { 'games pushed': 1 });

  await push(4);
  assert.equal(one.game.version, 4);
  assert.deepEqual(asked, ['GET /games/a']);
  assert.deepEqual(metrics.summary().counts, { 'games pushed': 1, 'reads after a push': 1 });
});

test('a late game in a push never goes back, and one that does not fit its push is read', async (t) => {
  const { one, push, serverHas, reads } = playing(t, game(3));
  await push(2, 'a', game(2));
  assert.equal(one.game.version, 3);
  assert.equal(reads(), 0);

  serverHas(game(5));
  await push(5, 'a', game(4));
  assert.equal(reads(), 1);
  assert.equal(one.game.version, 5);
  serverHas(game(6));
  await push(6, 'a', { gameId: 'b', version: 6 });
  assert.equal(reads(), 2);
  assert.deepEqual(one.game, game(6));
});

test('a game in a push is held while a command waits, and read if the answer is older', async (t) => {
  const { one, move, push, answers, serverHas, reads } = playing(t, game(1));
  move();
  serverHas(game(3));
  await push(3, 'a', game(3));
  assert.equal(one.game.version, 1);
  await answers(game(2));
  assert.equal(reads(), 1);
  assert.equal(one.game.version, 3);
});

test('a finished game, or one in doubt, is read although the push has it', async (t) => {
  await t.test('finished', async (inner) => {
    const { push, reads } = playing(inner, game(4, { result: 'DRAW' }));
    await push(5, 'a', game(5, { result: 'DRAW' }));
    assert.equal(reads(), 1);
  });
  await t.test('in doubt', async (inner) => {
    const { move, push, answers, serverHas, reads } = playing(inner, game(1));
    move();
    await answers(null, 0);
    serverHas(game(2));
    await push(2, 'a', game(2));
    assert.equal(reads(), 1);
  });
});

test('a push without a version always leads to one read', async (t) => {
  await t.test('nothing waiting', async (inner) => {
    const { push, reads } = playing(inner, game(1));
    await push(undefined);
    assert.equal(reads(), 1);
  });
  await t.test('at the answer', async (inner) => {
    const { move, push, answers, passes, reads } = playing(inner, game(1));
    move();
    await push(undefined);
    assert.equal(reads(), 0);
    await answers(game(2));
    await passes(LIMIT * 2);
    assert.equal(reads(), 1);
  });
  await t.test('at the limit', async (inner) => {
    const { move, push, answers, passes, reads } = playing(inner, game(1));
    move();
    await push(undefined);
    await passes(LIMIT);
    assert.equal(reads(), 1);
    await answers(game(2));
    assert.equal(reads(), 1);
  });
});

test('a finished game, or one in doubt after a failed read or a lost answer, is always read', async (t) => {
  await t.test('finished', async (inner) => {
    const { push, reads } = playing(inner, game(4, { result: 'DRAW' }));
    await push(4);
    assert.equal(reads(), 1);
  });
  await t.test('failed read', async (inner) => {
    const { one, push, serverHas, reads } = playing(inner, game(1));
    serverHas(null);
    await one.reload();
    serverHas(game(1));
    await push(1);
    assert.equal(reads(), 2);
    await push(1);
    assert.equal(reads(), 2, 'the read settled it');
  });
  await t.test('lost answer', async (inner) => {
    const { move, push, answers, reads } = playing(inner, game(1));
    move();
    await answers(null, 0);
    assert.equal(reads(), 0);
    await push(1);
    assert.equal(reads(), 1);
  });
});

test('a push held through the own game-ending command is dropped, and a later one read', async (t) => {
  const { one, push, answers, passes, serverHas, reads } = playing(t, game(1));
  one.command('resignation');
  await push(2);
  await answers(game(2, { result: 'BLACK_WINS' }));
  await passes(LIMIT * 2);
  assert.equal(reads(), 0);
  serverHas(game(2, { result: 'BLACK_WINS' }));
  await push(2);
  assert.equal(reads(), 1);
});

test('a push about another game reads the dashboard, and a held one never reads the next game', async (t) => {
  const { one, move, push, answers, passes, asked } = playing(t, game(1));
  await push(7, 'b');
  assert.deepEqual(asked, ['GET /dashboard']);

  move();
  await push(2);
  one.show({ gameId: 'b', version: 0 });
  await passes(LIMIT);
  await answers(game(2));
  assert.deepEqual(one.game, { gameId: 'b', version: 0 });
  assert.deepEqual(asked.filter((request) => request.startsWith('GET /games')), []);
});
