#!/usr/bin/env node
import zlib from 'node:zlib';
import crypto from 'node:crypto';
import http from 'node:http';
import dgram from 'node:dgram';
import https from 'node:https';
import { readFile, writeFile, rename, mkdir, readdir, unlink, stat, copyFile } from 'node:fs/promises';
import { existsSync } from 'node:fs';
import { networkInterfaces, hostname, homedir } from 'node:os';
import { basename, dirname, extname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { encryptBackup } from './backup-crypto.mjs';

const MODULE_DIR = resolve(fileURLToPath(new URL('.', import.meta.url)));

const TOMB_MAX = 600;
const OPS_MAX = 50_000;
const KEEP_BACKUPS = 30;
const KEEP_ENCRYPTED_BACKUPS = 30;
const MAX_BODY = 8 * 1024 * 1024;
const BEACON_PORT = 43871;
const PROBE_PORT = 43872;
const BACKUP_CHECK_MS = 6 * 60 * 60 * 1000;

export function emptyData() {
  return {
    v: 1,
    updatedAt: '',
    entries: [],
    shifts: [],
    statements: {},
    settings: {
      name: '',
      cats: { in: [], out: [] },
      profit: {},
      budgets: {},
      gpsCorrection: 1,
      dailyFoodCapCents: null,
      nextServiceKm: null,
      nextServiceOn: null,
      envelopeCarry: false,
      reserveTargets: {},
      serviceOdoBase: null,
      serviceOdoBaseOn: null,
      setAsidePercent: 0,
      goals: [],
      reserveBaseOn: null,
      cashOffsetCents: 0,
      cashAnchoredOn: null,
      coverAnchorMs: null,
      dailyNetTargetCents: null,
      vehicleTrackers: [],
      reservedFunds: [],
      deductReservesFromSafeToSpend: false,
    },
    tomb: { ids: [], cats: [] },
    dayNotes: {},
    dayCloses: {},
    weekCloses: {},
    statementMarks: {},
    envelopeMoves: {},
    reserveTxns: [],
    odometerReadings: [],
    bills: [],
    billPayments: [],
    commitments: [],
  };
}

function cleanShift(s) {
  if (!s || typeof s !== 'object') return null;
  if (typeof s.date !== 'string' || !/^\d{4}-\d{2}-\d{2}$/.test(s.date)) return null;
  if (!Number.isFinite(Number(s.gross)) || Number(s.gross) < 0) return null;
  return {
    id: String(s.id || `shift-${Math.random().toString(36).slice(2)}`),
    date: s.date,
    start: typeof s.start === 'string' && /^\d{2}:\d{2}$/.test(s.start) ? s.start : '',
    hours: Math.min(24, Math.max(0, Number(s.hours) || 0)),
    breakMinutes: Math.min(24 * 60, Math.max(0, Math.round(Number(s.breakMinutes) || 0))),
    odoStart: s.odoStart == null || s.odoStart === '' ? null : Math.max(0, Number(s.odoStart) || 0),
    odoEnd: s.odoEnd == null || s.odoEnd === '' ? null : Math.max(0, Number(s.odoEnd) || 0),
    km: Math.max(0, Number(s.km) || 0),
    gross: Math.round(Number(s.gross)),
    incentive: Math.max(0, Math.round(Number(s.incentive) || 0)),
    extra: Math.max(0, Math.round(Number(s.extra) || 0)),
    ...(s.reimbursedTolls === true ? { reimbursedTolls: true } : {}),
    kmPerLitre: Number(s.kmPerLitre) > 0 ? Number(s.kmPerLitre) : null,
    grabFee: s.grabFee == null ? null : Math.max(0, Math.round(Number(s.grabFee) || 0)),
    note: String(s.note || '').slice(0, 200),
    ...(Array.isArray(s.payouts) && s.payouts.length ? {
      payouts: s.payouts
        .filter(p => p && Number.isFinite(Number(p.c)) && Number.isFinite(Number(p.at)))
        .slice(0, 200)
        .map(p => ({
          c: Math.round(Number(p.c)),
          at: Number(p.at),
          ...(typeof p.source === 'string' && p.source ? { source: p.source.slice(0, 80) } : {}),
        })),
    } : {}),
    ...(s.sample ? { sample: true } : {}),
    updated: String(s.updated || new Date().toISOString()),
  };
}

function cleanProfit(p) {
  const out = {};
  if (!p || typeof p !== 'object') return out;
  for (const [k, v] of Object.entries(p)) {
    const n = Number(v);
    if (Number.isFinite(n) && n >= 0) out[String(k).slice(0, 40)] = n;
  }
  return out;
}

function cleanDayNotes(raw) {
  const out = {};
  if (!raw || typeof raw !== 'object' || Array.isArray(raw)) return out;
  for (const [date, note] of Object.entries(raw)) {
    if (!/^\d{4}-\d{2}-\d{2}$/.test(date) || !note || typeof note !== 'object') continue;
    if (typeof note.text !== 'string') continue;
    out[date] = { text: note.text.slice(0, 500), updated: String(note.updated || new Date().toISOString()) };
  }
  return out;
}

function cleanDayCloses(raw) {
  const out = {};
  if (!raw || typeof raw !== 'object' || Array.isArray(raw)) return out;
  for (const [date, close] of Object.entries(raw)) {
    if (!/^\d{4}-\d{2}-\d{2}$/.test(date) || !close || typeof close !== 'object') continue;
    out[date] = { closed: close.closed !== false, updated: String(close.updated || new Date().toISOString()) };
  }
  return out;
}

function cleanWeekCloses(raw) {
  const out = {};
  if (!raw || typeof raw !== 'object' || Array.isArray(raw)) return out;
  for (const [week, close] of Object.entries(raw)) {
    if (!/^\d{4}-\d{2}-\d{2}$/.test(week) || !close || typeof close !== 'object') continue;
    out[week] = {
      week_start: week,
      received_cents: Math.max(0, Math.round(Number(close.received_cents) || 0)),
      closed_at: typeof close.closed_at === 'string' ? close.closed_at : '',
      updated: String(close.updated || new Date().toISOString()),
      note: typeof close.note === 'string' ? close.note.slice(0, 300) : '',
    };
  }
  return out;
}

function cleanBudgets(raw) {
  const out = {};
  if (!raw || typeof raw !== 'object' || Array.isArray(raw)) return out;
  for (const [cat, value] of Object.entries(raw)) {
    const n = Number(value);
    if (n > 0) out[String(cat).slice(0, 40)] = n;
  }
  return out;
}

function cleanTargets(raw) {
  const out = {};
  if (!raw || typeof raw !== 'object' || Array.isArray(raw)) return out;
  for (const fund of ['fuel', 'wear']) {
    const n = Number(raw[fund]);
    if (Number.isFinite(n) && n > 0) out[fund] = n;
  }
  return out;
}

function cleanGoals(raw) {
  if (!Array.isArray(raw)) return [];
  const out = [];
  for (const g of raw) {
    if (!g || typeof g !== 'object') continue;
    const id = String(g.id || '').trim().slice(0, 64);
    const name = String(g.name || '').trim().slice(0, 64);
    const targetCents = Math.round(Number(g.targetCents));
    if (!id || !name || !Number.isFinite(targetCents) || targetCents <= 0) continue;
    const savedRaw = Math.round(Number(g.savedCents ?? 0));
    const perShiftRaw = Math.round(Number(g.perShiftCents ?? 3000));
    out.push({
      id,
      name,
      targetCents,
      savedCents: Number.isFinite(savedRaw) && savedRaw >= 0 ? Math.min(savedRaw, targetCents) : 0,
      perShiftCents: Number.isFinite(perShiftRaw) && perShiftRaw >= 0 ? perShiftRaw : 0,
    });
    if (out.length >= 30) break;
  }
  return out;
}

function cleanVehicleTrackers(raw) {
  if (!Array.isArray(raw)) return [];
  const out = [];
  for (const t of raw) {
    if (!t || typeof t !== 'object') continue;
    const id = String(t.id || '').trim().slice(0, 64);
    const name = String(t.name || '').trim().slice(0, 64);
    const kind = t.kind === 'date' ? 'date' : t.kind === 'km' ? 'km' : null;
    if (!id || !name || !kind) continue;
    const targetKm = Number.isFinite(Number(t.targetKm)) && Number(t.targetKm) > 0 ? Math.round(Number(t.targetKm)) : null;
    const intervalKm = Number.isFinite(Number(t.intervalKm)) && Number(t.intervalKm) > 0 ? Math.round(Number(t.intervalKm)) : null;
    const targetDate = typeof t.targetDate === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(t.targetDate) ? t.targetDate : null;
    const intervalMonths = Number.isFinite(Number(t.intervalMonths)) && Number(t.intervalMonths) > 0 ? Math.round(Number(t.intervalMonths)) : null;
    out.push({
      id,
      name,
      kind,
      ...(targetKm != null ? { targetKm } : {}),
      ...(intervalKm != null ? { intervalKm } : {}),
      ...(targetDate != null ? { targetDate } : {}),
      ...(intervalMonths != null ? { intervalMonths } : {}),
      updated: typeof t.updated === 'string' ? t.updated : '',
    });
    if (out.length >= 40) break;
  }
  return out;
}

function cleanEnvelopeMoves(raw) {
  const out = {};
  if (!raw || typeof raw !== 'object' || Array.isArray(raw)) return out;
  for (const [month, moves] of Object.entries(raw)) {
    if (!/^\d{4}-\d{2}$/.test(month) || !moves || typeof moves !== 'object') continue;
    const clean = {};
    for (const [cat, value] of Object.entries(moves)) {
      const n = Number(value);
      if (Number.isFinite(n) && n !== 0) clean[String(cat).slice(0, 40)] = n;
    }
    if (Object.keys(clean).length) out[month] = clean;
  }
  return out;
}

function cleanOdometerReadings(raw) {
  if (!Array.isArray(raw)) return [];
  return raw
    .filter(r => r && typeof r.id === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(String(r.date || '')) && Number.isFinite(Number(r.km)) && Number(r.km) > 0)
    .slice(0, 5000)
    .map(r => ({
      id: r.id.slice(0, 80),
      date: r.date,
      km: Math.round(Number(r.km)),
      note: typeof r.note === 'string' ? r.note.slice(0, 80) : '',
      updated: String(r.updated || new Date().toISOString()),
    }));
}

function cleanReservedFunds(raw) {
  if (!Array.isArray(raw)) return [];
  const validModes = new Set(['auto_km', 'monthly_cap', 'sinking']);
  const out = [];
  for (const f of raw) {
    if (!f || typeof f !== 'object') continue;
    const id = String(f.id || '').trim().slice(0, 64);
    const name = String(f.name || '').trim().slice(0, 64);
    const mode = validModes.has(f.mode) ? f.mode : null;
    if (!id || !/^[a-zA-Z0-9_-]{1,64}$/.test(id) || !name || !mode) continue;
    const linkedCats = Array.isArray(f.linkedCats)
      ? [...new Set(f.linkedCats.map(c => String(c || '').trim().slice(0, 40)).filter(Boolean))].slice(0, 12)
      : [];
    const targetRaw = Math.round(Number(f.targetCents ?? 0));
    out.push({
      id,
      name,
      mode,
      linkedCats,
      targetCents: Number.isFinite(targetRaw) && targetRaw >= 0 ? targetRaw : 0,
      carryOver: f.carryOver !== false,
      active: f.active !== false,
      updated: typeof f.updated === 'string' ? f.updated : '',
    });
    if (out.length >= 50) break;
  }
  return out;
}

function mergeReservedFunds(baseList, incList, deletedIds) {
  const byId = new Map();
  for (const f of cleanReservedFunds(baseList)) {
    if (!deletedIds.has(f.id)) byId.set(f.id, f);
  }
  for (const f of cleanReservedFunds(incList)) {
    if (deletedIds.has(f.id)) continue;
    const cur = byId.get(f.id);
    if (!cur || String(f.updated || '') >= String(cur.updated || '')) byId.set(f.id, f);
  }
  return [...byId.values()];
}

function cleanReserveTxns(raw) {
  if (!Array.isArray(raw)) return [];
  return raw
    .filter(tx => tx && typeof tx.id === 'string' && typeof tx.fund === 'string' && /^[a-zA-Z0-9_-]{1,64}$/.test(tx.fund) && Number.isFinite(Number(tx.amount)) && Number(tx.amount) !== 0)
    .slice(0, 5000)
    .map(tx => ({
      id: tx.id.slice(0, 80),
      fund: tx.fund,
      amount: Math.round(Number(tx.amount)),
      date: typeof tx.date === 'string' ? tx.date : '',
      note: typeof tx.note === 'string' ? tx.note.slice(0, 120) : '',
      updated: String(tx.updated || new Date().toISOString()),
    }));
}

function cleanStatementMarks(raw) {
  const out = {};
  if (!raw || typeof raw !== 'object' || Array.isArray(raw)) return out;
  for (const [week, mark] of Object.entries(raw)) {
    if (!/^\d{4}-\d{2}-\d{2}$/.test(week) || !mark || typeof mark !== 'object') continue;
    out[week] = { reconciled: mark.reconciled !== false, updated: String(mark.updated || new Date().toISOString()) };
  }
  return out;
}

function cleanTomb(t) {
  const raw = t && typeof t === 'object' ? t : {};
  const rawIdAt = raw.idAt && typeof raw.idAt === 'object' && !Array.isArray(raw.idAt) ? raw.idAt : {};
  const uniqueIds = [...new Set((Array.isArray(raw.ids) ? raw.ids : []).map(String))];
  const idAt = {};
  for (const id of uniqueIds) {
    if (typeof rawIdAt[id] === 'string' && rawIdAt[id]) idAt[id] = rawIdAt[id].slice(0, 40);
  }
  const hasTimestamps = Object.keys(idAt).length > 0;
  const trimmedIds = hasTimestamps && uniqueIds.length > TOMB_MAX
    ? uniqueIds
        .map((id, idx) => ({ id, ts: idAt[id] || '', idx }))
        .sort((a, b) => (a.ts === b.ts ? a.idx - b.idx : (a.ts < b.ts ? -1 : 1)))
        .slice(-TOMB_MAX)
        .map(x => x.id)
    : uniqueIds.slice(-TOMB_MAX);
  const keptIdAt = {};
  for (const id of trimmedIds) {
    if (idAt[id]) keptIdAt[id] = idAt[id];
  }
  return {
    ids: trimmedIds,
    cats: [...new Set((Array.isArray(raw.cats) ? raw.cats : []).map(String))].slice(-100),
    ...(Object.keys(keptIdAt).length ? { idAt: keptIdAt } : {}),
  };
}

function cleanFieldUpdated(raw) {
  const out = {};
  if (!raw || typeof raw !== 'object' || Array.isArray(raw)) return out;
  for (const [k, v] of Object.entries(raw)) {
    if (typeof v === 'string' && v.trim()) out[String(k).slice(0, 48)] = v.trim().slice(0, 40);
  }
  return out;
}

function cleanStatements(raw) {
  const out = {};
  if (!raw || typeof raw !== 'object') return out;
  for (const [week, st] of Object.entries(raw)) {
    if (!/^\d{4}-\d{2}-\d{2}$/.test(week) || !st || typeof st !== 'object') continue;
    const num = (v) => (typeof v === 'number' && Number.isFinite(v) ? v : 0);
    out[week] = {
      week_start: week,
      range_text: typeof st.range_text === 'string' ? st.range_text.slice(0, 80) : '',
      income: num(st.income),
      deductions: num(st.deductions),
      weekly: num(st.weekly),
      transport_net: num(st.transport_net),
      delivery_net: num(st.delivery_net),
      pickup_fares: num(st.pickup_fares),
      trip_fares: num(st.trip_fares),
      other_income: num(st.other_income),
      other_payments: num(st.other_payments),
      incentives: num(st.incentives),
      tips: num(st.tips),
      net_gsf: num(st.net_gsf),
      net_gsf_rate: num(st.net_gsf_rate),
      delivery_incentive: num(st.delivery_incentive),
      insurance_count: Number.isFinite(Number(st.insurance_count)) ? Number(st.insurance_count) : null,
      consistent: !!st.consistent,
      imported_at: typeof st.imported_at === 'string' ? st.imported_at : '',
    };
  }
  return out;
}

function cleanBill(b) {
  if (!b || typeof b !== 'object') return null;
  if (typeof b.id !== 'string' || !b.id) return null;
  if (typeof b.name !== 'string' || !b.name.trim()) return null;
  if (!Number.isFinite(Number(b.amount)) || Number(b.amount) < 0) return null;
  const cadence = b.cadence === 'annual' ? 'annual' : 'monthly';
  const anchor = Number(b.anchorMonth);
  return {
    id: b.id.slice(0, 80),
    name: b.name.slice(0, 60),
    amount: Math.round(Number(b.amount)),
    cadence,
    category: typeof b.category === 'string' ? b.category.slice(0, 40) : 'other',
    business: b.business === true,
    optional: b.optional === true,
    anchorMonth: Number.isInteger(anchor) && anchor >= 1 && anchor <= 12 ? anchor : null,
    dueDay: Number.isInteger(Number(b.dueDay)) && Number(b.dueDay) >= 1 && Number(b.dueDay) <= 31 ? Number(b.dueDay) : null,
    updated: typeof b.updated === 'string' ? b.updated : '',
    active: b.active !== false,
  };
}

function cleanBillPayment(p) {
  if (!p || typeof p !== 'object') return null;
  if (typeof p.billId !== 'string' || !p.billId) return null;
  if (typeof p.period !== 'string' || !/^\d{4}(-\d{2})?$/.test(p.period)) return null;
  if (typeof p.entryId !== 'string' || !p.entryId) return null;
  return {
    billId: p.billId.slice(0, 80),
    period: p.period,
    amount: Math.max(0, Math.round(Number(p.amount) || 0)),
    entryId: p.entryId.slice(0, 80),
    paidAt: typeof p.paidAt === 'string' ? p.paidAt : '',
    updated: typeof p.updated === 'string' ? p.updated : '',
    active: p.active !== false,
  };
}

function cleanCommitment(c) {
  if (!c || typeof c !== 'object') return null;
  if (typeof c.id !== 'string' || !c.id) return null;
  if (typeof c.name !== 'string' || !c.name.trim()) return null;
  if (!Number.isFinite(Number(c.amount)) || Number(c.amount) <= 0) return null;
  if (typeof c.dueDate !== 'string' || !/^\d{4}-\d{2}-\d{2}$/.test(c.dueDate)) return null;
  return {
    id: c.id.slice(0, 80),
    name: c.name.trim().slice(0, 80),
    amount: Math.round(Number(c.amount)),
    dueDate: c.dueDate,
    category: typeof c.category === 'string' ? c.category.slice(0, 40) : 'other',
    note: typeof c.note === 'string' ? c.note.slice(0, 200) : '',
    updated: typeof c.updated === 'string' ? c.updated : '',
    paidAt: typeof c.paidAt === 'string' ? c.paidAt : '',
    entryId: typeof c.entryId === 'string' ? c.entryId : '',
    active: c.active !== false,
  };
}

function cleanCoverAnchor(val) {
  const n = Number(val);
  return Number.isFinite(n) && n > 0 ? Math.round(n) : null;
}

export function mergeData(current, incoming, tombstones = {}) {
  const base = current && Array.isArray(current.entries) ? current : emptyData();
  const stored = cleanTomb(base.tomb);
  const incomingTomb = cleanTomb(incoming.tomb);
  const undeleteIds = new Set(tombstones.undeleteIds || []);
  const nowIso = new Date().toISOString();
  // Put incoming IDs before existing server IDs so an older client's stale tombstones cannot
  // evict the server's newest deletions when capped to TOMB_MAX, and track per-id deletion
  // timestamps so eviction deterministically drops the oldest tombstones first.
  const allDeletedList = [...(tombstones.deletedIds || []), ...incomingTomb.ids, ...stored.ids]
    .map(String)
    .filter(id => !undeleteIds.has(id));
  const deletedIds = new Set(allDeletedList);
  const idAt = { ...(stored.idAt || {}) };
  for (const [id, ts] of Object.entries(incomingTomb.idAt || {})) {
    if (!undeleteIds.has(id) && (!idAt[id] || ts > idAt[id])) idAt[id] = ts;
  }
  for (const id of (tombstones.deletedIds || []).map(String)) {
    if (!undeleteIds.has(id) && !idAt[id]) idAt[id] = nowIso;
  }
  for (const id of undeleteIds) delete idAt[id];
  const deletedCats = new Set([...(tombstones.deletedCats || []), ...incomingTomb.cats, ...stored.cats]);

  const byId = new Map();
  for (const e of base.entries) if (!deletedIds.has(e.id)) byId.set(e.id, e);
  for (const e of incoming.entries || []) {
    if (deletedIds.has(e.id)) continue;
    const cur = byId.get(e.id);
    if (!cur || String(e.updated || '') >= String(cur.updated || '')) {
      const merged = { ...cur, ...e };
      if (Object.prototype.hasOwnProperty.call(e, 'odo') && e.odo === null) delete merged.odo;
      if (e.receipt === undefined && cur && typeof cur.receipt === 'string') merged.receipt = cur.receipt;
      byId.set(e.id, merged);
    }
  }

  const mergeCats = (a = [], b = []) => {
    const m = new Map();
    for (const c of a) if (c && c.id) m.set(c.id, c);
    for (const c of b) if (c && c.id) m.set(c.id, c);
    return [...m.values()].filter(c => !deletedCats.has(c.id));
  };

  const shiftById = new Map();
  for (const x of base.shifts || []) if (!deletedIds.has(x.id)) shiftById.set(x.id, x);
  for (const x of incoming.shifts || []) {
    if (deletedIds.has(x.id)) continue;
    const cur = shiftById.get(x.id);
    if (!cur || String(x.updated || '') >= String(cur.updated || '')) shiftById.set(x.id, x);
  }

  const statements = cleanStatements(incoming.statements || {});
  for (const [week, st] of Object.entries(cleanStatements(base.statements || {}))) {
    const cur = statements[week];
    if (!cur || (st.imported_at || '') > (cur.imported_at || '')) statements[week] = st;
  }

  const billById = new Map();
  for (const b of (base.bills || [])) { const c = cleanBill(b); if (c) billById.set(c.id, c); }
  for (const b of (incoming.bills || [])) {
    const c = cleanBill(b);
    if (!c) continue;
    const cur = billById.get(c.id);
    if (!cur || c.updated >= cur.updated) billById.set(c.id, c);
  }

  const paymentByKey = new Map();
  const putPayment = (p) => {
    const c = cleanBillPayment(p);
    if (!c) return;
    const key = c.billId + '|' + c.period;
    const cur = paymentByKey.get(key);
    if (!cur || c.updated >= cur.updated) paymentByKey.set(key, c);
  };
  for (const p of (base.billPayments || [])) putPayment(p);
  for (const p of (incoming.billPayments || [])) putPayment(p);

  const dayNotes = { ...cleanDayNotes(base.dayNotes) };
  for (const [date, note] of Object.entries(cleanDayNotes(incoming.dayNotes))) {
    const cur = dayNotes[date];
    if (!cur || note.updated >= cur.updated) dayNotes[date] = note;
  }

  const dayCloses = { ...cleanDayCloses(base.dayCloses) };
  for (const [date, close] of Object.entries(cleanDayCloses(incoming.dayCloses))) {
    const cur = dayCloses[date];
    if (!cur || close.updated >= cur.updated) dayCloses[date] = close;
  }

  const weekCloses = { ...cleanWeekCloses(base.weekCloses) };
  for (const [week, close] of Object.entries(cleanWeekCloses(incoming.weekCloses))) {
    const cur = weekCloses[week];
    if (!cur || close.updated >= cur.updated) weekCloses[week] = close;
  }

  const statementMarks = { ...cleanStatementMarks(base.statementMarks) };
  for (const [week, mark] of Object.entries(cleanStatementMarks(incoming.statementMarks))) {
    const cur = statementMarks[week];
    if (!cur || mark.updated >= cur.updated) statementMarks[week] = mark;
  }

  const envelopeMoves = { ...cleanEnvelopeMoves(base.envelopeMoves) };
  for (const [month, moves] of Object.entries(cleanEnvelopeMoves(incoming.envelopeMoves))) {
    envelopeMoves[month] = { ...(envelopeMoves[month] || {}), ...moves };
  }

  const txnById = new Map();
  for (const tx of cleanReserveTxns(base.reserveTxns)) {
    if (!deletedIds.has(tx.id)) txnById.set(tx.id, tx);
  }
  for (const tx of cleanReserveTxns(incoming.reserveTxns)) {
    if (deletedIds.has(tx.id)) continue;
    const cur = txnById.get(tx.id);
    if (!cur || tx.updated >= cur.updated) txnById.set(tx.id, tx);
  }

  const commitmentById = new Map();
  for (const c of (base.commitments || [])) { const clean = cleanCommitment(c); if (clean) commitmentById.set(clean.id, clean); }
  for (const c of (incoming.commitments || [])) {
    const clean = cleanCommitment(c);
    if (!clean) continue;
    const cur = commitmentById.get(clean.id);
    if (!cur || clean.updated >= cur.updated) commitmentById.set(clean.id, clean);
  }

  const readingById = new Map();
  for (const r of cleanOdometerReadings(base.odometerReadings)) readingById.set(r.id, r);
  for (const r of cleanOdometerReadings(incoming.odometerReadings)) {
    const cur = readingById.get(r.id);
    if (!cur || r.updated >= cur.updated) readingById.set(r.id, r);
  }

  const incSettings = incoming.settings || {};
  const baseSettings = base.settings || {};
  const has = (k) => Object.prototype.hasOwnProperty.call(incSettings, k);
  const incNewer = !base.updatedAt || !incoming.updatedAt || String(incoming.updatedAt) >= String(base.updatedAt);
  const baseFieldTs = cleanFieldUpdated(baseSettings.fieldUpdated);
  const incFieldTs = cleanFieldUpdated(incSettings.fieldUpdated);
  const mergedFieldUpdated = { ...baseFieldTs };
  for (const [k, ts] of Object.entries(incFieldTs)) {
    if (!mergedFieldUpdated[k] || ts >= mergedFieldUpdated[k]) mergedFieldUpdated[k] = ts;
  }
  const hasBaseFieldMap = Object.keys(baseFieldTs).length > 0;
  const hasIncFieldMap = Object.keys(incFieldTs).length > 0;
  const pickIncField = (k, fallbackUseInc) => {
    if (!has(k)) return false;
    const tsInc = incFieldTs[k] || "";
    const tsBase = baseFieldTs[k] || "";
    if (tsInc && tsBase) return tsInc >= tsBase;
    if (tsInc) return hasBaseFieldMap || !base.updatedAt || tsInc >= String(base.updatedAt);
    if (tsBase) return !hasIncFieldMap && !!incoming.updatedAt && String(incoming.updatedAt) > tsBase;
    return fallbackUseInc;
  };
  const optPosInt = (v) => (Number.isFinite(Number(v)) && Number(v) > 0 ? Math.round(Number(v)) : null);
  const optIsoDate = (v) => (typeof v === "string" && /^\d{4}-\d{2}-\d{2}$/.test(v) ? v : null);
  const mergedSettings = {
    name: pickIncField("name", incNewer && Boolean(incSettings.name))
      ? String(incSettings.name || "")
      : String(baseSettings.name || ""),
    cats: {
      in: incNewer ? mergeCats(baseSettings.cats?.in, incSettings.cats?.in) : mergeCats(incSettings.cats?.in, baseSettings.cats?.in),
      out: incNewer ? mergeCats(baseSettings.cats?.out, incSettings.cats?.out) : mergeCats(incSettings.cats?.out, baseSettings.cats?.out),
    },
    profit: pickIncField("profit", incNewer)
      ? { ...cleanProfit(baseSettings.profit), ...cleanProfit(incSettings.profit) }
      : cleanProfit(baseSettings.profit),
    budgets: pickIncField("budgets", incNewer) ? cleanBudgets(incSettings.budgets) : cleanBudgets(baseSettings.budgets),
    gpsCorrection: pickIncField("gpsCorrection", incNewer) && Number.isFinite(Number(incSettings.gpsCorrection)) && Number(incSettings.gpsCorrection) > 0
      ? Number(incSettings.gpsCorrection)
      : (Number.isFinite(Number(baseSettings.gpsCorrection)) && Number(baseSettings.gpsCorrection) > 0 ? Number(baseSettings.gpsCorrection) : 1),
    dailyFoodCapCents: pickIncField("dailyFoodCapCents", incNewer) ? optPosInt(incSettings.dailyFoodCapCents) : optPosInt(baseSettings.dailyFoodCapCents),
    nextServiceKm: pickIncField("nextServiceKm", incNewer) ? optPosInt(incSettings.nextServiceKm) : optPosInt(baseSettings.nextServiceKm),
    nextServiceOn: pickIncField("nextServiceOn", incNewer) ? optIsoDate(incSettings.nextServiceOn) : optIsoDate(baseSettings.nextServiceOn),
    envelopeCarry: pickIncField("envelopeCarry", incNewer) ? incSettings.envelopeCarry === true : baseSettings.envelopeCarry === true,
    reserveTargets: pickIncField("reserveTargets", incNewer) ? cleanTargets(incSettings.reserveTargets) : cleanTargets(baseSettings.reserveTargets),
    serviceOdoBase: pickIncField("serviceOdoBase", incNewer) ? optPosInt(incSettings.serviceOdoBase) : optPosInt(baseSettings.serviceOdoBase),
    serviceOdoBaseOn: pickIncField("serviceOdoBaseOn", incNewer) ? optIsoDate(incSettings.serviceOdoBaseOn) : optIsoDate(baseSettings.serviceOdoBaseOn),
    setAsidePercent: pickIncField("setAsidePercent", incNewer)
      ? (Number.isFinite(Number(incSettings.setAsidePercent)) ? Math.max(0, Math.min(100, Math.round(Number(incSettings.setAsidePercent)))) : 0)
      : (Number.isFinite(Number(baseSettings.setAsidePercent)) ? Math.max(0, Math.min(100, Math.round(Number(baseSettings.setAsidePercent)))) : 0),
    goals: pickIncField("goals", incNewer) ? cleanGoals(incSettings.goals) : cleanGoals(baseSettings.goals),
    reserveBaseOn: pickIncField("reserveBaseOn", incNewer) ? optIsoDate(incSettings.reserveBaseOn) : optIsoDate(baseSettings.reserveBaseOn),
    cashOffsetCents: pickIncField("cashOffsetCents", incNewer)
      ? (Number.isFinite(Number(incSettings.cashOffsetCents)) ? Math.round(Number(incSettings.cashOffsetCents)) : 0)
      : (Number.isFinite(Number(baseSettings.cashOffsetCents)) ? Math.round(Number(baseSettings.cashOffsetCents)) : 0),
    cashAnchoredOn: pickIncField("cashAnchoredOn", incNewer) ? optIsoDate(incSettings.cashAnchoredOn) : optIsoDate(baseSettings.cashAnchoredOn),
    coverAnchorMs: pickIncField("coverAnchorMs", incNewer) ? cleanCoverAnchor(incSettings.coverAnchorMs) : cleanCoverAnchor(baseSettings.coverAnchorMs),
    dailyNetTargetCents: pickIncField("dailyNetTargetCents", incNewer) ? optPosInt(incSettings.dailyNetTargetCents) : optPosInt(baseSettings.dailyNetTargetCents),
    vehicleTrackers: pickIncField("vehicleTrackers", incNewer) ? cleanVehicleTrackers(incSettings.vehicleTrackers) : cleanVehicleTrackers(baseSettings.vehicleTrackers),
    reservedFunds: mergeReservedFunds(baseSettings.reservedFunds, incSettings.reservedFunds, deletedIds),
    deductReservesFromSafeToSpend: pickIncField("deductReservesFromSafeToSpend", incNewer)
      ? incSettings.deductReservesFromSafeToSpend === true
      : baseSettings.deductReservesFromSafeToSpend === true,
    ...(Object.keys(mergedFieldUpdated).length ? { fieldUpdated: mergedFieldUpdated } : {}),
  };

  const baseUp = String(base.updatedAt || '');
  const incUp = String(incoming.updatedAt || '');
  const mergedUpdatedAt = (baseUp >= incUp ? baseUp : incUp) || new Date().toISOString();

  return {
    v: 1,
    updatedAt: mergedUpdatedAt,
    entries: [...byId.values()],
    odometerReadings: [...readingById.values()],
    bills: [...billById.values()],
    billPayments: [...paymentByKey.values()],
    shifts: [...shiftById.values()],
    statements,
    dayNotes,
    dayCloses,
    weekCloses,
    statementMarks,
    envelopeMoves,
    reserveTxns: [...txnById.values()],
    commitments: [...commitmentById.values()],
    settings: mergedSettings,
    tomb: cleanTomb({
      ids: [...deletedIds],
      cats: [...deletedCats],
      idAt,
    }),
  };
}

/** Parse semver tuple from filenames like baki-compose-0.137.0.apk. */
export function parseApkSemver(name) {
  const m = String(name || '').match(/(\d+)\.(\d+)\.(\d+)/);
  if (!m) return null;
  return { version: `${m[1]}.${m[2]}.${m[3]}`, parts: [Number(m[1]), Number(m[2]), Number(m[3])] };
}

export function compareSemver(a, b) {
  if (!a && !b) return 0;
  if (!a) return -1;
  if (!b) return 1;
  for (let i = 0; i < 3; i++) {
    if (a.parts[i] !== b.parts[i]) return a.parts[i] - b.parts[i];
  }
  return 0;
}

function isReleaseApk(name) {
  const lower = String(name || '').toLowerCase();
  return lower.endsWith('.apk') && !lower.includes('debug') && !lower.includes('smoke') && !lower.includes('unsigned');
}

function encodeRouteFilename(shiftId) {
  return Buffer.from(String(shiftId), 'utf8').toString('base64url') + '.json';
}

function sanitizeDeviceName(raw, fallbackIp) {
  const cleaned = String(raw || '').replace(/[\r\n\t]+/g, ' ').trim().slice(0, 48);
  if (cleaned) return cleaned;
  return fallbackIp ? `Client (${fallbackIp})` : 'Unknown client';
}

function normalizeRemoteIp(raw) {
  return String(raw || '').replace(/^::ffff:/, '') || 'local';
}

function parseUpdatedAfterMs(raw) {
  if (!raw) return 0;
  const trimmed = String(raw).trim();
  if (/^\d+$/.test(trimmed)) return Number(trimmed) || 0;
  const parsed = Date.parse(trimmed);
  return Number.isFinite(parsed) ? parsed : 0;
}

function readBody(req) {
  return new Promise((resolve_, reject) => {
    let size = 0;
    const chunks = [];
    req.on('data', chunk => {
      size += chunk.length;
      if (size > MAX_BODY) { reject(new Error('body too large')); req.destroy(); return; }
      chunks.push(chunk);
    });
    req.on('end', () => resolve_(Buffer.concat(chunks).toString('utf8')));
    req.on('error', reject);
  });
}

function json(req, res, code, obj, extraHeaders = {}) {
  const raw = JSON.stringify(obj);
  const acceptsGzip = String(req?.headers?.['accept-encoding'] || '').includes('gzip');
  const body = acceptsGzip && raw.length > 1024 ? zlib.gzipSync(raw) : Buffer.from(raw);
  const headers = {
    'content-type': 'application/json; charset=utf-8',
    'cache-control': 'no-store',
    'content-length': body.length,
    vary: 'accept-encoding',
    ...extraHeaders,
  };
  if (acceptsGzip && raw.length > 1024) headers['content-encoding'] = 'gzip';
  res.writeHead(code, headers);
  res.end(body);
}

function lanAddresses() {
  const out = [];
  for (const [name, list] of Object.entries(networkInterfaces())) {
    for (const net of list || []) {
      if (net.family === 'IPv4' && !net.internal) out.push({ name, ip: net.address, mask: net.netmask });
    }
  }
  return out;
}

function broadcastOf(ip, mask) {
  const toInt = (a) => a.split('.').reduce((n, o) => (n << 8) + Number(o), 0) >>> 0;
  const ipN = toInt(ip), mN = toInt(mask);
  const b = (ipN | (~mN >>> 0)) >>> 0;
  return [(b >>> 24) & 255, (b >>> 16) & 255, (b >>> 8) & 255, b & 255].join('.');
}

function escapeHtml(s) {
  return String(s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
}

export function createBakiServer(opts = {}) {
  const DATA_DIR = resolve(opts.dataDir || process.env.BAKI_DATA_DIR || join(homedir(), '.local', 'share', 'baki-server'));
  const APK_DIR = resolve(opts.apkDir || process.env.BAKI_APK_DIR || join(MODULE_DIR, '..', 'dist'));
  const DATA_FILE = resolve(opts.dataFile || process.env.DATA_FILE || join(DATA_DIR, 'data.json'));
  const LEGACY_ROUTES_FILE = resolve(opts.routesFile || process.env.ROUTES_FILE || join(DATA_DIR, 'routes.json'));
  const ROUTES_DIR = join(DATA_DIR, 'routes');
  const ROUTES_INDEX_FILE = join(ROUTES_DIR, 'index.json');
  const OPS_FILE = resolve(opts.opsFile || process.env.OPS_FILE || join(DATA_DIR, 'ops.json'));
  const BACKUP_DIR = join(DATA_DIR, 'backups');
  const ENCRYPTED_BACKUP_DIR = join(DATA_DIR, 'encrypted-backups');
  const BACKUP_MIRROR_DIR = (opts.backupMirrorDir ?? process.env.BAKI_BACKUP_MIRROR_DIR ?? '').trim();
  const TLS_DIR = join(DATA_DIR, 'tls');
  const TLS_KEY = join(TLS_DIR, 'server.key');
  const TLS_CERT = join(TLS_DIR, 'server.crt');
  const TLS_CA = join(TLS_DIR, 'ca.crt');

  const PORT = opts.port !== undefined ? Number(opts.port) : Number(process.env.PORT || 8787);
  const TLS_PORT = opts.tlsPort !== undefined ? Number(opts.tlsPort) : Number(process.env.TLS_PORT || (PORT === 8787 ? 8443 : PORT + 1000));
  const HOST = opts.host || process.env.HOST || '0.0.0.0';
  const TOKEN = String(opts.token !== undefined ? opts.token : (process.env.BAKI_TOKEN || '')).trim();
  const BACKUP_PASSPHRASE = String(opts.backupPassphrase !== undefined ? opts.backupPassphrase : (process.env.BAKI_BACKUP_PASSPHRASE || '')).trim();
  const ALLOW_RESET = opts.allowReset !== undefined ? Boolean(opts.allowReset) : (process.env.ALLOW_RESET === '1');
  const OPS_DISABLED = opts.opsDisabled !== undefined ? Boolean(opts.opsDisabled) : (process.env.OPS_DISABLED === '1');
  const NO_DISCOVERY = opts.noDiscovery !== undefined ? Boolean(opts.noDiscovery) : (process.env.NO_MDNS === '1');
  const QUIET = Boolean(opts.quiet);

  const startedAtMs = Date.now();
  const startedAt = new Date(startedAtMs).toISOString();

  let cache = null; // { data, version }
  let writeQueue = Promise.resolve();
  let opsCache = null;
  let opsWriteQueue = Promise.resolve();
  let routeIndexCache = null; // { v: 2, version: string, items: { [shiftId]: { shiftId, date, at, file, bytes } } }
  let routeWriteQueue = Promise.resolve();
  const routeBlobCache = new Map(); // shiftId -> { shiftId, date, blob, at }
  const apkHashCache = new Map(); // name -> { size, mtime, sha256 }
  const devices = new Map(); // name -> { name, ip, lastSeenAt, lastPath, requests }
  const sseClients = new Set();

  let httpServer = null;
  let httpsServer = null;
  let beaconTimer = null;
  let beaconSock = null;
  let probeSock = null;
  let mdns = null;
  let backupTimer = null;

  function sseSend(res, event, payload) {
    try { res.write(`event: ${event}\ndata: ${JSON.stringify(payload)}\n\n`); }
    catch { sseClients.delete(res); }
  }
  function broadcastChange(meta) {
    for (const res of sseClients) sseSend(res, 'change', meta);
  }

  function recordDevice(req, path) {
    const ip = normalizeRemoteIp(req.headers['x-forwarded-for'] || req.socket?.remoteAddress);
    const headerName = req.headers['x-baki-device'];
    const ua = String(req.headers['user-agent'] || '');
    const fallback = ua.toLowerCase().includes('okhttp') || ua.toLowerCase().includes('ktor') || ua.toLowerCase().includes('android')
      ? `Baki client (${ip})`
      : `Client (${ip})`;
    const name = sanitizeDeviceName(headerName || fallback, ip);
    const prev = devices.get(name);
    devices.set(name, {
      name,
      ip,
      lastSeenAt: new Date().toISOString(),
      lastPath: path,
      requests: (prev?.requests || 0) + 1,
    });
    if (devices.size > 40) {
      const oldestKey = [...devices.entries()].sort((a, b) => a[1].lastSeenAt.localeCompare(b[1].lastSeenAt))[0]?.[0];
      if (oldestKey) devices.delete(oldestKey);
    }
  }

  function authorized(req) {
    if (!TOKEN) return true;
    const supplied = req.headers['x-baki-token'] || String(req.headers.authorization || '').replace(/^Bearer\s+/i, '');
    if (!supplied) return false;
    const a = Buffer.from(String(supplied));
    const b = Buffer.from(TOKEN);
    return a.length === b.length && crypto.timingSafeEqual(a, b);
  }

  async function load() {
    if (cache) return cache;
    if (!existsSync(DATA_FILE)) {
      cache = { data: null, version: '0' };
      return cache;
    }
    try {
      const raw = JSON.parse(await readFile(DATA_FILE, 'utf8'));
      const data = raw && typeof raw === 'object' ? (raw.data || raw) : null;
      const parsed = data && data.updatedAt ? Date.parse(data.updatedAt) : NaN;
      const version = Number.isFinite(parsed) ? String(parsed) : String(Date.now());
      cache = { data: data && Array.isArray(data.entries) ? data : null, version };
    } catch (err) {
      if (!QUIET) console.warn('[warn] could not read data.json:', err.message, '— starting empty');
      cache = { data: null, version: '0' };
    }
    return cache;
  }

  async function pruneDir(dir, ext, keep) {
    try {
      const files = (await readdir(dir)).filter(f => f.endsWith(ext)).sort();
      for (const f of files.slice(0, Math.max(0, files.length - keep))) {
        await unlink(join(dir, f)).catch(() => {});
      }
    } catch {}
  }

  function cleanEntryObj(e) {
    if (!e || typeof e !== 'object' || typeof e.date !== 'string' || !/^\d{4}-\d{2}-\d{2}$/.test(e.date)) return null;
    const rounded = Math.round(Number(e.amount));
    if (!Number.isFinite(rounded) || rounded <= 0) return null;
    const out = {
      id: String(e.id || `srv-${Math.random().toString(36).slice(2)}`).slice(0, 80),
      date: e.date,
      type: e.type === 'income' ? 'income' : 'expense',
      cat: String(e.cat || 'other').slice(0, 40),
      amount: rounded,
      note: String(e.note || '').slice(0, 200),
      updated: String(e.updated || new Date().toISOString()),
    };
    if (typeof e.loggedAt === 'string' && e.loggedAt) out.loggedAt = e.loggedAt.slice(0, 40);
    if (Object.prototype.hasOwnProperty.call(e, 'odo')) {
      if (e.odo === null) out.odo = null;
      else if (Number.isFinite(Number(e.odo)) && Number(e.odo) > 0) out.odo = Math.round(Number(e.odo));
    }
    if (typeof e.receipt === 'string' && e.receipt.length <= 180_000) out.receipt = e.receipt;
    if (e.sample) out.sample = true;
    return out;
  }

  function nextVersion(prevVer, updatedAt) {
    const parsed = Date.parse(updatedAt);
    const base = Number.isFinite(parsed) ? parsed : Date.now();
    return String(Math.max(base, (Number(prevVer) || 0) + 1));
  }

  function save(data, { tag = '' } = {}) {
    const snapshot = JSON.stringify(data, null, 2);
    const nextVer = nextVersion(cache?.version, data.updatedAt);
    const op = writeQueue.then(async () => {
      await mkdir(dirname(DATA_FILE), { recursive: true });
      try {
        if (existsSync(DATA_FILE)) {
          await mkdir(BACKUP_DIR, { recursive: true });
          const stamp = new Date().toISOString().replace(/[:.]/g, '-').slice(0, 19);
          const suffix = tag ? `-${tag}` : '';
          await writeFile(join(BACKUP_DIR, `data-${stamp}${suffix}.json`), await readFile(DATA_FILE), 'utf8');
          await pruneDir(BACKUP_DIR, '.json', KEEP_BACKUPS);
        }
      } catch (err) {
        if (!QUIET) console.warn('[warn] could not write a rotation backup:', err.message);
      }
      const tmp = `${DATA_FILE}.${process.pid}.${Date.now()}.tmp`;
      await writeFile(tmp, snapshot, 'utf8');
      await rename(tmp, DATA_FILE);
      cache = { data, version: nextVer };
    });
    writeQueue = op.catch(err => { if (!QUIET) console.error('[error] write failed:', err.message); });
    return op;
  }

  async function loadOps() {
    if (opsCache) return opsCache;
    if (!existsSync(OPS_FILE)) {
      opsCache = new Set();
      return opsCache;
    }
    try {
      const raw = JSON.parse(await readFile(OPS_FILE, 'utf8'));
      opsCache = new Set((Array.isArray(raw.ids) ? raw.ids : []).map(String).slice(-OPS_MAX));
    } catch {
      opsCache = new Set();
    }
    return opsCache;
  }

  function saveOps(ids) {
    const snapshot = JSON.stringify({ ids: [...ids].slice(-OPS_MAX) }, null, 2);
    const op = opsWriteQueue.then(async () => {
      await mkdir(dirname(OPS_FILE), { recursive: true });
      const tmp = `${OPS_FILE}.${process.pid}.${Date.now()}.tmp`;
      await writeFile(tmp, snapshot, 'utf8');
      await rename(tmp, OPS_FILE);
      opsCache = ids;
    });
    opsWriteQueue = op.catch(err => { if (!QUIET) console.error('[error] op journal write failed:', err.message); });
    return op;
  }

  function checkDropGuard(prevData, nextData, force) {
    const prevEntries = prevData?.entries?.length || 0;
    const prevShifts = prevData?.shifts?.length || 0;
    if (prevEntries >= 10 && nextData.entries.length < Math.floor(prevEntries * 0.5) && !force) {
      return { before: prevEntries, after: nextData.entries.length, kind: 'entry' };
    }
    if (prevShifts >= 10 && nextData.shifts.length < Math.floor(prevShifts * 0.5) && !force) {
      return { before: prevShifts, after: nextData.shifts.length, kind: 'shift' };
    }
    return null;
  }

  function applyEntryOperation(data, op) {
    if (op.kind === 'delete') return mergeData(data, { entries: [] }, { deletedIds: [String(op.entityId)] });
    let rawEntry;
    try { rawEntry = JSON.parse(op.payload); } catch { throw new Error('invalid entry payload'); }
    const entry = cleanEntryObj(rawEntry);
    if (!entry) throw new Error('invalid entry operation');
    return mergeData(data, { entries: [entry] }, {});
  }

  function applyStoreOperation(data, op) {
    let incoming;
    try { incoming = JSON.parse(op.payload); } catch { throw new Error('invalid store payload'); }
    if (!incoming || !Array.isArray(incoming.entries)) throw new Error('invalid store operation');
    const cleanEntries = incoming.entries.map(cleanEntryObj).filter(Boolean).slice(0, 20000);
    const cleanShifts = (Array.isArray(incoming.shifts) ? incoming.shifts : []).map(cleanShift).filter(Boolean).slice(0, 5000);
    return mergeData(data, {
      ...incoming,
      entries: cleanEntries,
      shifts: cleanShifts,
      dayNotes: cleanDayNotes(incoming.dayNotes),
      dayCloses: cleanDayCloses(incoming.dayCloses),
      bills: (Array.isArray(incoming.bills) ? incoming.bills : []).map(cleanBill).filter(Boolean),
      billPayments: (Array.isArray(incoming.billPayments) ? incoming.billPayments : []).map(cleanBillPayment).filter(Boolean),
      odometerReadings: cleanOdometerReadings(incoming.odometerReadings),
    }, {
      deletedIds: Array.isArray(incoming.tomb?.ids) ? incoming.tomb.ids.map(String).slice(0, 2000) : [],
      deletedCats: Array.isArray(incoming.tomb?.cats) ? incoming.tomb.cats.map(String).slice(0, 200) : [],
    });
  }

  let opsApplyQueue = Promise.resolve();
  function applyOperations(ops, { force = false } = {}) {
    const run = opsApplyQueue.then(async () => {
      if (!Array.isArray(ops) || ops.length === 0) throw new Error('ops must be a non-empty array');
      if (ops.length > 500) throw new Error('too many operations');
      for (const op of ops) {
        if (!op || typeof op.id !== 'string' || !op.id) throw new Error('operation missing id');
        if (op.entity !== 'entry' && op.entity !== 'store') throw new Error('unknown operation entity');
        if (op.kind !== 'upsert' && op.kind !== 'delete' && op.kind !== 'replace') throw new Error('unknown operation kind');
        if (op.entity === 'store' && op.kind !== 'replace') throw new Error('store operation must replace');
        if (op.entity === 'entry' && op.kind !== 'upsert' && op.kind !== 'delete') throw new Error('entry operation must upsert/delete');
        if (op.entity === 'entry' && op.kind === 'upsert') {
          try { JSON.parse(op.payload); } catch { throw new Error('invalid entry payload'); }
        }
        if (op.entity === 'store') {
          try { JSON.parse(op.payload); } catch { throw new Error('invalid store payload'); }
        }
      }
      // Work on an isolated copy of accepted IDs; promote to opsCache only after save() + saveOps() succeed.
      const acceptedSet = new Set(await loadOps());
      const accepted = [];
      const prevData = (await load()).data || emptyData();
      let data = prevData;
      for (const op of ops) {
        if (acceptedSet.has(op.id)) { accepted.push(op.id); continue; }
        data = op.entity === 'entry' ? applyEntryOperation(data, op) : applyStoreOperation(data, op);
        acceptedSet.add(op.id);
        accepted.push(op.id);
        if (acceptedSet.size > OPS_MAX) {
          const oldest = acceptedSet.values().next().value;
          acceptedSet.delete(oldest);
        }
      }
      const guard = checkDropGuard(prevData, data, force);
      if (guard) {
        const err = new Error(`Refused sudden >50% ${guard.kind} drop (${guard.before} -> ${guard.after}); pass ?force=1 to confirm`);
        err.status = 409;
        err.guard = guard;
        throw err;
      }
      const isShrinking = data.entries.length < prevData.entries.length || data.shifts.length < prevData.shifts.length;
      await save(data, { tag: isShrinking ? 'pre-shrink' : '' });
      await saveOps(acceptedSet);
      broadcastChange({ version: cache.version, entries: data.entries.length, at: new Date().toISOString() });
      return accepted;
    });
    opsApplyQueue = run.catch(() => {});
    return run;
  }

  /* -------------------- per-route chunk storage --------------------
   * Splits flat routes.json into $DATA_DIR/routes/index.json + one file per shiftId.
   * Auto-migrates legacy routes.json on first access while keeping routes.json.migrated intact.
   */
  async function loadRouteIndex() {
    if (routeIndexCache) return routeIndexCache;
    if (existsSync(ROUTES_INDEX_FILE)) {
      try {
        const parsed = JSON.parse(await readFile(ROUTES_INDEX_FILE, 'utf8'));
        routeIndexCache = {
          v: 2,
          version: String(parsed?.version || Date.now()),
          items: parsed && parsed.items && typeof parsed.items === 'object' ? parsed.items : {},
        };
        return routeIndexCache;
      } catch {
        // Quarantine corrupt index so a later write never silently hides it.
        await rename(ROUTES_INDEX_FILE, `${ROUTES_INDEX_FILE}.corrupt-${Date.now()}`).catch(() => {});
      }
    }
    // Transparent migration from flat routes.json
    const fresh = { v: 2, version: String(Date.now()), items: {} };
    if (existsSync(LEGACY_ROUTES_FILE)) {
      try {
        const legacy = JSON.parse(await readFile(LEGACY_ROUTES_FILE, 'utf8'));
        const legacyItems = legacy && legacy.items && typeof legacy.items === 'object' ? legacy.items : {};
        await mkdir(ROUTES_DIR, { recursive: true });
        for (const [key, item] of Object.entries(legacyItems)) {
          if (!item || typeof item.shiftId !== 'string' || typeof item.date !== 'string' || typeof item.blob !== 'string') continue;
          const file = encodeRouteFilename(item.shiftId || key);
          const record = {
            shiftId: item.shiftId || key,
            date: item.date,
            blob: item.blob,
            at: typeof item.at === 'string' && item.at ? item.at : new Date().toISOString(),
          };
          const serialized = JSON.stringify(record);
          await writeFile(join(ROUTES_DIR, file), serialized, 'utf8');
          routeBlobCache.set(record.shiftId, record);
          fresh.items[record.shiftId] = {
            shiftId: record.shiftId,
            date: record.date,
            at: record.at,
            file,
            bytes: Buffer.byteLength(serialized),
          };
        }
        const tmp = ROUTES_INDEX_FILE + '.tmp';
        await writeFile(tmp, JSON.stringify(fresh, null, 2), 'utf8');
        await rename(tmp, ROUTES_INDEX_FILE);
        await rename(LEGACY_ROUTES_FILE, LEGACY_ROUTES_FILE + '.migrated').catch(() => {});
        if (!QUIET) console.log(`  routes : migrated ${Object.keys(fresh.items).length} routes into per-route chunk store`);
      } catch (err) {
        if (!QUIET) console.warn('[warn] legacy routes.json migration failed:', err.message);
      }
    }
    routeIndexCache = fresh;
    return routeIndexCache;
  }

  async function readRouteRecord(meta) {
    const cached = routeBlobCache.get(meta.shiftId);
    if (cached && cached.at === meta.at) return cached;
    try {
      const parsed = JSON.parse(await readFile(join(ROUTES_DIR, meta.file), 'utf8'));
      routeBlobCache.set(meta.shiftId, parsed);
      return parsed;
    } catch {
      return null;
    }
  }

  function cleanRouteSummary(raw) {
    if (!raw || typeof raw !== 'object') return null;
    const num = (v) => (Number.isFinite(Number(v)) ? Number(v) : null);
    const movingPct = num(raw.movingPct);
    const avgMovingKmh = num(raw.avgMovingKmh);
    const waitMs = num(raw.waitMs);
    const fareCount = num(raw.fareCount);
    const deadheadKm = num(raw.deadheadKm);
    if (movingPct == null && avgMovingKmh == null && waitMs == null && fareCount == null && deadheadKm == null) return null;
    return {
      ...(movingPct != null ? { movingPct: Math.max(0, Math.min(100, Math.round(movingPct))) } : {}),
      ...(avgMovingKmh != null ? { avgMovingKmh: Math.max(0, Math.round(avgMovingKmh * 10) / 10) } : {}),
      ...(waitMs != null ? { waitMs: Math.max(0, Math.round(waitMs)) } : {}),
      ...(fareCount != null ? { fareCount: Math.max(0, Math.round(fareCount)) } : {}),
      ...(deadheadKm != null ? { deadheadKm: Math.max(0, Math.round(deadheadKm * 10) / 10) } : {}),
    };
  }

  async function upsertRoutes(validItems) {
    const index = await loadRouteIndex();
    const nowIso = new Date().toISOString();
    const writes = [];
    const nextItems = { ...index.items };
    for (const it of validItems) {
      const file = encodeRouteFilename(it.shiftId);
      const record = { shiftId: it.shiftId, date: it.date, blob: it.blob, at: nowIso };
      const serialized = JSON.stringify(record);
      writes.push({ shiftId: it.shiftId, file, record, serialized });
      const prevMeta = nextItems[it.shiftId];
      const summary = cleanRouteSummary(it.summary) || prevMeta?.summary || null;
      nextItems[it.shiftId] = {
        shiftId: it.shiftId,
        date: it.date,
        at: nowIso,
        file,
        bytes: Buffer.byteLength(serialized),
        ...(summary ? { summary } : {}),
      };
    }
    const nextVer = nextVersion(index.version, nowIso);
    const nextIndex = { ...index, version: nextVer, items: nextItems };
    const indexSnapshot = JSON.stringify(nextIndex, null, 2);
    const op = routeWriteQueue.then(async () => {
      await mkdir(ROUTES_DIR, { recursive: true });
      for (const w of writes) {
        const target = join(ROUTES_DIR, w.file);
        const tmp = `${target}.${process.pid}.${Date.now()}.tmp`;
        await writeFile(tmp, w.serialized, 'utf8');
        await rename(tmp, target);
      }
      const idxTmp = `${ROUTES_INDEX_FILE}.${process.pid}.${Date.now()}.tmp`;
      await writeFile(idxTmp, indexSnapshot, 'utf8');
      await rename(idxTmp, ROUTES_INDEX_FILE);
      for (const w of writes) routeBlobCache.set(w.shiftId, w.record);
      routeIndexCache = nextIndex;
    });
    routeWriteQueue = op.catch(err => { if (!QUIET) console.error('[error] route write failed:', err.message); });
    await op;
    return routeIndexCache;
  }

  /* -------------------- APK catalog (/api/latest, /dl, /apk) -------------------- */
  async function apkList({ releaseOnly = false } = {}) {
    try {
      const names = (await readdir(APK_DIR)).filter(n => n.endsWith('.apk') && (!releaseOnly || isReleaseApk(n)));
      const rows = await Promise.all(names.map(async name => {
        const full = join(APK_DIR, name);
        const st = await stat(full);
        const semver = parseApkSemver(name);
        return {
          name,
          version: semver?.version || null,
          semver,
          size: st.size,
          mtime: st.mtimeMs,
          when: st.mtime.toISOString().slice(0, 16).replace('T', ' '),
          url: '/apk/' + encodeURIComponent(name),
        };
      }));
      return rows.sort((a, b) => {
        const c = compareSemver(b.semver, a.semver);
        return c !== 0 ? c : (b.mtime - a.mtime);
      });
    } catch {
      return [];
    }
  }

  async function apkSha256(row) {
    const cached = apkHashCache.get(row.name);
    if (cached && cached.size === row.size && cached.mtime === row.mtime) return cached.sha256;
    const buf = await readFile(join(APK_DIR, row.name));
    const sha256 = crypto.createHash('sha256').update(buf).digest('hex');
    apkHashCache.set(row.name, { size: row.size, mtime: row.mtime, sha256 });
    return sha256;
  }

  async function latestApkInfo() {
    const list = await apkList({ releaseOnly: true });
    const top = list[0] || (await apkList())[0] || null;
    if (!top) return null;
    const sha256 = await apkSha256(top);
    return {
      name: top.name,
      version: top.version,
      size: top.size,
      sha256,
      mtime: Math.round(top.mtime),
      when: top.when,
      url: top.url,
    };
  }

  /* -------------------- daily AES-256-GCM encrypted backups -------------------- */
  function backupSecretInfo() {
    if (BACKUP_PASSPHRASE) return { secret: BACKUP_PASSPHRASE, source: 'passphrase' };
    if (TOKEN) return { secret: TOKEN, source: 'token' };
    return null;
  }

  async function latestEncryptedBackupInfo() {
    try {
      const files = (await readdir(ENCRYPTED_BACKUP_DIR)).filter(f => f.endsWith('.bakienc')).sort();
      const newest = files[files.length - 1];
      if (!newest) return null;
      const st = await stat(join(ENCRYPTED_BACKUP_DIR, newest));
      return { name: newest, bytes: st.size, at: st.mtime.toISOString(), encrypted: true };
    } catch {
      return null;
    }
  }

  let backupQueue = Promise.resolve();
  function createEncryptedBackup({ datedStamp = false } = {}) {
    const run = backupQueue.then(async () => {
      const secretInfo = backupSecretInfo();
      if (!secretInfo) {
        throw new Error('Set BAKI_BACKUP_PASSPHRASE or BAKI_TOKEN to enable encrypted backups');
      }
      const { data } = await load();
      const basePayload = data || emptyData();
      const routeIdx = await loadRouteIndex();
      const sealedRoutes = [];
      for (const meta of Object.values(routeIdx.items || {})) {
        const rec = await readRouteRecord(meta);
        if (rec && rec.shiftId && rec.blob) {
          sealedRoutes.push({
            shiftId: rec.shiftId,
            date: rec.date,
            blob: rec.blob,
            ...(meta.summary ? { summary: meta.summary } : {}),
            at: rec.at || meta.at || '',
          });
        }
      }
      const payload = sealedRoutes.length ? { ...basePayload, sealedRoutes } : basePayload;
      const envelope = encryptBackup(JSON.stringify(payload), secretInfo.secret);
      await mkdir(ENCRYPTED_BACKUP_DIR, { recursive: true });
      const now = new Date();
      const day = now.toISOString().slice(0, 10);
      const time = now.toISOString().slice(11, 19).replace(/:/g, '');
      const file = datedStamp ? `baki-backup-${day}-${time}.bakienc` : `baki-backup-${day}.bakienc`;
      const dest = join(ENCRYPTED_BACKUP_DIR, file);
      const tmp = `${dest}.${process.pid}.${Date.now()}.tmp`;
      await writeFile(tmp, envelope, 'utf8');
      await rename(tmp, dest);
      await pruneDir(ENCRYPTED_BACKUP_DIR, '.bakienc', KEEP_ENCRYPTED_BACKUPS);
      let mirroredTo = null;
      if (BACKUP_MIRROR_DIR) {
        try {
          await mkdir(BACKUP_MIRROR_DIR, { recursive: true });
          mirroredTo = join(BACKUP_MIRROR_DIR, file);
          const mTmp = `${mirroredTo}.${process.pid}.${Date.now()}.tmp`;
          await copyFile(dest, mTmp);
          await rename(mTmp, mirroredTo);
        } catch (err) {
          if (!QUIET) console.warn('[warn] backup mirror failed:', err.message);
        }
      }
      const st = await stat(dest);
      return {
        ok: true,
        file,
        path: dest,
        bytes: st.size,
        at: st.mtime.toISOString(),
        encrypted: true,
        keySource: secretInfo.source,
        entries: payload.entries?.length || 0,
        shifts: payload.shifts?.length || 0,
        routes: sealedRoutes.length,
        ...(mirroredTo ? { mirroredTo } : {}),
      };
    });
    backupQueue = run.catch(() => {});
    return run;
  }

  async function ensureDailyEncryptedBackup() {
    if (!backupSecretInfo()) return null;
    const { data } = await load();
    if (!data || (!data.entries?.length && !data.shifts?.length)) return null;
    const day = new Date().toISOString().slice(0, 10);
    const todayFile = join(ENCRYPTED_BACKUP_DIR, `baki-backup-${day}.bakienc`);
    if (existsSync(todayFile)) return null;
    try {
      const res = await createEncryptedBackup({ datedStamp: false });
      if (!QUIET) console.log(`  backup : created daily encrypted snapshot ${res.file} (${res.bytes} bytes)`);
      return res;
    } catch (err) {
      if (!QUIET) console.warn('[warn] daily encrypted backup failed:', err.message);
      return null;
    }
  }

  /* -------------------- HTTP handler -------------------- */
  async function handle(req, res) {
    let url;
    let path;
    try {
      url = new URL(req.url, 'http://' + (req.headers.host || 'localhost'));
      path = decodeURIComponent(url.pathname);
    } catch {
      return json(req, res, 400, { ok: false, error: 'Malformed request URL' });
    }

    res.setHeader('access-control-allow-origin', '*');
    res.setHeader('access-control-allow-methods', 'GET, POST, OPTIONS');
    res.setHeader('access-control-allow-headers', 'content-type, x-baki-token, x-baki-device, if-none-match, authorization');
    if (req.method === 'OPTIONS') { res.writeHead(204); return res.end(); }

    const isPublicApi = path === '/api/ping' || path === '/api/latest';
    if (path.startsWith('/api/') && !isPublicApi && !authorized(req)) {
      return json(req, res, 401, { ok: false, error: 'Unauthorized' });
    }
    if (path.startsWith('/api/') && !isPublicApi) {
      recordDevice(req, path);
    }

    try {
      if (path === '/ca.crt') {
        if (!existsSync(TLS_CA)) return json(req, res, 404, { ok: false, error: 'No TLS CA configured' });
        const pem = await readFile(TLS_CA);
        res.writeHead(200, {
          'content-type': 'application/x-x509-ca-cert',
          'content-disposition': 'attachment; filename="baki-ca.crt"',
          'content-length': pem.length,
        });
        return res.end(pem);
      }

      if (path === '/api/reset') {
        if (!ALLOW_RESET) return json(req, res, 404, { ok: false, error: 'Not found' });
        const remote = req.socket.remoteAddress || '';
        if (!['127.0.0.1', '::1', '::ffff:127.0.0.1'].includes(remote)) return json(req, res, 403, { ok: false, error: 'Local only' });
        if (req.method !== 'POST') return json(req, res, 405, { ok: false, error: 'Use POST' });
        await save(emptyData(), { tag: 'reset' });
        opsCache = null;
        await unlink(OPS_FILE).catch(() => {});
        broadcastChange({ version: cache.version, entries: 0, at: new Date().toISOString(), reset: true });
        return json(req, res, 200, { ok: true });
      }

      if (path === '/api/events') {
        if (req.method !== 'GET') return json(req, res, 405, { ok: false, error: 'Use GET' });
        res.writeHead(200, {
          'content-type': 'text/event-stream; charset=utf-8',
          'cache-control': 'no-store, no-transform',
          connection: 'keep-alive',
          'x-accel-buffering': 'no',
        });
        res.write('retry: 3000\n\n');
        sseClients.add(res);
        let closed = false;
        let keepalive = null;
        const done = () => {
          if (closed) return;
          closed = true;
          if (keepalive) clearInterval(keepalive);
          sseClients.delete(res);
        };
        req.on('close', done);
        req.on('error', done);
        const { version } = await load();
        if (closed || res.writableEnded || res.destroyed) return done();
        sseSend(res, 'hello', { version, at: new Date().toISOString() });
        keepalive = setInterval(() => {
          if (closed || res.writableEnded || res.destroyed) return done();
          try { res.write(': keepalive\n\n'); } catch { done(); }
        }, 25000);
        keepalive.unref?.();
        return;
      }

      if (path === '/api/ping') {
        const { data, version } = await load();
        const rIdx = await loadRouteIndex();
        return json(req, res, 200, {
          ok: true,
          app: 'grab-money',
          server: 'baki-server',
          version,
          entries: data ? data.entries.length : 0,
          routes: Object.keys(rIdx.items).length,
          at: new Date().toISOString(),
        });
      }

      if (path === '/api/latest') {
        if (req.method !== 'GET') return json(req, res, 405, { ok: false, error: 'Use GET' });
        const latest = await latestApkInfo();
        const builds = (await apkList({ releaseOnly: true })).slice(0, 10).map(r => ({
          name: r.name,
          version: r.version,
          size: r.size,
          when: r.when,
          url: r.url,
        }));
        return json(req, res, 200, { ok: true, latest, builds });
      }

      if (path === '/api/health') {
        if (req.method !== 'GET') return json(req, res, 405, { ok: false, error: 'Use GET' });
        const { data, version } = await load();
        const rIdx = await loadRouteIndex();
        const routeItems = Object.values(rIdx.items);
        const routesBytes = routeItems.reduce((acc, it) => acc + (Number(it.bytes) || 0), 0);
        let dataBytes = 0;
        try { dataBytes = (await stat(DATA_FILE)).size; } catch {}
        const latestBackup = await latestEncryptedBackupInfo();
        const latestApk = await latestApkInfo();
        const deviceList = [...devices.values()].sort((a, b) => b.lastSeenAt.localeCompare(a.lastSeenAt));
        return json(req, res, 200, {
          ok: true,
          server: 'baki-server',
          uptimeSec: Math.floor((Date.now() - startedAtMs) / 1000),
          startedAt,
          dataDir: DATA_DIR,
          version,
          entries: data?.entries?.length || 0,
          shifts: data?.shifts?.length || 0,
          routes: routeItems.length,
          dataBytes,
          routesBytes,
          sseClients: sseClients.size,
          devices: deviceList,
          latestBackup,
          latestApk: latestApk ? { version: latestApk.version, name: latestApk.name, size: latestApk.size, sha256: latestApk.sha256, url: latestApk.url } : null,
        });
      }

      if (path === '/api/insights') {
        if (req.method !== 'GET') return json(req, res, 405, { ok: false, error: 'Use GET' });
        const { data } = await load();
        const rIdx = await loadRouteIndex();
        const now = new Date();
        const isoDay = (offset) => {
          const d = new Date(now.getTime() + offset * 86_400_000);
          return d.toISOString().slice(0, 10);
        };
        const cut28 = isoDay(-28);
        const cut56 = isoDay(-56);
        const shifts = data?.shifts || [];
        const entries = data?.entries || [];
        const curShifts = shifts.filter(s => s.date >= cut28);
        const prevShifts = shifts.filter(s => s.date >= cut56 && s.date < cut28);
        const curGross = curShifts.reduce((a, s) => a + (Number(s.gross) || 0) + (Number(s.incentive) || 0), 0);
        const prevGross = prevShifts.reduce((a, s) => a + (Number(s.gross) || 0) + (Number(s.incentive) || 0), 0);
        const curHours = curShifts.reduce((a, s) => a + (Number(s.hours) || 0), 0);
        const curCoverCents = entries.filter(e => e.date >= cut28 && e.cat === 'grabfee').reduce((a, e) => a + (Number(e.amount) || 0), 0);
        const feeCents = Math.max(100, Math.round((Number(data?.settings?.profit?.grabInsurance) || 7.5) * 100));
        const estWindows = curCoverCents > 0 ? curCoverCents / feeCents : 0;
        const stList = Object.values(data?.statements || {}).filter(s => Number(s.income) > 1).sort((a, b) => a.week_start.localeCompare(b.week_start));
        const latestSt = stList[stList.length - 1] || null;
        const latestGsfPct = latestSt
          ? (latestSt.net_gsf_rate > 0 ? (latestSt.net_gsf_rate <= 1 ? latestSt.net_gsf_rate * 100 : latestSt.net_gsf_rate) : (Math.abs(latestSt.deductions) / latestSt.income) * 100)
          : null;
        const routeSummaries = Object.values(rIdx.items).map(it => it.summary).filter(Boolean);
        const avgMovingPct = routeSummaries.length
          ? Math.round(routeSummaries.reduce((a, s) => a + (Number(s.movingPct) || 0), 0) / routeSummaries.length)
          : null;
        return json(req, res, 200, {
          ok: true,
          generatedAt: now.toISOString(),
          windowDays: 28,
          shifts28d: curShifts.length,
          hours28d: Math.round(curHours * 10) / 10,
          gross28dCents: curGross,
          grossDeltaPct: prevGross > 0 ? Math.round(((curGross - prevGross) / prevGross) * 100) : null,
          hoursPerCoverWindow: estWindows > 0 ? Math.round((curHours / estWindows) * 10) / 10 : null,
          latestStatementGsfPct: latestGsfPct != null ? Math.round(latestGsfPct * 10) / 10 : null,
          routesStored: Object.keys(rIdx.items).length,
          routeTelemetryCount: routeSummaries.length,
          avgRouteMovingPct: avgMovingPct,
        });
      }

      if (path === '/api/backup/now') {
        if (req.method !== 'POST') return json(req, res, 405, { ok: false, error: 'Use POST' });
        try {
          const result = await createEncryptedBackup({ datedStamp: true });
          return json(req, res, 200, result);
        } catch (err) {
          return json(req, res, 400, { ok: false, error: err.message });
        }
      }

      if (path === '/api/routes') {
        if (req.method === 'GET') {
          const since = url.searchParams.get('since') || '0000-00-00';
          const updatedAfterRaw = url.searchParams.get('updatedAfter') || '';
          const updatedAfterMs = parseUpdatedAfterMs(updatedAfterRaw);
          const index = await loadRouteIndex();
          const etag = `W/"routes-${index.version}-${since}-${updatedAfterMs}"`;
          res.setHeader('etag', etag);
          if (req.headers['if-none-match'] === etag) {
            res.writeHead(304, { etag, 'cache-control': 'no-store' });
            return res.end();
          }
          const matching = Object.values(index.items)
            .filter(it => it && typeof it.date === 'string' && it.date >= since)
            .filter(it => !updatedAfterMs || (Date.parse(it.at || '') || 0) > updatedAfterMs)
            .sort((a, b) => a.date.localeCompare(b.date));
          const records = (await Promise.all(matching.map(readRouteRecord))).filter(Boolean);
          return json(req, res, 200, {
            ok: true,
            version: index.version,
            total: Object.keys(index.items).length,
            items: records,
          }, { etag });
        }
        if (req.method === 'POST') {
          let payload;
          try {
            payload = JSON.parse(await readBody(req));
          } catch (err) {
            return json(req, res, 400, { ok: false, error: err.message === 'body too large' ? 'Payload too large' : 'Invalid JSON' });
          }
          const incoming = Array.isArray(payload.items) ? payload.items : [];
          const valid = [];
          for (const it of incoming) {
            if (!it || typeof it.shiftId !== 'string' || !it.shiftId) continue;
            if (typeof it.date !== 'string' || !/^\d{4}-\d{2}-\d{2}$/.test(it.date)) continue;
            if (typeof it.blob !== 'string' || it.blob.length < 16 || it.blob.length > 400_000) continue;
            valid.push({ shiftId: it.shiftId, date: it.date, blob: it.blob, summary: it.summary });
          }
          if (valid.length === 0) return json(req, res, 400, { ok: false, error: 'No valid route items' });
          const index = await upsertRoutes(valid);
          return json(req, res, 200, {
            ok: true,
            count: valid.length,
            stored: Object.keys(index.items).length,
            version: index.version,
          });
        }
        return json(req, res, 405, { ok: false, error: 'Use GET or POST' });
      }

      if (path === '/api/ops') {
        if (OPS_DISABLED) return json(req, res, 404, { ok: false, error: 'Not found' });
        if (req.method !== 'POST') return json(req, res, 405, { ok: false, error: 'Use POST' });
        if (!String(req.headers['content-type'] || '').toLowerCase().includes('application/json')) {
          return json(req, res, 415, { ok: false, error: 'Expected application/json' });
        }
        let payload;
        try {
          payload = JSON.parse(await readBody(req));
        } catch (err) {
          return json(req, res, 400, { ok: false, error: err.message === 'body too large' ? 'Body too large' : 'Invalid JSON' });
        }
        try {
          const force = url.searchParams.get('force') === '1' || payload?.force === true;
          const accepted = await applyOperations(payload?.ops, { force });
          return json(req, res, 200, { ok: true, accepted, version: cache.version, entries: cache.data?.entries?.length || 0 });
        } catch (err) {
          return json(req, res, err.status || 400, { ok: false, error: err.message, ...(err.guard || {}) });
        }
      }

      if (path === '/api/data') {
        if (req.method === 'GET') {
          const { data, version } = await load();
          const etag = `W/"${version}"`;
          res.setHeader('etag', etag);
          if (req.headers['if-none-match'] === etag) {
            res.writeHead(304, { etag, 'cache-control': 'no-store' });
            return res.end();
          }
          if (!data) return json(req, res, 200, { ok: true, version, data: null, tomb: cleanTomb(null) }, { etag });
          return json(req, res, 200, { ok: true, version, data: { ...data }, tomb: cleanTomb(data.tomb) }, { etag });
        }
        if (req.method === 'POST') {
          if (!String(req.headers['content-type'] || '').toLowerCase().includes('application/json')) {
            return json(req, res, 415, { ok: false, error: 'Expected application/json' });
          }
          let payload;
          try {
            payload = JSON.parse(await readBody(req));
          } catch (err) {
            return json(req, res, 400, { ok: false, error: err.message === 'body too large' ? 'Backup too large' : 'Invalid JSON' });
          }
          let replace = payload && payload.replace === true;
          if (replace && !ALLOW_RESET) {
            if (!QUIET) console.warn('[warn] replace refused (set ALLOW_RESET=1 to allow) — merging instead');
            replace = false;
          }
          const incoming = payload && payload.data ? payload.data : payload;
          if (!incoming || typeof incoming !== 'object' || !Array.isArray(incoming.entries)) {
            return json(req, res, 400, { ok: false, error: 'Expected { entries: [...] }' });
          }
          const clean = incoming.entries.map(cleanEntryObj).filter(Boolean);
          const cleanShifts = (Array.isArray(incoming.shifts) ? incoming.shifts : []).map(cleanShift).filter(Boolean).slice(0, 5000);
          const profitIn = cleanProfit(incoming.settings?.profit);
          const current = await load();
          const deletedIds = Array.isArray(payload.deletedIds) ? payload.deletedIds.map(String).slice(0, 2000) : [];
          const deletedCats = Array.isArray(payload.deletedCats) ? payload.deletedCats.map(String).slice(0, 200) : [];
          const undeleteIds = Array.isArray(payload.undeleteIds) ? payload.undeleteIds.map(String).slice(0, 200) : [];
          let next;
          if (replace) {
            next = {
              ...emptyData(),
              v: 1,
              updatedAt: new Date().toISOString(),
              entries: clean.filter(e => !deletedIds.includes(e.id) || undeleteIds.includes(e.id)),
              shifts: cleanShifts.filter(x => !deletedIds.includes(x.id) || undeleteIds.includes(x.id)),
              statements: cleanStatements(incoming.statements),
              bills: (Array.isArray(incoming.bills) ? incoming.bills : []).map(cleanBill).filter(Boolean),
              billPayments: (Array.isArray(incoming.billPayments) ? incoming.billPayments : []).map(cleanBillPayment).filter(Boolean),
              settings: {
                ...emptyData().settings,
                name: incoming.settings?.name || '',
                cats: {
                  in: (incoming.settings?.cats?.in || []).filter(c => !deletedCats.includes(c.id)),
                  out: (incoming.settings?.cats?.out || []).filter(c => !deletedCats.includes(c.id)),
                },
                profit: profitIn,
                budgets: cleanBudgets(incoming.settings?.budgets),
                gpsCorrection: Number.isFinite(Number(incoming.settings?.gpsCorrection)) && Number(incoming.settings.gpsCorrection) > 0
                  ? Number(incoming.settings.gpsCorrection) : 1,
                dailyFoodCapCents: Number.isFinite(Number(incoming.settings?.dailyFoodCapCents)) && Number(incoming.settings.dailyFoodCapCents) > 0
                  ? Math.round(Number(incoming.settings.dailyFoodCapCents)) : null,
                nextServiceKm: Number.isFinite(Number(incoming.settings?.nextServiceKm)) && Number(incoming.settings.nextServiceKm) > 0
                  ? Math.round(Number(incoming.settings.nextServiceKm)) : null,
                nextServiceOn: typeof incoming.settings?.nextServiceOn === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(incoming.settings.nextServiceOn)
                  ? incoming.settings.nextServiceOn : null,
                envelopeCarry: incoming.settings?.envelopeCarry === true,
                reserveTargets: cleanTargets(incoming.settings?.reserveTargets),
                serviceOdoBase: Number.isFinite(Number(incoming.settings?.serviceOdoBase)) && Number(incoming.settings.serviceOdoBase) > 0
                  ? Math.round(Number(incoming.settings.serviceOdoBase)) : null,
                serviceOdoBaseOn: typeof incoming.settings?.serviceOdoBaseOn === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(incoming.settings.serviceOdoBaseOn)
                  ? incoming.settings.serviceOdoBaseOn : null,
                setAsidePercent: Number.isFinite(Number(incoming.settings?.setAsidePercent))
                  ? Math.max(0, Math.min(100, Math.round(Number(incoming.settings.setAsidePercent)))) : 0,
                goals: cleanGoals(incoming.settings?.goals),
                reserveBaseOn: typeof incoming.settings?.reserveBaseOn === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(incoming.settings.reserveBaseOn)
                  ? incoming.settings.reserveBaseOn : null,
                cashOffsetCents: Number.isFinite(Number(incoming.settings?.cashOffsetCents))
                  ? Math.round(Number(incoming.settings.cashOffsetCents)) : 0,
                cashAnchoredOn: typeof incoming.settings?.cashAnchoredOn === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(incoming.settings.cashAnchoredOn)
                  ? incoming.settings.cashAnchoredOn : null,
                coverAnchorMs: cleanCoverAnchor(incoming.settings?.coverAnchorMs),
                dailyNetTargetCents: Number.isFinite(Number(incoming.settings?.dailyNetTargetCents)) && Number(incoming.settings.dailyNetTargetCents) > 0
                  ? Math.round(Number(incoming.settings.dailyNetTargetCents)) : null,
                vehicleTrackers: cleanVehicleTrackers(incoming.settings?.vehicleTrackers),
                reservedFunds: cleanReservedFunds(incoming.settings?.reservedFunds),
                deductReservesFromSafeToSpend: incoming.settings?.deductReservesFromSafeToSpend === true,
              },
              tomb: {
                ids: [...new Set(deletedIds)].filter(id => !undeleteIds.includes(id)).slice(-TOMB_MAX),
                cats: [...new Set(deletedCats)].slice(-100),
              },
              dayNotes: cleanDayNotes(incoming.dayNotes),
              dayCloses: cleanDayCloses(incoming.dayCloses),
              weekCloses: cleanWeekCloses(incoming.weekCloses),
              statementMarks: cleanStatementMarks(incoming.statementMarks),
              envelopeMoves: cleanEnvelopeMoves(incoming.envelopeMoves),
              reserveTxns: cleanReserveTxns(incoming.reserveTxns),
              odometerReadings: cleanOdometerReadings(incoming.odometerReadings),
              commitments: (Array.isArray(incoming.commitments) ? incoming.commitments : []).map(cleanCommitment).filter(Boolean),
            };
          } else {
            next = mergeData(current.data, {
              ...incoming,
              entries: clean,
              shifts: cleanShifts,
              dayNotes: cleanDayNotes(incoming.dayNotes),
              dayCloses: cleanDayCloses(incoming.dayCloses),
              bills: (Array.isArray(incoming.bills) ? incoming.bills : []).map(cleanBill).filter(Boolean),
              billPayments: (Array.isArray(incoming.billPayments) ? incoming.billPayments : []).map(cleanBillPayment).filter(Boolean),
              odometerReadings: cleanOdometerReadings(incoming.odometerReadings),
            }, { deletedIds, deletedCats, undeleteIds });
          }

          // Write integrity guard: refuse sudden >50% entry or shift drops unless ?force=1.
          const prevEntries = current.data?.entries?.length || 0;
          const prevShifts = current.data?.shifts?.length || 0;
          const forceWrite = url.searchParams.get('force') === '1' || payload?.force === true;
          const guard = checkDropGuard(current.data, next, forceWrite);
          if (guard) {
            if (!QUIET) console.warn(`[guard] refused mass drop ${guard.before} -> ${guard.after} ${guard.kind}s`);
            return json(req, res, 409, {
              ok: false,
              error: `Refused sudden >50% ${guard.kind} drop (${guard.before} -> ${guard.after}); pass ?force=1 to confirm`,
              before: guard.before,
              after: guard.after,
            });
          }

          const isShrinking = next.entries.length < prevEntries || next.shifts.length < prevShifts;
          await save(next, { tag: isShrinking ? 'pre-shrink' : '' });
          broadcastChange({ version: cache.version, entries: next.entries.length, at: new Date().toISOString() });
          if (!QUIET) {
            console.log(`[${new Date().toLocaleTimeString('en-GB')}] saved ${next.entries.length} entries (${normalizeRemoteIp(req.headers['x-forwarded-for'] || req.socket.remoteAddress)})`);
          }
          return json(req, res, 200, { ok: true, version: cache.version, data: next, tomb: cleanTomb(next.tomb), entries: next.entries.length });
        }
        return json(req, res, 405, { ok: false, error: 'Use GET or POST' });
      }

      // ---- APK download endpoints (/apk, /apk/<name>, /dist-android/<name>, /dl) ----
      if (path === '/apk') {
        const found = await latestApkInfo();
        if (!found) return json(req, res, 404, { ok: false, error: 'No APK published yet' });
        res.writeHead(302, { location: found.url, 'cache-control': 'no-store' });
        return res.end();
      }

      if (path.startsWith('/apk/') || path.startsWith('/dist-android/')) {
        if (req.method !== 'GET' && req.method !== 'HEAD') return json(req, res, 405, { ok: false, error: 'Method not allowed' });
        const rawName = path.replace(/^\/(apk|dist-android)\//, '');
        const safeName = basename(rawName);
        if (!safeName.endsWith('.apk') || safeName !== rawName) {
          return json(req, res, 403, { ok: false, error: 'Forbidden' });
        }
        const full = join(APK_DIR, safeName);
        if (!existsSync(full)) return json(req, res, 404, { ok: false, error: 'APK not found' });
        const st = await stat(full);
        res.writeHead(200, {
          'content-type': 'application/vnd.android.package-archive',
          'content-disposition': `attachment; filename="${safeName}"`,
          'content-length': st.size,
          'cache-control': 'no-store',
        });
        if (req.method === 'HEAD') return res.end();
        return res.end(await readFile(full));
      }

      if (path === '/dl' || path === '/') {
        if (req.method !== 'GET' && req.method !== 'HEAD') return json(req, res, 405, { ok: false, error: 'Method not allowed' });
        const found = await latestApkInfo();
        const rows = await apkList();
        const body = `<!doctype html><html><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>Baki — LAN install</title>
<style>
  :root { color-scheme: dark; }
  body { margin:0; background:#0D110C; color:#E8F2D6;
         font:16px/1.5 system-ui,-apple-system,"Segoe UI",Roboto,sans-serif;
         display:flex; justify-content:center; padding:28px 18px; }
  main { width:100%; max-width:440px; }
  h1 { font-size:24px; margin:0 0 4px; }
  p.sub { color:#9AA694; margin:0 0 20px; font-size:14px; }
  a.big { display:block; text-align:center; background:#B3C78D; color:#141A0C;
          font-weight:700; text-decoration:none; padding:16px; border-radius:999px;
          font-size:17px; margin:16px 0 8px; }
  .meta { color:#9AA694; font-size:13px; text-align:center; }
  .sha { color:#6F7A6B; font-size:11px; text-align:center; font-family:monospace; word-break:break-all; margin-top:4px; }
  h2 { font-size:12px; letter-spacing:1px; color:#9AA694; margin:28px 0 8px; }
  ul { list-style:none; padding:0; margin:0; }
  li { background:#171B12; border-radius:16px; padding:12px 14px; margin-bottom:8px;
       display:flex; justify-content:space-between; gap:12px; font-size:13px; }
  li a { color:#B3C78D; text-decoration:none; }
</style></head><body><main>
  <h1>Baki</h1>
  <p class="sub">Local sync &amp; Android release server.</p>
  <a class="big" href="/apk">${found ? `Download Baki ${escapeHtml(found.version || found.name)}` : 'No APK published yet'}</a>
  <div class="meta">${found ? `${escapeHtml(found.name)} · ${(found.size / 1048576).toFixed(2)} MB · ${escapeHtml(found.when)}` : 'Publish a release APK into dist/ to enable downloads.'}</div>
  ${found ? `<div class="sha">SHA-256: ${escapeHtml(found.sha256.slice(0, 16))}…</div>` : ''}
  <h2>PUBLISHED BUILDS</h2>
  <ul>${rows.map(r => `<li><a href="${escapeHtml(r.url)}">${escapeHtml(r.name)}</a><span>${(r.size / 1048576).toFixed(1)} MB</span></li>`).join('')}</ul>
</main></body></html>`;
        res.writeHead(200, {
          'content-type': 'text/html; charset=utf-8',
          'cache-control': 'no-store',
          'content-length': Buffer.byteLength(body),
        });
        if (req.method === 'HEAD') return res.end();
        return res.end(body);
      }

      return json(req, res, 404, { ok: false, error: 'Not found' });
    } catch (err) {
      if (!QUIET) console.error('[error]', err);
      if (!res.headersSent) return json(req, res, 500, { ok: false, error: 'Server error' });
      res.end();
    }
  }

  /* -------------------- LAN discovery -------------------- */
  function beaconPayload() {
    const activePort = httpServer?.address()?.port || PORT;
    const activeTlsPort = httpsServer?.address()?.port || TLS_PORT;
    return Buffer.from(JSON.stringify({
      app: 'baki',
      v: 1,
      port: httpsServer ? activeTlsPort : activePort,
      tls: !!httpsServer,
      plainPort: activePort,
      path: '/api',
      host: hostname(),
    }));
  }

  function startProbeResponder() {
    if (NO_DISCOVERY) return;
    try {
      probeSock = dgram.createSocket({ type: 'udp4', reuseAddr: true });
      probeSock.on('error', () => {});
      probeSock.on('message', (_msg, rinfo) => {
        try { const p = beaconPayload(); probeSock.send(p, 0, p.length, rinfo.port, rinfo.address); } catch {}
      });
      probeSock.bind({ port: PROBE_PORT, exclusive: false });
    } catch {}
  }

  function startBeacon() {
    if (NO_DISCOVERY) return;
    const targets = ['255.255.255.255'];
    for (const { ip, mask } of lanAddresses()) {
      const b = broadcastOf(ip, mask);
      if (b && !targets.includes(b)) targets.push(b);
    }
    try {
      beaconSock = dgram.createSocket({ type: 'udp4', reuseAddr: true });
      beaconSock.on('error', (e) => { if (!QUIET) console.log('  beacon : off —', e.message); });
      beaconSock.bind(() => {
        try { beaconSock.setBroadcast(true); } catch {}
        const send = () => {
          const payload = beaconPayload();
          for (const t of targets) {
            try { beaconSock.send(payload, 0, payload.length, BEACON_PORT, t); } catch {}
          }
        };
        send();
        beaconTimer = setInterval(send, 2000);
        beaconTimer.unref?.();
      });
    } catch (e) {
      if (!QUIET) console.log('  beacon : off —', e.message);
    }
  }

  async function advertiseMdns() {
    if (NO_DISCOVERY) return;
    let Bonjour;
    try { ({ Bonjour } = await import('bonjour-service')); }
    catch {
      if (!QUIET) console.log('  mDNS   : off (npm install bonjour-service to enable discovery)');
      return;
    }
    try {
      const activePort = httpServer?.address()?.port || PORT;
      const servicePort = httpsServer ? TLS_PORT : activePort;
      const instance = `Baki on ${hostname()} (${servicePort})`;
      mdns = new Bonjour();
      mdns.publish({
        name: instance,
        type: 'baki',
        protocol: 'tcp',
        port: servicePort,
        txt: { app: 'baki', v: '1', path: '/api', tls: httpsServer ? '1' : '0', plainPort: String(activePort) },
      });
      if (!QUIET) console.log(`  mDNS   : advertising _baki._tcp on ${servicePort}`);
    } catch (e) {
      if (!QUIET) console.log('  mDNS   : failed —', e.message);
    }
  }

  async function start() {
    await mkdir(DATA_DIR, { recursive: true });
    await load();
    await loadRouteIndex();
    await ensureDailyEncryptedBackup();
    backupTimer = setInterval(() => { ensureDailyEncryptedBackup().catch(() => {}); }, BACKUP_CHECK_MS);
    backupTimer.unref?.();

    httpServer = http.createServer(handle);
    if (existsSync(TLS_KEY) && existsSync(TLS_CERT)) {
      httpsServer = https.createServer({ key: await readFile(TLS_KEY), cert: await readFile(TLS_CERT) }, handle);
      await new Promise((resolve_, reject) => {
        httpsServer.once('error', reject);
        httpsServer.listen(TLS_PORT, HOST, () => resolve_());
      });
    }
    await new Promise((resolve_, reject) => {
      httpServer.once('error', reject);
      httpServer.listen(PORT, HOST, () => resolve_());
    });
    advertiseMdns();
    startBeacon();
    startProbeResponder();
    return {
      port: httpServer.address().port,
      tlsPort: httpsServer ? httpsServer.address().port : null,
      dataDir: DATA_DIR,
      apkDir: APK_DIR,
    };
  }

  async function close() {
    if (backupTimer) { clearInterval(backupTimer); backupTimer = null; }
    if (beaconTimer) { clearInterval(beaconTimer); beaconTimer = null; }
    for (const res of sseClients) { try { res.end(); } catch {} }
    sseClients.clear();
    try { beaconSock?.close(); } catch {}
    try { probeSock?.close(); } catch {}
    try { mdns?.destroy(); } catch {}
    await writeQueue.catch(() => {});
    await opsWriteQueue.catch(() => {});
    await routeWriteQueue.catch(() => {});
    const closes = [];
    if (httpServer) closes.push(new Promise(r => httpServer.close(() => r())));
    if (httpsServer) closes.push(new Promise(r => httpsServer.close(() => r())));
    await Promise.all(closes);
  }

  return { start, close, createEncryptedBackup, load, loadRouteIndex };
}

async function trackerAlreadyOn(port) {
  try {
    const r = await fetch(`http://127.0.0.1:${port}/api/ping`, { signal: AbortSignal.timeout(1200) });
    if (!r.ok) return null;
    const j = await r.json();
    return j && j.app === 'grab-money' ? j : null;
  } catch {
    return null;
  }
}

const isMain = process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url);
if (isMain) {
  const PORT = Number(process.env.PORT || 8787);
  const running = await trackerAlreadyOn(PORT);
  if (running) {
    console.log(`Baki sync server is already running on :${PORT} (${running.entries} entries).`);
    process.exit(0);
  }
  const instance = createBakiServer();
  const info = await instance.start();
  const lan = lanAddresses();
  const line = '─'.repeat(56);
  console.log(`\n  Baki sync server (baki-server)\n  ${line}`);
  console.log(`  Data dir  : ${info.dataDir}`);
  console.log(`  APK dir   : ${info.apkDir}`);
  console.log(`  Laptop    : http://localhost:${info.port}`);
  for (const a of lan) console.log(`  Phone     : http://${a.ip}:${info.port}   (${a.name})`);
  console.log(`  Download  : http://${lan[0]?.ip || '127.0.0.1'}:${info.port}/dl`);
  if (!String(process.env.BAKI_TOKEN || '').trim()) {
    console.warn('  [security] BAKI_TOKEN is not set — ledger API is open on this LAN.');
  }
  console.log(`  ${line}\n`);

  let stopping = false;
  const stop = async () => {
    if (stopping) return;
    stopping = true;
    console.log('\nStopping baki-server…');
    await instance.close();
    process.exit(0);
  };
  process.on('SIGINT', stop);
  process.on('SIGTERM', stop);
}
