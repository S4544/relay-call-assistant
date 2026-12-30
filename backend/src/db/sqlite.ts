import Database from "better-sqlite3";
import fs from "node:fs";
import path from "node:path";
import type { AssistantConfig, Instruction, TranscriptTurn } from "../types.js";
import { isIntent } from "../types.js";
import type { CallPatch, NewCall, Repository, Reputation, StoredCall, User } from "./repository.js";

const SCHEMA = `
CREATE TABLE IF NOT EXISTS users (
  id TEXT PRIMARY KEY,
  phone TEXT,
  created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);
CREATE TABLE IF NOT EXISTS assistant_config (
  user_id TEXT PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
  assistant_name TEXT NOT NULL,
  user_name TEXT NOT NULL,
  greeting TEXT NOT NULL,
  voice TEXT NOT NULL,
  screen_unknown INTEGER NOT NULL,
  global_spam_mute INTEGER NOT NULL,
  relay_number TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_config_relay ON assistant_config(relay_number);
CREATE TABLE IF NOT EXISTS instructions (
  id TEXT PRIMARY KEY,
  user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  category TEXT NOT NULL,
  text TEXT NOT NULL,
  enabled INTEGER NOT NULL,
  created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
  seq INTEGER NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_instructions_user ON instructions(user_id);
CREATE TABLE IF NOT EXISTS calls (
  id TEXT PRIMARY KEY,
  user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  from_number TEXT NOT NULL,
  caller_label TEXT,
  status TEXT NOT NULL,
  intent TEXT NOT NULL,
  spam INTEGER NOT NULL DEFAULT 0,
  urgent INTEGER NOT NULL DEFAULT 0,
  started_at TEXT NOT NULL,
  duration_s INTEGER NOT NULL DEFAULT 0,
  summary TEXT,
  actions TEXT NOT NULL DEFAULT '[]',
  recording_url TEXT,
  twilio_call_sid TEXT
);
CREATE INDEX IF NOT EXISTS idx_calls_user_started ON calls(user_id, started_at DESC);
CREATE INDEX IF NOT EXISTS idx_calls_from ON calls(from_number);
CREATE TABLE IF NOT EXISTS transcript_turns (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  call_id TEXT NOT NULL REFERENCES calls(id) ON DELETE CASCADE,
  speaker TEXT NOT NULL,
  text TEXT NOT NULL,
  t_ms INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_turns_call ON transcript_turns(call_id);
CREATE TABLE IF NOT EXISTS phone_reputation (
  number TEXT PRIMARY KEY,
  spam_score REAL NOT NULL,
  label TEXT NOT NULL,
  reports INTEGER NOT NULL DEFAULT 0
);
`;

type Row = Record<string, any>;

function rowToConfig(r: Row): AssistantConfig {
  return {
    assistantName: r.assistant_name,
    userName: r.user_name,
    greeting: r.greeting,
    voice: r.voice,
    screenUnknown: !!r.screen_unknown,
    globalSpamMute: !!r.global_spam_mute,
    relayNumber: r.relay_number,
    userPhone: r.user_phone ?? "",
  };
}

function rowToInstruction(r: Row): Instruction {
  return { id: r.id, category: r.category, text: r.text, enabled: !!r.enabled };
}

function rowToCall(r: Row, transcript: TranscriptTurn[] = []): StoredCall {
  // While a call is live, report the elapsed time so the app's timer is accurate.
  const durationS =
    r.status === "ended" ? r.duration_s : Math.max(0, Math.floor((Date.now() - Date.parse(r.started_at)) / 1000));
  return {
    id: r.id,
    userId: r.user_id,
    fromNumber: r.from_number,
    callerLabel: r.caller_label ?? null,
    status: r.status,
    intent: isIntent(r.intent) ? r.intent : "unknown",
    spam: !!r.spam,
    urgent: !!r.urgent,
    startedAt: r.started_at,
    durationS,
    summary: r.summary ?? null,
    actions: safeJsonArray(r.actions),
    recordingUrl: r.recording_url ?? null,
    transcript,
    twilioCallSid: r.twilio_call_sid ?? null,
  };
}

function safeJsonArray(s: string | null): string[] {
  try {
    const v = JSON.parse(s ?? "[]");
    return Array.isArray(v) ? v.map(String) : [];
  } catch {
    return [];
  }
}

