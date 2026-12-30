import { Pool } from "pg";
import type { AssistantConfig, Instruction, TranscriptTurn } from "../types.js";
import { isIntent } from "../types.js";
import type { CallPatch, NewCall, Repository, Reputation, StoredCall, User } from "./repository.js";

const SCHEMA = `
CREATE TABLE IF NOT EXISTS users (
  id TEXT PRIMARY KEY,
  phone TEXT,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE TABLE IF NOT EXISTS assistant_config (
  user_id TEXT PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
  assistant_name TEXT NOT NULL,
  user_name TEXT NOT NULL,
  greeting TEXT NOT NULL,
  voice TEXT NOT NULL,
  screen_unknown BOOLEAN NOT NULL,
  global_spam_mute BOOLEAN NOT NULL,
  relay_number TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_config_relay ON assistant_config(relay_number);
CREATE TABLE IF NOT EXISTS instructions (
  id TEXT PRIMARY KEY,
  user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  category TEXT NOT NULL,
  text TEXT NOT NULL,
  enabled BOOLEAN NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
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
  spam BOOLEAN NOT NULL DEFAULT FALSE,
  urgent BOOLEAN NOT NULL DEFAULT FALSE,
  started_at TEXT NOT NULL,
  duration_s INTEGER NOT NULL DEFAULT 0,
  summary TEXT,
  actions JSONB NOT NULL DEFAULT '[]'::jsonb,
  recording_url TEXT,
  twilio_call_sid TEXT
);
CREATE INDEX IF NOT EXISTS idx_calls_user_started ON calls(user_id, started_at DESC);
CREATE TABLE IF NOT EXISTS transcript_turns (
  id BIGSERIAL PRIMARY KEY,
  call_id TEXT NOT NULL REFERENCES calls(id) ON DELETE CASCADE,
  speaker TEXT NOT NULL,
  text TEXT NOT NULL,
  t_ms INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_turns_call ON transcript_turns(call_id, id);
CREATE TABLE IF NOT EXISTS phone_reputation (
  number TEXT PRIMARY KEY,
  spam_score DOUBLE PRECISION NOT NULL,
  label TEXT NOT NULL,
  reports INTEGER NOT NULL DEFAULT 0
);
`;

/**
 * PostgreSQL / Supabase implementation of Repository.
 * Works with any `DATABASE_URL` (Supabase, Neon, Render Postgres, Cloud SQL).
 */
export class PostgresRepository implements Repository {
  private pool: Pool;
  private ready: Promise<void>;

  constructor(connectionString: string) {
    const needsSsl = !connectionString.includes("localhost") && !connectionString.includes("127.0.0.1");
    this.pool = new Pool({
      connectionString,
      ssl: needsSsl ? { rejectUnauthorized: false } : undefined,
    });
    this.ready = this.pool.query(SCHEMA).then(() => undefined);
  }

  private async q<T = any>(sql: string, params: unknown[] = []): Promise<T[]> {
    await this.ready;
    const res = await this.pool.query(sql, params);
    return res.rows as T[];
  }

  async getUser(userId: string): Promise<User | null> {
    const rows = await this.q<{ id: string; phone: string | null }>("SELECT id, phone FROM users WHERE id = $1", [userId]);
    return rows[0] ?? null;
  }

  async createUser(user: User, config: AssistantConfig): Promise<void> {
    await this.q("INSERT INTO users (id, phone) VALUES ($1, $2) ON CONFLICT (id) DO NOTHING", [user.id, user.phone]);
    await this.q(
      `INSERT INTO assistant_config (user_id, assistant_name, user_name, greeting, voice, screen_unknown, global_spam_mute, relay_number)
       VALUES ($1, $2, $3, $4, $5, $6, $7, $8)
       ON CONFLICT (user_id) DO NOTHING`,
      [user.id, config.assistantName, config.userName, config.greeting, config.voice, config.screenUnknown, config.globalSpamMute, config.relayNumber],
    );
  }

  async getConfig(userId: string): Promise<AssistantConfig | null> {
    const rows = await this.q<any>("SELECT * FROM assistant_config WHERE user_id = $1", [userId]);
    const r = rows[0];
    if (!r) return null;
    return {
      assistantName: r.assistant_name,
      userName: r.user_name,
      greeting: r.greeting,
      voice: r.voice,
      screenUnknown: Boolean(r.screen_unknown),
      globalSpamMute: Boolean(r.global_spam_mute),
      relayNumber: r.relay_number,
    };
  }

