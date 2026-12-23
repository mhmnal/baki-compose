import test from 'node:test';
import assert from 'node:assert/strict';
import { mkdtemp, rm, writeFile, readFile, readdir } from 'node:fs/promises';
import { existsSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { createBakiServer, mergeData } from './server.mjs';
import {
  encryptBackup,
  encryptBackupV1Legacy,
  decryptBackup,
  ENCRYPTED_BACKUP_PREFIX,
  ENCRYPTED_BACKUP_PREFIX_V1,
} from './backup-crypto.mjs';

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

test('backup-crypto produces BAKI-BACKUP-2 salted PBKDF2-HMAC-SHA256 envelopes and decrypts legacy BAKI-BACKUP-1', () => {
  const plain = JSON.stringify({ v: 1, entries: [{ id: 'e1', amount: 1550 }] });
  const enc1 = encryptBackup(plain, 'my-secret-passphrase');
  const enc2 = encryptBackup(plain, 'my-secret-passphrase');
  assert.ok(enc1.startsWith(ENCRYPTED_BACKUP_PREFIX));
  assert.notEqual(enc1, enc2, 'random salt + IV must produce distinct envelopes');
  const raw = Buffer.from(enc1.slice(ENCRYPTED_BACKUP_PREFIX.length), 'base64');
  assert.equal(raw.subarray(0, 3).toString('utf8'), 'BK2');
  assert.equal(raw[3], 16); // 16-byte random salt
  assert.equal(raw.readUInt32BE(20), 210_000); // PBKDF2 iterations
  assert.equal(raw[24], 12); // 12-byte GCM IV
  assert.equal(decryptBackup(enc1, 'my-secret-passphrase'), plain);
  assert.throws(() => decryptBackup(enc1, 'wrong-passphrase'));

  // Legacy v1 (BAKI-BACKUP-1: RT1 SHA-256) remains decrypt-compatible.
  const legacy = encryptBackupV1Legacy(plain, 'my-secret-passphrase');
  assert.ok(legacy.startsWith(ENCRYPTED_BACKUP_PREFIX_V1));
  assert.equal(decryptBackup(legacy, 'my-secret-passphrase'), plain);
});

test('mergeData prevents equal-timestamp legacy push without fieldUpdated from clobbering field-stamped settings', () => {
  const base = {
    v: 1,
    updatedAt: '2026-12-23T10:00:00.000Z',
    entries: [],
    shifts: [],
    settings: {
      profit: { fuelPrice: 2.05, kmPerLitre: 14.5, wearPerKm: 0.11, targetRate: 22.0, avgSpeed: 32, grabInsurance: 7.5 },
      dailyFoodCapCents: 2500,
      fieldUpdated: {
        profit: '2026-12-23T10:00:00.000Z',
        dailyFoodCapCents: '2026-12-23T10:00:00.000Z',
      },
    },
  };
  const freshInstallDefaultPush = {
    v: 1,
    updatedAt: '2026-12-23T10:00:00.000Z',
    entries: [],
    shifts: [],
    settings: {
      profit: { fuelPrice: 1.99, kmPerLitre: 11.0, wearPerKm: 0.09, targetRate: 18.0, avgSpeed: 30, grabInsurance: 7.5 },
      dailyFoodCapCents: null,
      fieldUpdated: {},
    },
  };
  const merged = mergeData(base, freshInstallDefaultPush);
  assert.equal(merged.settings.profit.kmPerLitre, 14.5);
  assert.equal(merged.settings.dailyFoodCapCents, 2500);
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


/* -------------------- Wave 1 Hardening & Comprehensive Server Suite -------------------- */

test('explicit null on Entry.odo clears odo during mergeData while omitted odo preserves existing value', () => {
  const base = {
    v: 1,
    updatedAt: '2026-12-20T10:00:00Z',
    entries: [{ id: 'e1', date: '2026-12-20', type: 'expense', cat: 'fuel', amount: 4500, odo: 82000, updated: '2026-12-20T10:00:00Z' }],
    shifts: [],
  };
  // Legacy client omits odo -> preserved
  const legacyMerged = mergeData(base, {
    updatedAt: '2026-12-20T10:05:00Z',
    entries: [{ id: 'e1', date: '2026-12-20', type: 'expense', cat: 'fuel', amount: 4600, updated: '2026-12-20T10:05:00Z' }],
  });
  assert.equal(legacyMerged.entries[0].odo, 82000);
  assert.equal(legacyMerged.entries[0].amount, 4600);

  // Explicit null clears odo
  const clearedMerged = mergeData(legacyMerged, {
    updatedAt: '2026-12-20T10:10:00Z',
    entries: [{ id: 'e1', date: '2026-12-20', type: 'expense', cat: 'fuel', amount: 4600, odo: null, updated: '2026-12-20T10:10:00Z' }],
  });
  assert.equal(Object.prototype.hasOwnProperty.call(clearedMerged.entries[0], 'odo'), false);
});

test('explicit null clears nullable Settings fields via HTTP POST /api/data', async () => {
  await withServer({ serverOpts: { token: 'tok' } }, async ({ baseUrl }) => {
    const headers = { 'x-baki-token': 'tok', 'content-type': 'application/json' };
    const seeded = await fetch(`${baseUrl}/api/data`, {
      method: 'POST',
      headers,
      body: JSON.stringify({
        data: {
          updatedAt: '2026-12-20T10:00:00Z',
          entries: [{ id: 'e1', date: '2026-12-20', type: 'expense', cat: 'fuel', amount: 3000, odo: 80000, updated: '2026-12-20T10:00:00Z' }],
          settings: {
            dailyFoodCapCents: 2500,
            nextServiceKm: 90000,
            coverAnchorMs: 1797400000000,
            dailyNetTargetCents: 15000,
            cashAnchoredOn: '2026-12-20',
          },
        },
      }),
    });
    assert.equal((await seeded.json()).data.settings.dailyFoodCapCents, 2500);

    const cleared = await fetch(`${baseUrl}/api/data`, {
      method: 'POST',
      headers,
      body: JSON.stringify({
        data: {
          updatedAt: '2026-12-21T10:00:00Z',
          entries: [{ id: 'e1', date: '2026-12-20', type: 'expense', cat: 'fuel', amount: 3000, odo: null, updated: '2026-12-21T10:00:00Z' }],
          settings: {
            dailyFoodCapCents: null,
            nextServiceKm: null,
            coverAnchorMs: null,
            dailyNetTargetCents: null,
            cashAnchoredOn: null,
            fieldUpdated: {
              dailyFoodCapCents: '2026-12-21T10:00:00Z',
              nextServiceKm: '2026-12-21T10:00:00Z',
              coverAnchorMs: '2026-12-21T10:00:00Z',
              dailyNetTargetCents: '2026-12-21T10:00:00Z',
              cashAnchoredOn: '2026-12-21T10:00:00Z',
            },
          },
        },
      }),
    });
    assert.equal(cleared.status, 200);
    const body = await cleared.json();
    assert.equal(body.data.entries[0].odo, undefined);
    assert.equal(body.data.settings.dailyFoodCapCents, null);
    assert.equal(body.data.settings.nextServiceKm, null);
    assert.equal(body.data.settings.coverAnchorMs, null);
    assert.equal(body.data.settings.dailyNetTargetCents, null);
    assert.equal(body.data.settings.cashAnchoredOn, null);
  });
});

test('field-level Settings.fieldUpdated merge preserves concurrent offline edits on separate fields', () => {
  const base = {
    v: 1,
    updatedAt: '2026-12-21T10:05:00Z',
    entries: [],
    shifts: [],
    settings: {
      dailyFoodCapCents: null,
      coverAnchorMs: 1797000000000,
      dailyNetTargetCents: 14000,
      deductReservesFromSafeToSpend: true,
      fieldUpdated: {
        dailyFoodCapCents: '2026-12-21T10:05:00Z',
        deductReservesFromSafeToSpend: '2026-12-21T10:05:00Z',
      },
    },
  };
  const incoming = {
    v: 1,
    updatedAt: '2026-12-21T10:06:00Z',
    entries: [],
    shifts: [],
    settings: {
      dailyFoodCapCents: 2500, // stale from before Phone A cleared it
      coverAnchorMs: 1797600000000,
      dailyNetTargetCents: 18000,
      deductReservesFromSafeToSpend: false, // stale
      fieldUpdated: {
        coverAnchorMs: '2026-12-21T10:06:00Z',
        dailyNetTargetCents: '2026-12-21T10:06:00Z',
      },
    },
  };
  const merged = mergeData(base, incoming);
  assert.equal(merged.settings.dailyFoodCapCents, null);
  assert.equal(merged.settings.deductReservesFromSafeToSpend, true);
  assert.equal(merged.settings.coverAnchorMs, 1797600000000);
  assert.equal(merged.settings.dailyNetTargetCents, 18000);
  assert.equal(merged.settings.fieldUpdated.dailyFoodCapCents, '2026-12-21T10:05:00Z');
  assert.equal(merged.settings.fieldUpdated.coverAnchorMs, '2026-12-21T10:06:00Z');
});

test('timestamped TOMB_MAX eviction deterministically drops oldest tombstones and preserves newest', () => {
  const oldIds = Array.from({ length: 605 }, (_, i) => `old-${String(i).padStart(4, '0')}`);
  const idAt = {};
  oldIds.forEach((id, i) => {
    idAt[id] = new Date(Date.UTC(2026, 0, 1) + i * 60_000).toISOString();
  });
  const base = { v: 1, updatedAt: '2026-12-20T00:00:00Z', entries: [], shifts: [], tomb: { ids: oldIds, cats: [], idAt } };
  const merged = mergeData(base, { entries: [], shifts: [] }, { deletedIds: ['brand-new-delete'] });
  assert.equal(merged.tomb.ids.length, 600);
  assert.ok(merged.tomb.ids.includes('brand-new-delete'));
  assert.equal(merged.tomb.ids.includes('old-0000'), false);
  assert.ok(merged.tomb.idAt['brand-new-delete']);
});

test('undeleteIds restores a previously tombstoned entry and removes its idAt timestamp', () => {
  const base = {
    v: 1,
    updatedAt: '2026-12-20T10:00:00Z',
    entries: [],
    shifts: [],
    tomb: { ids: ['e-undo'], cats: [], idAt: { 'e-undo': '2026-12-20T09:00:00Z' } },
  };
  const restored = mergeData(
    base,
    { entries: [{ id: 'e-undo', date: '2026-12-20', type: 'expense', cat: 'food', amount: 1200, updated: '2026-12-20T10:05:00Z' }] },
    { undeleteIds: ['e-undo'] },
  );
  assert.equal(restored.entries.length, 1);
  assert.equal(restored.tomb.ids.includes('e-undo'), false);
  assert.equal(restored.tomb.idAt?.['e-undo'], undefined);
});

test('cleanStatements preserves delivery_net and other_payments across mergeData', () => {
  const merged = mergeData(
    { v: 1, entries: [], shifts: [], statements: {} },
    {
      entries: [],
      shifts: [],
      statements: {
        '2026-12-14': {
          week_start: '2026-12-14',
          income: 500,
          deductions: 30,
          weekly: 470,
          transport_net: 390,
          delivery_net: 80,
          other_payments: 15.5,
          imported_at: '2026-12-21T08:00:00Z',
        },
      },
    },
  );
  assert.equal(merged.statements['2026-12-14'].delivery_net, 80);
  assert.equal(merged.statements['2026-12-14'].other_payments, 15.5);
});

test('encrypted backup bundles sealed route blobs and mirrors to backupMirrorDir', async () => {
  await withServer({
    serverOpts: { token: 'tok', backupPassphrase: 'vault-pass' },
  }, async ({ baseUrl, dataDir, mirrorDir, srv }) => {
    const srvWithMirror = createBakiServer({
      dataDir,
      port: 0,
      host: '127.0.0.1',
      noDiscovery: true,
      quiet: true,
      token: 'tok',
      backupPassphrase: 'vault-pass',
      backupMirrorDir: mirrorDir,
    });
    const info = await srvWithMirror.start();
    const url = `http://127.0.0.1:${info.port}`;
    try {
      const headers = { 'x-baki-token': 'tok', 'content-type': 'application/json' };
      await fetch(`${url}/api/data`, {
        method: 'POST',
        headers,
        body: JSON.stringify({ data: { entries: [{ id: 'e1', date: '2026-12-21', type: 'income', cat: 'grab', amount: 8800, updated: '2026-12-21T08:00:00Z' }] } }),
      });
      await fetch(`${url}/api/routes`, {
        method: 'POST',
        headers,
        body: JSON.stringify({ items: [{ shiftId: 'sh-route-1', date: '2026-12-21', blob: 'z'.repeat(48) }] }),
      });
      const res = await fetch(`${url}/api/backup/now`, { method: 'POST', headers: { 'x-baki-token': 'tok' } });
      assert.equal(res.status, 200);
      const meta = await res.json();
      assert.equal(meta.routes, 1);
      assert.ok(meta.mirroredTo);
      const mirroredText = await readFile(meta.mirroredTo, 'utf8');
      const dec = JSON.parse(decryptBackup(mirroredText, 'vault-pass'));
      assert.equal(dec.entries.length, 1);
      assert.equal(dec.sealedRoutes.length, 1);
      assert.equal(dec.sealedRoutes[0].shiftId, 'sh-route-1');
    } finally {
      await srvWithMirror.close();
    }
  });
});

test('auth enforcement: /api/ping is public while /api/data, /api/ops, /api/health, /api/backup/now require valid token', async () => {
  await withServer({ serverOpts: { token: 'super-secret-token' } }, async ({ baseUrl }) => {
    const ping = await fetch(`${baseUrl}/api/ping`);
    assert.equal(ping.status, 200);

    for (const [method, path] of [
      ['GET', '/api/data'],
      ['POST', '/api/data'],
      ['POST', '/api/ops'],
      ['GET', '/api/health'],
      ['POST', '/api/backup/now'],
      ['GET', '/api/insights'],
    ]) {
      const rMissing = await fetch(`${baseUrl}${path}`, { method });
      assert.equal(rMissing.status, 401, `${method} ${path} without token must be 401`);
      const rWrong = await fetch(`${baseUrl}${path}`, { method, headers: { 'x-baki-token': 'wrong' } });
      assert.equal(rWrong.status, 401, `${method} ${path} with wrong token must be 401`);
    }
  });
});

test('GET /api/data supports ETag 304 Not Modified and updates ETag on write', async () => {
  await withServer({ serverOpts: { token: 'tok' } }, async ({ baseUrl }) => {
    const headers = { 'x-baki-token': 'tok', 'content-type': 'application/json' };
    await fetch(`${baseUrl}/api/data`, {
      method: 'POST',
      headers,
      body: JSON.stringify({ data: { entries: [{ id: 'e1', date: '2026-12-21', type: 'expense', cat: 'food', amount: 1500, updated: '2026-12-21T09:00:00Z' }] } }),
    });
    const g1 = await fetch(`${baseUrl}/api/data`, { headers: { 'x-baki-token': 'tok' } });
    assert.equal(g1.status, 200);
    const etag1 = g1.headers.get('etag');
    assert.ok(etag1);

    const g304 = await fetch(`${baseUrl}/api/data`, { headers: { 'x-baki-token': 'tok', 'if-none-match': etag1 } });
    assert.equal(g304.status, 304);

    await fetch(`${baseUrl}/api/data`, {
      method: 'POST',
      headers,
      body: JSON.stringify({ data: { entries: [{ id: 'e2', date: '2026-12-21', type: 'expense', cat: 'fuel', amount: 4000, updated: '2026-12-21T09:05:00Z' }] } }),
    });
    const g2 = await fetch(`${baseUrl}/api/data`, { headers: { 'x-baki-token': 'tok', 'if-none-match': etag1 } });
    assert.equal(g2.status, 200);
    assert.notEqual(g2.headers.get('etag'), etag1);
  });
});

test('POST /api/ops applies entry upsert/delete idempotently and rejects duplicate replays cleanly', async () => {
  await withServer({ serverOpts: { token: 'tok' } }, async ({ baseUrl }) => {
    const headers = { 'x-baki-token': 'tok', 'content-type': 'application/json' };
    const entry = { id: 'op-e1', date: '2026-12-21', type: 'expense', cat: 'food', amount: 1800, note: 'Nasi lemak', updated: '2026-12-21T08:00:00Z' };
    const opUpsert = { id: 'op-1', seq: 1, entity: 'entry', entityId: 'op-e1', kind: 'upsert', payload: JSON.stringify(entry), updated: entry.updated };

    const r1 = await fetch(`${baseUrl}/api/ops`, { method: 'POST', headers, body: JSON.stringify({ ops: [opUpsert] }) });
    assert.equal(r1.status, 200);
    const j1 = await r1.json();
    assert.deepEqual(j1.accepted, ['op-1']);
    assert.equal(j1.entries, 1);

    // Replaying the same op id is idempotent
    const rReplay = await fetch(`${baseUrl}/api/ops`, { method: 'POST', headers, body: JSON.stringify({ ops: [opUpsert] }) });
    assert.equal(rReplay.status, 200);
    assert.equal((await rReplay.json()).entries, 1);

    // Delete op removes entry and records tombstone
    const opDel = { id: 'op-2', seq: 2, entity: 'entry', entityId: 'op-e1', kind: 'delete', payload: '', updated: '2026-12-21T08:05:00Z' };
    const rDel = await fetch(`${baseUrl}/api/ops`, { method: 'POST', headers, body: JSON.stringify({ ops: [opDel] }) });
    assert.equal(rDel.status, 200);
    assert.equal((await rDel.json()).entries, 0);
  });
});

test('POST /api/ops supports store replace operation and validates malformed ops', async () => {
  await withServer({ serverOpts: { token: 'tok' } }, async ({ baseUrl }) => {
    const headers = { 'x-baki-token': 'tok', 'content-type': 'application/json' };
    const bad = await fetch(`${baseUrl}/api/ops`, { method: 'POST', headers, body: JSON.stringify({ ops: [{ id: 'x', entity: 'unknown', kind: 'upsert' }] }) });
    assert.equal(bad.status, 400);

    const storeSnap = { v: 1, updatedAt: '2026-12-21T10:00:00Z', entries: [{ id: 's-e1', date: '2026-12-21', type: 'income', cat: 'grab', amount: 9500, updated: '2026-12-21T10:00:00Z' }], shifts: [] };
    const ok = await fetch(`${baseUrl}/api/ops`, {
      method: 'POST',
      headers,
      body: JSON.stringify({ ops: [{ id: 'op-snap-1', seq: 1, entity: 'store', entityId: 'store', kind: 'replace', payload: JSON.stringify(storeSnap), updated: storeSnap.updatedAt }] }),
    });
    assert.equal(ok.status, 200);
    assert.equal((await ok.json()).entries, 1);
  });
});

test('POST /api/data rejects invalid content-type (415), invalid JSON (400), and missing entries array (400)', async () => {
  await withServer({ serverOpts: { token: 'tok' } }, async ({ baseUrl }) => {
    const r415 = await fetch(`${baseUrl}/api/data`, { method: 'POST', headers: { 'x-baki-token': 'tok', 'content-type': 'text/plain' }, body: '{}' });
    assert.equal(r415.status, 415);

    const rBadJson = await fetch(`${baseUrl}/api/data`, { method: 'POST', headers: { 'x-baki-token': 'tok', 'content-type': 'application/json' }, body: '{bad' });
    assert.equal(rBadJson.status, 400);

    const rNoEntries = await fetch(`${baseUrl}/api/data`, { method: 'POST', headers: { 'x-baki-token': 'tok', 'content-type': 'application/json' }, body: JSON.stringify({ data: {} }) });
    assert.equal(rNoEntries.status, 400);
  });
});

test('GET /apk rejects path traversal and non-apk filenames', async () => {
  await withServer({ serverOpts: { token: 'tok' } }, async ({ baseUrl }) => {
    const trav = await fetch(`${baseUrl}/apk/..%2F..%2Fetc%2Fpasswd`);
    assert.equal(trav.status, 403);
    const txt = await fetch(`${baseUrl}/apk/secret.txt`);
    assert.equal(txt.status, 403);
  });
});

test('GET /api/events SSE stream broadcasts change event on POST /api/data', async () => {
  await withServer({ serverOpts: { token: 'tok' } }, async ({ baseUrl }) => {
    const ac = new AbortController();
    const sseRes = await fetch(`${baseUrl}/api/events`, {
      headers: { 'x-baki-token': 'tok' },
      signal: ac.signal,
    });
    assert.equal(sseRes.status, 200);
    const reader = sseRes.body.getReader();
    const decoder = new TextDecoder();

    // Trigger a write while SSE listener is connected
    await fetch(`${baseUrl}/api/data`, {
      method: 'POST',
      headers: { 'x-baki-token': 'tok', 'content-type': 'application/json' },
      body: JSON.stringify({ data: { entries: [{ id: 'sse-e1', date: '2026-12-21', type: 'income', cat: 'grab', amount: 3300, updated: '2026-12-21T12:00:00Z' }] } }),
    });

    let buf = '';
    const deadline = Date.now() + 3000;
    while (Date.now() < deadline && !buf.includes('"entries":1')) {
      const { value, done } = await reader.read();
      if (done) break;
      buf += decoder.decode(value, { stream: true });
    }
    ac.abort();
    assert.ok(buf.includes('"entries":1'), `Expected SSE broadcast with entries:1, got: ${buf}`);
  });
});

test('CORS preflight OPTIONS returns 204 with allowed headers', async () => {
  await withServer({ serverOpts: { token: 'tok' } }, async ({ baseUrl }) => {
    const res = await fetch(`${baseUrl}/api/data`, { method: 'OPTIONS' });
    assert.equal(res.status, 204);
    assert.ok((res.headers.get('access-control-allow-headers') || '').includes('x-baki-token'));
  });
});

test('mergeData merges bills, billPayments, commitments, dayNotes, weekCloses, and odometerReadings by newest updated', () => {
  const base = {
    v: 1,
    entries: [],
    shifts: [],
    bills: [{ id: 'b1', name: 'Old Phone', amount: 5000, category: 'phone', updated: '2026-12-01T00:00:00Z' }],
    billPayments: [{ billId: 'b1', period: '2026-12', amount: 5000, entryId: 'e1', paidOn: '2026-12-02', updated: '2026-12-02T00:00:00Z' }],
    commitments: [{ id: 'c1', name: 'Road tax', amount: 9000, dueDate: '2027-01-10', category: 'car', updated: '2026-12-01T00:00:00Z' }],
    dayNotes: { '2026-12-20': { text: 'Old note', updated: '2026-12-20T08:00:00Z' } },
    weekCloses: { '2026-12-14': { week_start: '2026-12-14', received_cents: 50000, closed_at: '2026-12-20', updated: '2026-12-20T09:00:00Z' } },
    odometerReadings: [{ id: 'o1', date: '2026-12-20', km: 81000, note: 'old', updated: '2026-12-20T08:00:00Z' }],
  };
  const inc = {
    entries: [],
    shifts: [],
    bills: [{ id: 'b1', name: 'New Phone', amount: 6800, category: 'phone', updated: '2026-12-10T00:00:00Z' }],
    billPayments: [{ billId: 'b1', period: '2026-12', amount: 6800, entryId: 'e1', paidOn: '2026-12-02', updated: '2026-12-10T00:00:00Z' }],
    commitments: [{ id: 'c1', name: 'Road tax + ins', amount: 12000, dueDate: '2027-01-10', category: 'car', updated: '2026-12-12T00:00:00Z' }],
    dayNotes: { '2026-12-20': { text: 'Rainy evening', updated: '2026-12-20T18:00:00Z' } },
    weekCloses: { '2026-12-14': { week_start: '2026-12-14', received_cents: 55000, closed_at: '2026-12-21', updated: '2026-12-21T09:00:00Z' } },
    odometerReadings: [{ id: 'o1', date: '2026-12-20', km: 81500, note: 'updated', updated: '2026-12-20T18:00:00Z' }],
  };
  const merged = mergeData(base, inc);
  assert.equal(merged.bills[0].name, 'New Phone');
  assert.equal(merged.billPayments[0].amount, 6800);
  assert.equal(merged.commitments[0].amount, 12000);
  assert.equal(merged.dayNotes['2026-12-20'].text, 'Rainy evening');
  assert.equal(merged.weekCloses['2026-12-14'].received_cents, 55000);
  assert.equal(merged.odometerReadings[0].km, 81500);
});

test('mergeData prevents older incoming entry from overwriting newer server entry and preserves receipt', () => {
  const base = {
    v: 1,
    entries: [{ id: 'e1', date: '2026-12-20', type: 'expense', cat: 'fuel', amount: 5500, receipt: 'data:image/jpeg;base64,AAA', updated: '2026-12-20T12:00:00Z' }],
    shifts: [],
  };
  const stale = mergeData(base, {
    entries: [{ id: 'e1', date: '2026-12-20', type: 'expense', cat: 'fuel', amount: 1000, updated: '2026-12-20T09:00:00Z' }],
  });
  assert.equal(stale.entries[0].amount, 5500);

  const newerNoReceipt = mergeData(base, {
    entries: [{ id: 'e1', date: '2026-12-20', type: 'expense', cat: 'fuel', amount: 5600, updated: '2026-12-20T13:00:00Z' }],
  });
  assert.equal(newerNoReceipt.entries[0].amount, 5600);
  assert.equal(newerNoReceipt.entries[0].receipt, 'data:image/jpeg;base64,AAA');
});

test('mergeData merges category lists and enforces deletedCats tombstones', () => {
  const base = {
    v: 1,
    updatedAt: '2026-12-20T10:00:00Z',
    entries: [],
    shifts: [],
    settings: { cats: { in: [{ id: 'grab', label: 'Grab' }], out: [{ id: 'food', label: 'Food' }, { id: 'old', label: 'Old' }] } },
  };
  const merged = mergeData(
    base,
    {
      updatedAt: '2026-12-21T10:00:00Z',
      entries: [],
      shifts: [],
      settings: { cats: { in: [{ id: 'tip', label: 'Tip' }], out: [{ id: 'parking', label: 'Parking' }] } },
    },
    { deletedCats: ['old'] },
  );
  assert.deepEqual(merged.settings.cats.in.map(c => c.id).sort(), ['grab', 'tip']);
  assert.deepEqual(merged.settings.cats.out.map(c => c.id).sort(), ['food', 'parking']);
});

test('write integrity guard blocks >50% shift drops unless ?force=1', async () => {
  await withServer({ serverOpts: { token: 'tok' } }, async ({ baseUrl }) => {
    const headers = { 'x-baki-token': 'tok', 'content-type': 'application/json' };
    const shifts = Array.from({ length: 10 }, (_, i) => ({
      id: `sh-${i}`,
      date: '2026-12-20',
      start: '08:00',
      hours: 4,
      km: 60,
      gross: 12000,
      updated: '2026-12-20T12:00:00Z',
    }));
    await fetch(`${baseUrl}/api/data`, { method: 'POST', headers, body: JSON.stringify({ data: { entries: [], shifts } }) });
    const dropRes = await fetch(`${baseUrl}/api/data`, {
      method: 'POST',
      headers,
      body: JSON.stringify({ data: { entries: [], shifts: [] }, deletedIds: shifts.slice(0, 8).map(s => s.id) }),
    });
    assert.equal(dropRes.status, 409);
  });
});

test('POST /api/backup/now fails cleanly with 400 when neither passphrase nor token is configured', async () => {
  await withServer({ serverOpts: {} }, async ({ baseUrl }) => {
    const res = await fetch(`${baseUrl}/api/backup/now`, { method: 'POST' });
    assert.equal(res.status, 400);
  });
});

test('GET /dl returns HTML download index referencing latest release APK', async () => {
  await withServer({
    setup: async ({ apkDir }) => {
      const { mkdir } = await import('node:fs/promises');
      await mkdir(apkDir, { recursive: true });
      await writeFile(join(apkDir, 'baki-compose-0.155.0.apk'), 'apk-bytes');
    },
    serverOpts: { token: 'tok' },
  }, async ({ baseUrl }) => {
    const res = await fetch(`${baseUrl}/dl`);
    assert.equal(res.status, 200);
    const html = await res.text();
    assert.ok(html.includes('0.155.0'));
  });
});

test('POST /api/ops rollback on 409 drop guard does not poison acceptedSet on retry', async () => {
  await withServer({ serverOpts: { token: 'tok' } }, async ({ baseUrl }) => {
    const headers = { 'x-baki-token': 'tok', 'content-type': 'application/json' };
    const seedEntries = Array.from({ length: 10 }, (_, i) => ({
      id: `e-seed-${i}`,
      date: '2026-12-20',
      type: 'expense',
      cat: 'food',
      amount: 1000,
      note: 'seed',
      updated: '2026-12-20T10:00:00Z',
    }));
    await fetch(`${baseUrl}/api/data`, {
      method: 'POST',
      headers,
      body: JSON.stringify({ data: { entries: seedEntries, shifts: [] } }),
    });

    const newEntry = {
      id: 'e-retry-survives',
      date: '2026-12-24',
      type: 'income',
      cat: 'earnings',
      amount: 4200,
      note: 'must survive retry',
      updated: '2026-12-24T01:00:00Z',
    };
    // Batch mixes a valid upsert op-good-1 with a store replace that triggers 409 drop guard
    const badBatch = await fetch(`${baseUrl}/api/ops`, {
      method: 'POST',
      headers,
      body: JSON.stringify({
        ops: [
          { id: 'op-good-1', entity: 'entry', entityId: newEntry.id, kind: 'upsert', payload: JSON.stringify(newEntry) },
          { id: 'op-bad-drop', entity: 'store', entityId: 'store', kind: 'replace', payload: JSON.stringify({ entries: [], shifts: [], tomb: { ids: seedEntries.slice(0, 8).map(e => e.id) } }) },
        ],
      }),
    });
    assert.equal(badBatch.status, 409);

    // Retrying op-good-1 alone must still apply and persist e-retry-survives
    const retry = await fetch(`${baseUrl}/api/ops`, {
      method: 'POST',
      headers,
      body: JSON.stringify({
        ops: [
          { id: 'op-good-1', entity: 'entry', entityId: newEntry.id, kind: 'upsert', payload: JSON.stringify(newEntry) },
        ],
      }),
    });
    assert.equal(retry.status, 200);
    const after = await (await fetch(`${baseUrl}/api/data`, { headers })).json();
    assert.ok(after.data.entries.some(e => e.id === 'e-retry-survives' && e.amount === 4200));
  });
});

test('concurrent POST /api/ops batches serialize cleanly without losing either batch', async () => {
  await withServer({ serverOpts: { token: 'tok' } }, async ({ baseUrl }) => {
    const headers = { 'x-baki-token': 'tok', 'content-type': 'application/json' };
    const mk = (id, amount) => ({
      id,
      date: '2026-12-24',
      type: 'expense',
      cat: 'fuel',
      amount,
      note: id,
      updated: '2026-12-24T01:00:00Z',
    });
    const [r1, r2] = await Promise.all([
      fetch(`${baseUrl}/api/ops`, {
        method: 'POST',
        headers,
        body: JSON.stringify({ ops: [{ id: 'op-c1', entity: 'entry', entityId: 'e-c1', kind: 'upsert', payload: JSON.stringify(mk('e-c1', 2100)) }] }),
      }),
      fetch(`${baseUrl}/api/ops`, {
        method: 'POST',
        headers,
        body: JSON.stringify({ ops: [{ id: 'op-c2', entity: 'entry', entityId: 'e-c2', kind: 'upsert', payload: JSON.stringify(mk('e-c2', 3200)) }] }),
      }),
    ]);
    assert.equal(r1.status, 200);
    assert.equal(r2.status, 200);
    const after = await (await fetch(`${baseUrl}/api/data`, { headers })).json();
    const ids = new Set(after.data.entries.map(e => e.id));
    assert.ok(ids.has('e-c1') && ids.has('e-c2'), `Expected both concurrent ops persisted, got: ${[...ids]}`);
  });
});