const b = (v: boolean | undefined) => (v ? 1 : 0);

export class SqliteRepository implements Repository {
  private db: Database.Database;

  constructor(file: string) {
    if (file !== ":memory:") fs.mkdirSync(path.dirname(path.resolve(file)), { recursive: true });
    this.db = new Database(file);
    this.db.pragma("journal_mode = WAL");
    this.db.pragma("foreign_keys = ON");
    this.db.exec(SCHEMA);
    try { this.db.exec("ALTER TABLE assistant_config ADD COLUMN user_phone TEXT NOT NULL DEFAULT ''"); } catch {}
    try { this.db.exec("ALTER TABLE users ADD COLUMN fcm_token TEXT"); } catch {}
  }

  async getUser(userId: string): Promise<User | null> {
    const r = this.db.prepare("SELECT id, phone FROM users WHERE id = ?").get(userId) as Row | undefined;
    return r ? { id: r.id, phone: r.phone ?? null } : null;
  }

  async createUser(user: User, c: AssistantConfig): Promise<void> {
    const tx = this.db.transaction(() => {
      this.db.prepare("INSERT INTO users (id, phone) VALUES (?, ?)").run(user.id, user.phone);
      this.db
        .prepare(
          `INSERT INTO assistant_config (user_id, assistant_name, user_name, greeting, voice, screen_unknown, global_spam_mute, relay_number, user_phone)
           VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)`,
        )
        .run(user.id, c.assistantName, c.userName, c.greeting, c.voice, b(c.screenUnknown), b(c.globalSpamMute), c.relayNumber, c.userPhone ?? "");
    });
    tx();
  }

  async getConfig(userId: string): Promise<AssistantConfig | null> {
    const r = this.db.prepare("SELECT * FROM assistant_config WHERE user_id = ?").get(userId) as Row | undefined;
    return r ? rowToConfig(r) : null;
  }

  async updateConfig(userId: string, c: AssistantConfig): Promise<AssistantConfig> {
    this.db
      .prepare(
        `UPDATE assistant_config SET assistant_name=?, user_name=?, greeting=?, voice=?, screen_unknown=?, global_spam_mute=?, relay_number=?, user_phone=?
         WHERE user_id = ?`,
      )
      .run(c.assistantName, c.userName, c.greeting, c.voice, b(c.screenUnknown), b(c.globalSpamMute), c.relayNumber, c.userPhone ?? "", userId);
    return (await this.getConfig(userId))!;
  }

  async findUserIdByRelayNumber(relayNumber: string): Promise<string | null> {
    const r = this.db.prepare("SELECT user_id FROM assistant_config WHERE relay_number = ? LIMIT 1").get(relayNumber) as
      | Row
      | undefined;
    return r?.user_id ?? null;
  }

  async saveFcmToken(userId: string, token: string): Promise<void> {
    this.db.prepare("UPDATE users SET fcm_token = ? WHERE id = ?").run(token, userId);
  }

  async getFcmToken(userId: string): Promise<string | null> {
    const r = this.db.prepare("SELECT fcm_token FROM users WHERE id = ?").get(userId) as Row | undefined;
    return r?.fcm_token ?? null;
  }

  async listInstructions(userId: string): Promise<Instruction[]> {
    return (
      this.db.prepare("SELECT * FROM instructions WHERE user_id = ? ORDER BY seq, created_at").all(userId) as Row[]
    ).map(rowToInstruction);
  }

  async getInstruction(userId: string, id: string): Promise<Instruction | null> {
    const r = this.db.prepare("SELECT * FROM instructions WHERE user_id = ? AND id = ?").get(userId, id) as Row | undefined;
    return r ? rowToInstruction(r) : null;
  }

  async createInstruction(userId: string, ins: Instruction): Promise<Instruction> {
    const seq = (this.db.prepare("SELECT COALESCE(MAX(seq), 0) + 1 AS n FROM instructions WHERE user_id = ?").get(userId) as Row).n;
    this.db
      .prepare("INSERT INTO instructions (id, user_id, category, text, enabled, seq) VALUES (?, ?, ?, ?, ?, ?)")
      .run(ins.id, userId, ins.category, ins.text, b(ins.enabled), seq);
    return (await this.getInstruction(userId, ins.id))!;
  }