  async updateConfig(userId: string, config: AssistantConfig): Promise<AssistantConfig> {
    await this.q(
      `UPDATE assistant_config
       SET assistant_name = $1, user_name = $2, greeting = $3, voice = $4, screen_unknown = $5, global_spam_mute = $6, relay_number = $7
       WHERE user_id = $8`,
      [config.assistantName, config.userName, config.greeting, config.voice, config.screenUnknown, config.globalSpamMute, config.relayNumber, userId],
    );
    return (await this.getConfig(userId))!;
  }

  async findUserIdByRelayNumber(relayNumber: string): Promise<string | null> {
    const rows = await this.q<{ user_id: string }>("SELECT user_id FROM assistant_config WHERE relay_number = $1 LIMIT 1", [relayNumber]);
    return rows[0]?.user_id ?? null;
  }

  async saveFcmToken(userId: string, token: string): Promise<void> {
    await this.q("ALTER TABLE users ADD COLUMN IF NOT EXISTS fcm_token TEXT", []);
    await this.q("UPDATE users SET fcm_token = $1 WHERE id = $2", [token, userId]);
  }

  async getFcmToken(userId: string): Promise<string | null> {
    await this.q("ALTER TABLE users ADD COLUMN IF NOT EXISTS fcm_token TEXT", []);
    const rows = await this.q<{ fcm_token: string | null }>("SELECT fcm_token FROM users WHERE id = $1", [userId]);
    return rows[0]?.fcm_token ?? null;
  }

  async listInstructions(userId: string): Promise<Instruction[]> {
    const rows = await this.q<any>("SELECT id, category, text, enabled FROM instructions WHERE user_id = $1 ORDER BY created_at ASC, seq ASC", [userId]);
    return rows.map((r) => ({ id: r.id, category: r.category, text: r.text, enabled: Boolean(r.enabled) }));
  }

  async getInstruction(userId: string, id: string): Promise<Instruction | null> {
    const rows = await this.q<any>("SELECT id, category, text, enabled FROM instructions WHERE user_id = $1 AND id = $2", [userId, id]);
    const r = rows[0];
    return r ? { id: r.id, category: r.category, text: r.text, enabled: Boolean(r.enabled) } : null;
  }

  async createInstruction(userId: string, ins: Instruction): Promise<Instruction> {
    await this.q(
      "INSERT INTO instructions (id, user_id, category, text, enabled) VALUES ($1, $2, $3, $4, $5)",
      [ins.id, userId, ins.category, ins.text, ins.enabled],
    );
    return ins;
  }

  async updateInstruction(userId: string, id: string, patch: Partial<Omit<Instruction, "id">>): Promise<Instruction | null> {
    const cur = await this.getInstruction(userId, id);
    if (!cur) return null;
    const next: Instruction = {
      id,
      category: patch.category ?? cur.category,
      text: patch.text ?? cur.text,
      enabled: patch.enabled ?? cur.enabled,
    };
    await this.q(
      "UPDATE instructions SET category = $1, text = $2, enabled = $3 WHERE user_id = $4 AND id = $5",
      [next.category, next.text, next.enabled, userId, id],
    );
    return next;
  }

  async deleteInstruction(userId: string, id: string): Promise<boolean> {
    await this.ready;
    const res = await this.pool.query("DELETE FROM instructions WHERE user_id = $1 AND id = $2", [userId, id]);
    return (res.rowCount ?? 0) > 0;
  }

  private mapCall(r: any, transcript: TranscriptTurn[]): StoredCall {
    return {
      id: r.id,
      userId: r.user_id,
      fromNumber: r.from_number,
      callerLabel: r.caller_label ?? null,
      status: r.status,
      intent: isIntent(r.intent) ? r.intent : "unknown",
      spam: Boolean(r.spam),
      urgent: Boolean(r.urgent),
      startedAt: r.started_at,
      durationS: Number(r.duration_s ?? 0),
      summary: r.summary ?? null,
      actions: Array.isArray(r.actions) ? r.actions : [],
      recordingUrl: r.recording_url ?? null,
      twilioCallSid: r.twilio_call_sid ?? null,
      transcript,
    };
  }

