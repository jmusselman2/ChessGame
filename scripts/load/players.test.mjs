// Tests for what a simulated player shows (M24.9). Playing is tested by a run against the local
// server: docs/DEVELOPMENT.md.
import assert from 'node:assert/strict';
import { test } from 'node:test';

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