  async updateInstruction(userId: string, id: string, patch: Partial<Omit<Instruction, "id">>): Promise<Instruction | null> {
    const cur = await this.getInstruction(userId, id);
    if (!cur) return null;
    const next = { ...cur, ...patch };
    this.db
      .prepare("UPDATE instructions SET category=?, text=?, enabled=? WHERE user_id=? AND id=?")
      .run(next.category, next.text, b(next.enabled), userId, id);
    return next;
  }

  async deleteInstruction(userId: string, id: string): Promise<boolean> {
    return this.db.prepare("DELETE FROM instructions WHERE user_id = ? AND id = ?").run(userId, id).changes > 0;
  }

  async listCalls(userId: string, limit = 200): Promise<StoredCall[]> {
    return (
      this.db.prepare("SELECT * FROM calls WHERE user_id = ? ORDER BY started_at DESC LIMIT ?").all(userId, limit) as Row[]
    ).map((r) => rowToCall(r));
  }

  async getCall(id: string): Promise<StoredCall | null> {
    const r = this.db.prepare("SELECT * FROM calls WHERE id = ?").get(id) as Row | undefined;
    return r ? rowToCall(r, await this.getTranscript(id)) : null;
  }

  async createCall(c: NewCall): Promise<StoredCall> {
    this.db
      .prepare(
        `INSERT INTO calls (id, user_id, from_number, caller_label, status, intent, spam, urgent, started_at, duration_s, summary, actions, recording_url, twilio_call_sid)
         VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`,
      )
      .run(
        c.id,
        c.userId,
        c.fromNumber,
        c.callerLabel ?? null,
        c.status ?? "ringing",
        c.intent ?? "unknown",
        b(c.spam),
        b(c.urgent),
        c.startedAt ?? new Date().toISOString(),
        c.durationS ?? 0,
        c.summary ?? null,
        JSON.stringify(c.actions ?? []),
        c.recordingUrl ?? null,
        c.twilioCallSid ?? null,
      );
    return (await this.getCall(c.id))!;
  }

  async updateCall(id: string, patch: CallPatch): Promise<StoredCall | null> {
    const cols: Record<string, string> = {
      callerLabel: "caller_label",
      status: "status",
      intent: "intent",
      spam: "spam",
      urgent: "urgent",
      durationS: "duration_s",
      summary: "summary",
      actions: "actions",
      recordingUrl: "recording_url",
      twilioCallSid: "twilio_call_sid",
    };
    const sets: string[] = [];
    const vals: unknown[] = [];
    for (const [k, v] of Object.entries(patch)) {
      if (v === undefined || !(k in cols)) continue;
      sets.push(`${cols[k]} = ?`);
      vals.push(typeof v === "boolean" ? b(v) : Array.isArray(v) ? JSON.stringify(v) : v);
    }
    if (sets.length) this.db.prepare(`UPDATE calls SET ${sets.join(", ")} WHERE id = ?`).run(...vals, id);
    return this.getCall(id);
  }

  async deleteCall(id: string): Promise<boolean> {
    return this.db.prepare("DELETE FROM calls WHERE id = ?").run(id).changes > 0;
  }

  async addTurn(callId: string, t: TranscriptTurn): Promise<void> {
    this.db.prepare("INSERT INTO transcript_turns (call_id, speaker, text, t_ms) VALUES (?, ?, ?, ?)").run(callId, t.speaker, t.text, t.tMs);
  }

  async getTranscript(callId: string): Promise<TranscriptTurn[]> {
    return (
      this.db.prepare("SELECT speaker, text, t_ms FROM transcript_turns WHERE call_id = ? ORDER BY t_ms, id").all(callId) as Row[]
    ).map((r) => ({ speaker: r.speaker, text: r.text, tMs: r.t_ms }));
  }

  async countCallsSince(userId: string, sinceIso: string, filter: { spam?: boolean } = {}): Promise<number> {
    let sql = "SELECT COUNT(*) AS n FROM calls WHERE user_id = ? AND started_at >= ?";
    const args: unknown[] = [userId, sinceIso];
    if (filter.spam !== undefined) {
      sql += " AND spam = ?";
      args.push(b(filter.spam));
    }
    return (this.db.prepare(sql).get(...args) as Row).n;
  }