  async listCalls(userId: string, limit = 50): Promise<StoredCall[]> {
    const rows = await this.q<any>("SELECT * FROM calls WHERE user_id = $1 ORDER BY started_at DESC LIMIT $2", [userId, limit]);
    return rows.map((r) => this.mapCall(r, []));
  }

  async getCall(id: string): Promise<StoredCall | null> {
    const rows = await this.q<any>("SELECT * FROM calls WHERE id = $1", [id]);
    const r = rows[0];
    if (!r) return null;
    const transcript = await this.getTranscript(id);
    return this.mapCall(r, transcript);
  }

  async createCall(call: NewCall): Promise<StoredCall> {
    const startedAt = call.startedAt ?? new Date().toISOString();
    await this.q(
      `INSERT INTO calls (id, user_id, from_number, caller_label, status, intent, spam, urgent, started_at, duration_s, summary, actions, recording_url, twilio_call_sid)
       VALUES ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10, $11, $12::jsonb, $13, $14)`,
      [
        call.id,
        call.userId,
        call.fromNumber,
        call.callerLabel ?? null,
        call.status ?? "ringing",
        call.intent ?? "unknown",
        call.spam ?? false,
        call.urgent ?? false,
        startedAt,
        call.durationS ?? 0,
        call.summary ?? null,
        JSON.stringify(call.actions ?? []),
        call.recordingUrl ?? null,
        call.twilioCallSid ?? null,
      ],
    );
    return (await this.getCall(call.id))!;
  }

  async updateCall(id: string, patch: CallPatch): Promise<StoredCall | null> {
    const cur = await this.getCall(id);
    if (!cur) return null;
    const next = {
      callerLabel: patch.callerLabel !== undefined ? patch.callerLabel : cur.callerLabel,
      status: patch.status ?? cur.status,
      intent: patch.intent ?? cur.intent,
      spam: patch.spam ?? cur.spam,
      urgent: patch.urgent ?? cur.urgent,
      durationS: patch.durationS ?? cur.durationS,
      summary: patch.summary !== undefined ? patch.summary : cur.summary,
      actions: patch.actions ?? cur.actions,
      recordingUrl: patch.recordingUrl !== undefined ? patch.recordingUrl : cur.recordingUrl,
      twilioCallSid: patch.twilioCallSid !== undefined ? patch.twilioCallSid : cur.twilioCallSid,
    };
    await this.q(
      `UPDATE calls
       SET caller_label = $1, status = $2, intent = $3, spam = $4, urgent = $5, duration_s = $6, summary = $7, actions = $8::jsonb, recording_url = $9, twilio_call_sid = $10
       WHERE id = $11`,
      [
        next.callerLabel,
        next.status,
        next.intent,
        next.spam,
        next.urgent,
        next.durationS,
        next.summary,
        JSON.stringify(next.actions),
        next.recordingUrl,
        next.twilioCallSid,
        id,
      ],
    );
    return this.getCall(id);
  }

  async deleteCall(id: string): Promise<boolean> {
    await this.ready;
    const res = await this.pool.query("DELETE FROM calls WHERE id = $1", [id]);
    return (res.rowCount ?? 0) > 0;
  }

  async addTurn(callId: string, turn: TranscriptTurn): Promise<void> {
    await this.q("INSERT INTO transcript_turns (call_id, speaker, text, t_ms) VALUES ($1, $2, $3, $4)", [
      callId,
      turn.speaker,
      turn.text,
      turn.tMs,
    ]);
  }

  async getTranscript(callId: string): Promise<TranscriptTurn[]> {
    const rows = await this.q<any>("SELECT speaker, text, t_ms FROM transcript_turns WHERE call_id = $1 ORDER BY id ASC", [callId]);
    return rows.map((r) => ({ speaker: r.speaker, text: r.text, tMs: Number(r.t_ms) }));
  }

  async countCallsSince(userId: string, sinceIso: string, filter?: { spam?: boolean }): Promise<number> {
    const rows =
      filter?.spam !== undefined
        ? await this.q<{ count: string }>(
            "SELECT COUNT(*) AS count FROM calls WHERE user_id = $1 AND started_at >= $2 AND spam = $3",
            [userId, sinceIso, filter.spam],
          )
        : await this.q<{ count: string }>("SELECT COUNT(*) AS count FROM calls WHERE user_id = $1 AND started_at >= $2", [
            userId,
            sinceIso,
          ]);
    return Number(rows[0]?.count ?? 0);
  }

