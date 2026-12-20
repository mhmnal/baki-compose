import test from 'node:test';
import assert from 'node:assert/strict';
import { mkdtemp, rm, writeFile, readFile, readdir } from 'node:fs/promises';
import { existsSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { createBakiServer, mergeData } from './server.mjs';
import { encryptBackup, decryptBackup, ENCRYPTED_BACKUP_PREFIX } from './backup-crypto.mjs';

async function withServer(opts, fn) {
  const dir = await mkdtemp(join(tmpdir(), 'baki-srv-test-'));
  const dataDir = join(dir, 'data');
  const apkDir = join(dir, 'dist');
  const mirrorDir = join(dir, 'mirror');
  if (opts.setup) await opts.setup({ dir, dataDir, apkDir, mirrorDir });
  const srv = createBakiServer({
    dataDir,
    apkDir,
    port: 0,
    host: '127.0.0.1',
    noDiscovery: true,
    quiet: true,
    ...opts.serverOpts,
  });
  const info = await srv.start();
  const baseUrl = `http://127.0.0.1:${info.port}`;
  try {
    return await fn({ baseUrl, dataDir, apkDir, mirrorDir, srv });
  } finally {
    await srv.close();
    await rm(dir, { recursive: true, force: true });
  }
}

test('backup-crypto produces BAKI-BACKUP-1 RT1 AES-GCM envelopes compatible with Compose Export.kt', () => {
  const plain = JSON.stringify({ v: 1, entries: [{ id: 'e1', amount: 1550 }] });
  const enc = encryptBackup(plain, 'my-secret-passphrase');
  assert.ok(enc.startsWith(ENCRYPTED_BACKUP_PREFIX));
  const raw = Buffer.from(enc.slice(ENCRYPTED_BACKUP_PREFIX.length), 'base64');
  assert.equal(raw.subarray(0, 3).toString('utf8'), 'RT1');
  assert.equal(raw[3], 12); // 12-byte GCM IV
  assert.equal(decryptBackup(enc, 'my-secret-passphrase'), plain);
  assert.throws(() => decryptBackup(enc, 'wrong-passphrase'));
});

test('auto-migrates legacy routes.json to per-route chunks and supports ETag 304 + updatedAfter delta', async () => {
  await withServer({
    setup: async ({ dataDir }) => {
      const { mkdir } = await import('node:fs/promises');
      await mkdir(dataDir, { recursive: true });
      await writeFile(join(dataDir, 'routes.json'), JSON.stringify({
        v: 1,
        items: {
          'shift-old': { shiftId: 'shift-old', date: '2026-11-10', blob: 'a'.repeat(32), at: '2026-11-10T10:00:00.000Z' },
          'shift-new': { shiftId: 'shift-new', date: '2026-12-15', blob: 'b'.repeat(32), at: '2026-12-15T10:00:00.000Z' },
        },
      }));
    },
    serverOpts: { token: 'tok-123' },
  }, async ({ baseUrl, dataDir }) => {
    assert.ok(existsSync(join(dataDir, 'routes', 'index.json')));
    assert.ok(existsSync(join(dataDir, 'routes.json.migrated')));
    assert.equal(existsSync(join(dataDir, 'routes.json')), false);

    // Unauthorized blocked
    const unauth = await fetch(`${baseUrl}/api/routes`);
    assert.equal(unauth.status, 401);

    // Full pull with ETag
    const headers = { 'x-baki-token': 'tok-123', 'x-baki-device': 'Pixel 8a' };
    const r1 = await fetch(`${baseUrl}/api/routes?since=2026-11-01`, { headers });
    assert.equal(r1.status, 200);
    const etag = r1.headers.get('etag');
    assert.ok(etag);
    const j1 = await r1.json();
    assert.equal(j1.total, 2);
    assert.equal(j1.items.length, 2);

    // Unchanged ETag returns 304
    const r304 = await fetch(`${baseUrl}/api/routes?since=2026-11-01`, {
      headers: { ...headers, 'if-none-match': etag },
    });
    assert.equal(r304.status, 304);

    // Upload one new route -> invalidates ETag and only writes its own chunk
    const beforeUploadMs = Date.now() - 10;
    const up = await fetch(`${baseUrl}/api/routes`, {
      method: 'POST',
      headers: { ...headers, 'content-type': 'application/json' },
      body: JSON.stringify({
        items: [{
          shiftId: 'shift-today',
          date: '2026-12-17',
          blob: 'c'.repeat(40),
          summary: { movingPct: 74, avgMovingKmh: 34.6, waitMs: 900000, fareCount: 9, deadheadKm: 18.4 },
        }],
      }),
    });
    assert.equal(up.status, 200);
    const jUp = await up.json();
    assert.equal(jUp.stored, 3);

    // /api/insights exposes non-PII route summary stats & rolling 28d summary
    const ins = await fetch(`${baseUrl}/api/insights`, { headers });
    assert.equal(ins.status, 200);
    const jIns = await ins.json();
    assert.equal(jIns.routesStored, 3);
    assert.equal(jIns.routeTelemetryCount, 1);
    assert.equal(jIns.avgRouteMovingPct, 74);

    // Incremental updatedAfter only returns the newly uploaded route
    const delta = await fetch(`${baseUrl}/api/routes?since=2026-11-01&updatedAfter=${beforeUploadMs}`, { headers });
    assert.equal(delta.status, 200);
    const jDelta = await delta.json();
    assert.equal(jDelta.total, 3);
    assert.equal(jDelta.items.length, 1);
    assert.equal(jDelta.items[0].shiftId, 'shift-today');
  });
});

test('write integrity guard blocks >50% entry drops unless ?force=1, and preserves coverAnchorMs + vehicleTrackers', async () => {
  await withServer({
    serverOpts: { token: 'secret' },
  }, async ({ baseUrl, dataDir }) => {
    const headers = { 'x-baki-token': 'secret', 'x-baki-device': 'Pixel 8a', 'content-type': 'application/json' };
    const entries = Array.from({ length: 12 }, (_, i) => ({
      id: `e-${i}`,
      date: '2026-12-16',
      type: 'expense',
      cat: i === 0 ? 'maintenance' : 'food',
      amount: 1000 + i,
      note: `meal ${i}`,
      updated: '2026-12-16T10:00:00.000Z',
      loggedAt: '2026-12-16T09:45:00.000Z',
      ...(i === 0 ? { odo: 81200 } : {}),
    }));

    const seedRes = await fetch(`${baseUrl}/api/data`, {
      method: 'POST',
      headers,
      body: JSON.stringify({
        data: {
          entries,
          shifts: [
            { id: 'sh-1', date: '2026-12-16', start: '08:00', hours: 5, km: 90, gross: 15000, extra: 1250, reimbursedTolls: true, updated: '2026-12-16T14:00:00Z' },
          ],
          settings: {
            coverAnchorMs: 1797400000000,
            dailyNetTargetCents: 15000,
            vehicleTrackers: [
              { id: 'oil', name: 'Engine oil', kind: 'km', targetKm: 85000, intervalKm: 5000, updated: '2026-12-16T10:00:00Z' },
            ],
          },
        },
      }),
    });
    assert.equal(seedRes.status, 200);
    const seeded = await seedRes.json();
    assert.equal(seeded.entries, 12);
    assert.equal(seeded.data.entries.find(e => e.id === 'e-0').odo, 81200);
    assert.equal(seeded.data.entries.find(e => e.id === 'e-0').loggedAt, '2026-12-16T09:45:00.000Z');
    assert.equal(seeded.data.shifts[0].reimbursedTolls, true);
    assert.equal(seeded.data.settings.coverAnchorMs, 1797400000000);
    assert.equal(seeded.data.settings.dailyNetTargetCents, 15000);
    assert.equal(seeded.data.settings.vehicleTrackers.length, 1);
    assert.equal(seeded.data.settings.vehicleTrackers[0].targetKm, 85000);

    // Attempt to delete 10 of 12 entries via tombstones -> blocked with 409
    const wipeIds = entries.slice(0, 10).map(e => e.id);
    const blocked = await fetch(`${baseUrl}/api/data`, {
      method: 'POST',
      headers,
      body: JSON.stringify({ data: { entries: [] }, deletedIds: wipeIds }),
    });
    assert.equal(blocked.status, 409);
    const jBlocked = await blocked.json();
    assert.equal(jBlocked.before, 12);
    assert.equal(jBlocked.after, 2);

    // Same drop with ?force=1 succeeds and saves a pre-shrink backup
    const forced = await fetch(`${baseUrl}/api/data?force=1`, {
      method: 'POST',
      headers,
      body: JSON.stringify({ data: { entries: [] }, deletedIds: wipeIds }),
    });
    assert.equal(forced.status, 200);
    const jForced = await forced.json();
    assert.equal(jForced.entries, 2);
    const backups = await readdir(join(dataDir, 'backups'));
    assert.ok(backups.some(f => f.includes('pre-shrink')));
  });
});

test('serves /api/latest semver APK metadata, /api/health with devices, and /api/backup/now encrypted snapshot', async () => {
  await withServer({
    setup: async ({ apkDir }) => {
      const { mkdir } = await import('node:fs/promises');
      await mkdir(apkDir, { recursive: true });
      await writeFile(join(apkDir, 'baki-compose-0.136.0.apk'), 'apk-136-bytes');
      await writeFile(join(apkDir, 'baki-compose-0.137.0.apk'), 'apk-137-bytes-newer');
      await writeFile(join(apkDir, 'baki-compose-0.999.0-debug.apk'), 'debug-ignored');
      await writeFile(join(apkDir, 'baki-compose-0.999.0-smoke.apk'), 'smoke-ignored');
    },
    serverOpts: { token: 'tok-xyz', backupPassphrase: 'drive-vault-password' },
  }, async ({ baseUrl, dataDir }) => {
    // /api/latest is public and picks 0.137.0 over 0.136.0 and ignores debug/smoke
    const latestRes = await fetch(`${baseUrl}/api/latest`);
    assert.equal(latestRes.status, 200);
    const jLatest = await latestRes.json();
    assert.equal(jLatest.latest.version, '0.137.0');
    assert.equal(jLatest.latest.name, 'baki-compose-0.137.0.apk');
    assert.equal(jLatest.latest.sha256.length, 64);

    // /apk redirects and downloads cleanly
    const redir = await fetch(`${baseUrl}/apk`, { redirect: 'manual' });
    assert.equal(redir.status, 302);
    assert.equal(redir.headers.get('location'), '/apk/baki-compose-0.137.0.apk');
    const dlBin = await fetch(`${baseUrl}${redir.headers.get('location')}`);
    assert.equal(dlBin.status, 200);
    assert.equal(await dlBin.text(), 'apk-137-bytes-newer');

    // Seed an entry from "Pixel 8a" and trigger on-demand encrypted backup from "Linux Desktop"
    await fetch(`${baseUrl}/api/data`, {
      method: 'POST',
      headers: { 'x-baki-token': 'tok-xyz', 'x-baki-device': 'Pixel 8a', 'content-type': 'application/json' },
      body: JSON.stringify({
        data: { entries: [{ id: 'e1', date: '2026-12-17', type: 'income', cat: 'grab', amount: 5000, updated: '2026-12-17T08:00:00Z' }] },
      }),
    });

    const bRes = await fetch(`${baseUrl}/api/backup/now`, {
      method: 'POST',
      headers: { 'x-baki-token': 'tok-xyz', 'x-baki-device': 'Linux Desktop' },
    });
    assert.equal(bRes.status, 200);
    const jBackup = await bRes.json();
    assert.equal(jBackup.encrypted, true);
    assert.equal(jBackup.keySource, 'passphrase');
    const encText = await readFile(join(dataDir, 'encrypted-backups', jBackup.file), 'utf8');
    const dec = JSON.parse(decryptBackup(encText, 'drive-vault-password'));
    assert.equal(dec.entries.length, 1);
    assert.equal(dec.entries[0].id, 'e1');

    // /api/health reports both devices, latest backup, and latest APK
    const hRes = await fetch(`${baseUrl}/api/health`, {
      headers: { 'x-baki-token': 'tok-xyz', 'x-baki-device': 'Linux Desktop' },
    });
    assert.equal(hRes.status, 200);
    const jHealth = await hRes.json();
    assert.equal(jHealth.entries, 1);
    assert.equal(jHealth.latestApk.version, '0.137.0');
    assert.ok(jHealth.latestBackup.name.endsWith('.bakienc'));
    const names = jHealth.devices.map(d => d.name);
    assert.ok(names.includes('Pixel 8a'));
    assert.ok(names.includes('Linux Desktop'));
  });
});

test('mergeData preserves unified reservedFunds and custom fund reserveTxns with tombstones', () => {
  const base = {
    v: 1,
    updatedAt: '2026-12-10T10:00:00Z',
    entries: [],
    shifts: [],
    statements: {},
    settings: {
      cats: { in: [], out: [] },
      reservedFunds: [
        { id: 'fuel', name: 'Fuel', mode: 'auto_km', linkedCats: ['fuel'], targetCents: 18000, carryOver: true, active: true, updated: '2026-12-10T09:00:00Z' },
        { id: 'fund-tyres', name: 'Tyres', mode: 'sinking', linkedCats: [], targetCents: 60000, carryOver: true, active: true, updated: '2026-12-10T09:00:00Z' },
      ],
      deductReservesFromSafeToSpend: true,
    },
    reserveTxns: [
      { id: 'tx-tyre-1', fund: 'fund-tyres', amount: 15000, date: '2026-12-09', note: 'Set aside', updated: '2026-12-09T10:00:00Z' },
      { id: 'tx-tyre-dead', fund: 'fund-tyres', amount: 5000, date: '2026-12-08', note: 'Oops', updated: '2026-12-08T10:00:00Z' },
    ],
    tomb: { ids: [], cats: [] },
  };

  // Legacy client pushes without reservedFunds or deductReservesFromSafeToSpend; must not wipe server funds!
  const legacyPush = {
    v: 1,
    updatedAt: '2026-12-11T10:00:00Z',
    entries: [],
    shifts: [],
    settings: { cats: { in: [], out: [] } },
    reserveTxns: [
      { id: 'tx-tyre-2', fund: 'env-roadtax', amount: 10000, date: '2026-12-11', note: 'Road tax', updated: '2026-12-11T10:00:00Z' },
    ],
  };

  const merged = mergeData(base, legacyPush, { deletedIds: ['tx-tyre-dead'] });
  assert.equal(merged.settings.deductReservesFromSafeToSpend, true);
  assert.deepEqual(merged.settings.reservedFunds.map(f => f.id).sort(), ['fuel', 'fund-tyres']);
  const txnIds = merged.reserveTxns.map(t => t.id).sort();
  assert.deepEqual(txnIds, ['tx-tyre-1', 'tx-tyre-2']);
  assert.equal(merged.reserveTxns.find(t => t.id === 'tx-tyre-2').fund, 'env-roadtax');
});