  async countNeedAttention(userId: string, sinceIso: string): Promise<number> {
    // "Needs attention" = non-spam calls that are urgent or where the AI suggests calling back.
    return (
      this.db
        .prepare(
          `SELECT COUNT(*) AS n FROM calls WHERE user_id = ? AND started_at >= ? AND spam = 0
           AND (urgent = 1 OR actions LIKE '%"call_back"%')`,
        )
        .get(userId, sinceIso) as Row
    ).n;
  }

  async countSpamCallsFrom(fromNumber: string): Promise<number> {
    return (this.db.prepare("SELECT COUNT(*) AS n FROM calls WHERE from_number = ? AND spam = 1").get(fromNumber) as Row).n;
  }

  async lastCallerLabel(fromNumber: string): Promise<string | null> {
    const r = this.db
      .prepare("SELECT caller_label FROM calls WHERE from_number = ? AND caller_label IS NOT NULL ORDER BY started_at DESC LIMIT 1")
      .get(fromNumber) as Row | undefined;
    return r?.caller_label ?? null;
  }

  private ensureGuardiansTable() {
    this.db.exec(
      `CREATE TABLE IF NOT EXISTS guardians (
         id TEXT PRIMARY KEY,
         user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
         name TEXT NOT NULL,
         phone TEXT NOT NULL,
         relation TEXT NOT NULL,
         created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
       )`,
    );
  }

  async listGuardians(userId: string): Promise<import("../types.js").Guardian[]> {
    this.ensureGuardiansTable();
    return (this.db.prepare("SELECT id, name, phone, relation FROM guardians WHERE user_id = ? ORDER BY created_at ASC").all(userId) as Row[]).map(
      (r) => ({ id: r.id, name: r.name, phone: r.phone, relation: r.relation }),
    );
  }

  async createGuardian(userId: string, g: import("../types.js").Guardian): Promise<import("../types.js").Guardian> {
    this.ensureGuardiansTable();
    this.db.prepare("INSERT INTO guardians (id, user_id, name, phone, relation) VALUES (?, ?, ?, ?, ?)").run(g.id, userId, g.name, g.phone, g.relation);
    return g;
  }

  async deleteGuardian(userId: string, id: string): Promise<boolean> {
    this.ensureGuardiansTable();
    return this.db.prepare("DELETE FROM guardians WHERE user_id = ? AND id = ?").run(userId, id).changes > 0;
  }

  async getReputation(number: string): Promise<Reputation | null> {
    const r = this.db.prepare("SELECT * FROM phone_reputation WHERE number = ?").get(number) as Row | undefined;
    return r ? { number: r.number, spamScore: r.spam_score, label: r.label, reports: r.reports } : null;
  }

  async listReputations(limit = 30): Promise<Reputation[]> {
    return (this.db.prepare("SELECT * FROM phone_reputation ORDER BY reports DESC LIMIT ?").all(limit) as Row[]).map((r) => ({
      number: r.number,
      spamScore: r.spam_score,
      label: r.label,
      reports: r.reports,
    }));
  }

  async upsertReputation(rep: Reputation): Promise<void> {
    this.db
      .prepare(
        `INSERT INTO phone_reputation (number, spam_score, label, reports) VALUES (?, ?, ?, ?)
         ON CONFLICT(number) DO UPDATE SET spam_score=excluded.spam_score, label=excluded.label, reports=excluded.reports`,
      )
      .run(rep.number, rep.spamScore, rep.label, rep.reports);
  }

  private ensureFinanceTables() {
    this.db.exec(`
      CREATE TABLE IF NOT EXISTS transactions (
        id TEXT PRIMARY KEY,
        user_id TEXT NOT NULL,
        amount REAL NOT NULL,
        type TEXT NOT NULL,
        merchant TEXT NOT NULL,
        category TEXT NOT NULL,
        source_app TEXT NOT NULL,
        raw_text TEXT NOT NULL,
        timestamp TEXT NOT NULL
      );
      CREATE TABLE IF NOT EXISTS budgets (
        user_id TEXT PRIMARY KEY,
        monthly_budget REAL NOT NULL
      );
    `);
  }

  async listTransactions(userId: string, limit = 100): Promise<import("../types.js").Transaction[]> {
    this.ensureFinanceTables();
    return (
      this.db
        .prepare("SELECT * FROM transactions WHERE user_id = ? ORDER BY timestamp DESC LIMIT ?")
        .all(userId, limit) as Row[]
    ).map((r) => ({
      id: r.id,
      amount: Number(r.amount),
      type: r.type === "credit" ? "credit" : "debit",
      merchant: r.merchant,
      category: r.category,
      sourceApp: r.source_app,
      rawText: r.raw_text,
      timestamp: r.timestamp,
    }));
  }