  async countNeedAttention(userId: string, sinceIso: string): Promise<number> {
    const rows = await this.q<{ count: string }>(
      "SELECT COUNT(*) AS count FROM calls WHERE user_id = $1 AND started_at >= $2 AND urgent = TRUE",
      [userId, sinceIso],
    );
    return Number(rows[0]?.count ?? 0);
  }

  async countSpamCallsFrom(fromNumber: string): Promise<number> {
    const rows = await this.q<{ count: string }>("SELECT COUNT(*) AS count FROM calls WHERE from_number = $1 AND spam = TRUE", [
      fromNumber,
    ]);
    return Number(rows[0]?.count ?? 0);
  }

  async lastCallerLabel(fromNumber: string): Promise<string | null> {
    const rows = await this.q<{ caller_label: string | null }>(
      "SELECT caller_label FROM calls WHERE from_number = $1 AND caller_label IS NOT NULL ORDER BY started_at DESC LIMIT 1",
      [fromNumber],
    );
    return rows[0]?.caller_label ?? null;
  }

  private async ensureGuardiansTable() {
    await this.q(
      `CREATE TABLE IF NOT EXISTS guardians (
         id TEXT PRIMARY KEY,
         user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
         name TEXT NOT NULL,
         phone TEXT NOT NULL,
         relation TEXT NOT NULL,
         created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
       )`,
      [],
    );
  }

  async listGuardians(userId: string): Promise<import("../types.js").Guardian[]> {
    await this.ensureGuardiansTable();
    const rows = await this.q<any>("SELECT id, name, phone, relation FROM guardians WHERE user_id = $1 ORDER BY created_at ASC", [userId]);
    return rows.map((r) => ({ id: r.id, name: r.name, phone: r.phone, relation: r.relation }));
  }

  async createGuardian(userId: string, g: import("../types.js").Guardian): Promise<import("../types.js").Guardian> {
    await this.ensureGuardiansTable();
    await this.q("INSERT INTO guardians (id, user_id, name, phone, relation) VALUES ($1, $2, $3, $4, $5)", [
      g.id,
      userId,
      g.name,
      g.phone,
      g.relation,
    ]);
    return g;
  }

  async deleteGuardian(userId: string, id: string): Promise<boolean> {
    await this.ensureGuardiansTable();
    const res = await this.pool.query("DELETE FROM guardians WHERE user_id = $1 AND id = $2", [userId, id]);
    return (res.rowCount ?? 0) > 0;
  }

  async getReputation(number: string): Promise<Reputation | null> {
    const rows = await this.q<any>("SELECT number, spam_score, label, reports FROM phone_reputation WHERE number = $1", [number]);
    const r = rows[0];
    return r ? { number: r.number, spamScore: Number(r.spam_score), label: r.label, reports: Number(r.reports) } : null;
  }

  async listReputations(limit = 30): Promise<Reputation[]> {
    const rows = await this.q<any>("SELECT number, spam_score, label, reports FROM phone_reputation ORDER BY reports DESC LIMIT $1", [limit]);
    return rows.map((r) => ({
      number: r.number,
      spamScore: Number(r.spam_score),
      label: r.label,
      reports: Number(r.reports),
    }));
  }

  async upsertReputation(rep: Reputation): Promise<void> {
    await this.q(
      `INSERT INTO phone_reputation (number, spam_score, label, reports)
       VALUES ($1, $2, $3, $4)
       ON CONFLICT (number) DO UPDATE SET spam_score = EXCLUDED.spam_score, label = EXCLUDED.label, reports = EXCLUDED.reports`,
      [rep.number, rep.spamScore, rep.label, rep.reports],
    );
  }

  private async ensureFinanceTables(): Promise<void> {
    await this.q(`
      CREATE TABLE IF NOT EXISTS transactions (
        id TEXT PRIMARY KEY,
        user_id TEXT NOT NULL,
        amount DOUBLE PRECISION NOT NULL,
        type TEXT NOT NULL,
        merchant TEXT NOT NULL,
        category TEXT NOT NULL,
        source_app TEXT NOT NULL,
        raw_text TEXT NOT NULL,
        timestamp TIMESTAMPTZ NOT NULL
      );
      CREATE TABLE IF NOT EXISTS budgets (
        user_id TEXT PRIMARY KEY,
        monthly_budget DOUBLE PRECISION NOT NULL
      );
    `);
  }

