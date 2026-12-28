// Simulated players for the stage server (M24.9, V2 of docs/COMPUTE-ENGINE-DEPLOYMENT.md).
//
//   node scripts/load/load.mjs accounts --total 100 [--every 150]
//   node scripts/load/load.mjs run [--phases 20:30,40:15,100:2] [--move-every 5] [--out <file>]
//   node scripts/load/load.mjs issuer [--port 9999]      a stand-in for Supabase, for a local run
//
//   --target <name>   scripts/load/<name>.local.json (default: stage): serverUrl, supabaseUrl and
//                     publishableKey. Its accounts are kept beside it. Git ignores both.
//
// It loads only this machine or https://api-stage.<domain>, never the beta (see lib.mjs). `run`
// exits 1 if a gate of the design's section 9 is missed. Needs Node 22 or newer, and no packages.
// How to run it, locally first: docs/DEVELOPMENT.md, "Load tool".
import { readFileSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';
import { parseArgs } from 'node:util';

import { startIssuer } from './issuer.mjs';
import { AccountStore, createAccounts, judge, Metrics, parsePhases, requireSafeTarget } from './lib.mjs';
import { Pair, Player } from './players.mjs';

const pause = (ms) => new Promise((resolve) => setTimeout(resolve, ms));
const NOTES_KEPT = 200;

const { positionals, values } = parseArgs({
  allowPositionals: true,
  options: {
    target: { type: 'string', default: 'stage' },
    total: { type: 'string' },
    every: { type: 'string', default: '150' },
    phases: { type: 'string', default: '20:30,40:15,100:2' },
    'move-every': { type: 'string', default: '5' },
    'drop-every': { type: 'string', default: '30' },
    port: { type: 'string', default: '9999' },
    out: { type: 'string' },
  },
});

function openTarget() {
  if (!/^[a-z0-9-]+$/.test(values.target)) throw new Error('A target is a short name, such as stage');
  const file = (kind) => join(import.meta.dirname, `${values.target}${kind}.local.json`);
  const target = JSON.parse(readFileSync(file(''), 'utf8'));
  requireSafeTarget(target);
  return { target, store: new AccountStore(file('-accounts'), target) };
}

function print({ phase, summary, gates }) {
  console.log(`\n${phase.players} players for ${phase.minutes} minutes`);
  console.table(summary.times);
  console.log(Object.entries(summary.counts).map(([name, count]) => `${name}: ${count}`).join(', '));
  for (const { name, value, limit, passed } of gates) {
    console.log(`  ${passed ? 'pass' : 'FAIL'}  ${name}: ${value ?? 'nothing measured'} (at most ${limit})`);
  }
}

async function run() {
  const { target, store } = openTarget();
  const phases = parsePhases(values.phases);
  const most = phases.at(-1).players;
  if (store.accounts.length < most) throw new Error(`${most} players need ${most} accounts, not ${store.accounts.length}`);
  const everyMs = Number(values['move-every']) * 1000;
  const dropMs = Number(values['drop-every']) * 1000;
  if (!(everyMs > 0) || !(dropMs > 0)) throw new Error('--move-every and --drop-every are seconds');

  const notes = [];
  const load = {
    metrics: new Metrics(),
    note: (text) => {
      if (notes.length < NOTES_KEPT) notes.push(`${new Date().toISOString()} ${text}`);
    },
  };
  const pairs = [];
  const results = [];

  // One phone at a time loses its network.
  const drops = setInterval(() => {
    const live = pairs.flatMap((pair) => pair.players).filter((player) => player.connected);
    if (live.length > 0) live[Math.floor(Math.random() * live.length)].drop();
  }, dropMs);

  try {
    for (const phase of phases) {
      const joining = [];
      for (let i = pairs.length * 2; i < phase.players; i += 2) {
        const [first, second] = store.accounts.slice(i, i + 2).map((account) => new Player(account, store, target.serverUrl, load));
        joining.push(new Pair(first, second, load, everyMs));
      }
      for (const pair of joining) {
        await pair.start();
        pairs.push(pair);
        pair.playing = pair.play();
        pair.players.forEach((player) => player.lookAround());
      }
      // Joining is not measured: the phase starts once everyone is playing.
      load.metrics = new Metrics();
      const started = new Date();
      console.log(`${started.toISOString()} ${phase.players} players for ${phase.minutes} minutes`);
      await Promise.race([pause(phase.minutes * 60_000), ...pairs.map((pair) => pair.playing)]);
      const summary = load.metrics.summary();
      const result = { phase, started, ended: new Date(), summary, gates: judge(summary) };
      results.push(result);
      print(result);
    }
  } finally {
    clearInterval(drops);
    pairs.forEach((pair) => pair.stop());
    if (notes.length > 0) console.log(`\nNotes:\n${notes.join('\n')}`);
    if (values.out) writeFileSync(values.out, JSON.stringify({ results, notes }, null, 2));
  }
  return results.every(({ gates }) => gates.every(({ passed }) => passed));
}

switch (positionals[0]) {
  case 'accounts': {
    const total = Number(values.total);
    const everyMs = Number(values.every) * 1000;
    if (!Number.isInteger(total) || total < 1 || !(everyMs >= 0)) throw new Error('accounts needs --total, and --every in seconds');
    const { store } = openTarget();
    await createAccounts(store, total, { everyMs, limitedMs: 15 * 60_000 });
    break;
  }
  case 'run':
    process.exitCode = (await run()) ? 0 : 1;
    break;
  case 'issuer':
    console.log((await startIssuer({ port: Number(values.port) })).url);
    break;
  default:
    throw new Error('usage: load.mjs accounts | run | issuer (see the top of this file)');
}