  async createTransaction(userId: string, tx: import("../types.js").Transaction): Promise<import("../types.js").Transaction> {
    this.ensureFinanceTables();
    this.db
      .prepare(
        "INSERT INTO transactions (id, user_id, amount, type, merchant, category, source_app, raw_text, timestamp) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
      )
      .run(tx.id, userId, tx.amount, tx.type, tx.merchant, tx.category, tx.sourceApp, tx.rawText, tx.timestamp);
    return tx;
  }

  async deleteTransaction(userId: string, id: string): Promise<boolean> {
    this.ensureFinanceTables();
    return this.db.prepare("DELETE FROM transactions WHERE user_id = ? AND id = ?").run(userId, id).changes > 0;
  }

  async getMonthlyBudget(userId: string): Promise<number> {
    this.ensureFinanceTables();
    const r = this.db.prepare("SELECT monthly_budget FROM budgets WHERE user_id = ?").get(userId) as Row | undefined;
    return r ? Number(r.monthly_budget) : 15000;
  }

  async setMonthlyBudget(userId: string, amount: number): Promise<number> {
    this.ensureFinanceTables();
    this.db
      .prepare("INSERT INTO budgets (user_id, monthly_budget) VALUES (?, ?) ON CONFLICT(user_id) DO UPDATE SET monthly_budget = excluded.monthly_budget")
      .run(userId, amount);
    return amount;
  }

  private ensureMandatesTable() {
    this.db.exec(`
      CREATE TABLE IF NOT EXISTS mandates (
        id TEXT PRIMARY KEY,
        user_id TEXT NOT NULL,
        service_name TEXT NOT NULL,
        amount REAL NOT NULL,
        app_name TEXT NOT NULL,
        cycle TEXT NOT NULL,
        status TEXT NOT NULL,
        next_due_at TEXT NOT NULL,
        raw_text TEXT NOT NULL,
        created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
      );
    `);
  }

  async listMandates(userId: string): Promise<import("../types.js").AutoPayMandate[]> {
    this.ensureMandatesTable();
    return (this.db.prepare("SELECT * FROM mandates WHERE user_id = ? ORDER BY created_at DESC").all(userId) as Row[]).map((r) => ({
      id: r.id,
      serviceName: r.service_name,
      amount: Number(r.amount),
      appName: r.app_name,
      cycle: r.cycle,
      status: r.status === "Paused" ? "Paused" : "Active",
      nextDueAt: r.next_due_at,
      rawText: r.raw_text,
    }));
  }

  async createMandate(userId: string, m: import("../types.js").AutoPayMandate): Promise<import("../types.js").AutoPayMandate> {
    this.ensureMandatesTable();
    this.db
      .prepare("INSERT INTO mandates (id, user_id, service_name, amount, app_name, cycle, status, next_due_at, raw_text) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)")
      .run(m.id, userId, m.serviceName, m.amount, m.appName, m.cycle, m.status, m.nextDueAt, m.rawText);
    return m;
  }

  async updateMandateStatus(userId: string, id: string, status: "Active" | "Paused"): Promise<import("../types.js").AutoPayMandate | null> {
    this.ensureMandatesTable();
    const res = this.db.prepare("UPDATE mandates SET status = ? WHERE user_id = ? AND id = ?").run(status, userId, id);
    if (res.changes === 0) return null;
    const r = this.db.prepare("SELECT * FROM mandates WHERE user_id = ? AND id = ?").get(userId, id) as Row;
    return {
      id: r.id,
      serviceName: r.service_name,
      amount: Number(r.amount),
      appName: r.app_name,
      cycle: r.cycle,
      status: r.status === "Paused" ? "Paused" : "Active",
      nextDueAt: r.next_due_at,
      rawText: r.raw_text,
    };
  }

  async deleteMandate(userId: string, id: string): Promise<boolean> {
    this.ensureMandatesTable();
    return this.db.prepare("DELETE FROM mandates WHERE user_id = ? AND id = ?").run(userId, id).changes > 0;
  }

  async close(): Promise<void> {
    this.db.close();
  }
}