  async listTransactions(userId: string, limit = 100): Promise<import("../types.js").Transaction[]> {
    await this.ensureFinanceTables();
    const rows = await this.q<any>(
      "SELECT id, amount, type, merchant, category, source_app, raw_text, timestamp FROM transactions WHERE user_id = $1 ORDER BY timestamp DESC LIMIT $2",
      [userId, limit],
    );
    return rows.map((r) => ({
      id: r.id,
      amount: Number(r.amount),
      type: r.type === "credit" ? "credit" : "debit",
      merchant: r.merchant,
      category: r.category,
      sourceApp: r.source_app,
      rawText: r.raw_text,
      timestamp: new Date(r.timestamp).toISOString(),
    }));
  }

  async createTransaction(userId: string, tx: import("../types.js").Transaction): Promise<import("../types.js").Transaction> {
    await this.ensureFinanceTables();
    await this.q(
      "INSERT INTO transactions (id, user_id, amount, type, merchant, category, source_app, raw_text, timestamp) VALUES ($1, $2, $3, $4, $5, $6, $7, $8, $9)",
      [tx.id, userId, tx.amount, tx.type, tx.merchant, tx.category, tx.sourceApp, tx.rawText, tx.timestamp],
    );
    return tx;
  }

  async deleteTransaction(userId: string, id: string): Promise<boolean> {
    await this.ensureFinanceTables();
    const res = await this.pool.query("DELETE FROM transactions WHERE user_id = $1 AND id = $2", [userId, id]);
    return (res.rowCount ?? 0) > 0;
  }

  async getMonthlyBudget(userId: string): Promise<number> {
    await this.ensureFinanceTables();
    const rows = await this.q<any>("SELECT monthly_budget FROM budgets WHERE user_id = $1", [userId]);
    return rows[0] ? Number(rows[0].monthly_budget) : 15000;
  }

  async setMonthlyBudget(userId: string, amount: number): Promise<number> {
    await this.ensureFinanceTables();
    await this.q(
      "INSERT INTO budgets (user_id, monthly_budget) VALUES ($1, $2) ON CONFLICT (user_id) DO UPDATE SET monthly_budget = EXCLUDED.monthly_budget",
      [userId, amount],
    );
    return amount;
  }

  private async ensureMandatesTable(): Promise<void> {
    await this.q(`
      CREATE TABLE IF NOT EXISTS mandates (
        id TEXT PRIMARY KEY,
        user_id TEXT NOT NULL,
        service_name TEXT NOT NULL,
        amount DOUBLE PRECISION NOT NULL,
        app_name TEXT NOT NULL,
        cycle TEXT NOT NULL,
        status TEXT NOT NULL,
        next_due_at TEXT NOT NULL,
        raw_text TEXT NOT NULL,
        created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
      );
    `);
  }

  async listMandates(userId: string): Promise<import("../types.js").AutoPayMandate[]> {
    await this.ensureMandatesTable();
    const rows = await this.q<any>("SELECT * FROM mandates WHERE user_id = $1 ORDER BY created_at DESC", [userId]);
    return rows.map((r) => ({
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
    await this.ensureMandatesTable();
    await this.q(
      "INSERT INTO mandates (id, user_id, service_name, amount, app_name, cycle, status, next_due_at, raw_text) VALUES ($1, $2, $3, $4, $5, $6, $7, $8, $9)",
      [m.id, userId, m.serviceName, m.amount, m.appName, m.cycle, m.status, m.nextDueAt, m.rawText],
    );
    return m;
  }

  async updateMandateStatus(userId: string, id: string, status: "Active" | "Paused"): Promise<import("../types.js").AutoPayMandate | null> {
    await this.ensureMandatesTable();
    const rows = await this.q<any>("UPDATE mandates SET status = $1 WHERE user_id = $2 AND id = $3 RETURNING *", [status, userId, id]);
    const r = rows[0];
    if (!r) return null;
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
    await this.ensureMandatesTable();
    const res = await this.pool.query("DELETE FROM mandates WHERE user_id = $1 AND id = $2", [userId, id]);
    return (res.rowCount ?? 0) > 0;
  }

  async close(): Promise<void> {
    await this.pool.end();
  }
}
