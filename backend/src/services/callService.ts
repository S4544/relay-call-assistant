import { randomUUID } from "node:crypto";
import { getMessaging } from "firebase-admin/messaging";
import { getFirebaseAdminApp } from "../db/firestore.js";
import type { Repository, StoredCall } from "../db/repository.js";
import type { Hub } from "../hub.js";
import type { Call, CallStatus, CallSummary, Intent, Speaker, TranscriptTurn } from "../types.js";
import { summarizeCall, type SummaryInput } from "./summary.js";

/**
 * Something that is driving a live call (the simulator or the Twilio↔OpenAI
 * bridge). The REST layer talks to it through CallService.
 */
export interface CallController {
  /** Have the assistant say `text` to the caller on the user's behalf. */
  reply(text: string): Promise<void>;
  /** User takes over. Returns the contract's join response. */
  join(): Promise<{ mode: "conference"; dialIn?: string }>;
  /** Hang up / finish the call. */
  end(): Promise<void>;
}

export class CallError extends Error {
  constructor(
    public statusCode: number,
    message: string,
  ) {
    super(message);
  }
}

export function toPublicCall(c: StoredCall, includeTranscript = true): Call {
  const { userId: _u, twilioCallSid: _t, ...pub } = c;
  return { ...pub, transcript: includeTranscript ? pub.transcript : [] };
}

/**
 * Domain service for call lifecycle. Every mutation is persisted and then
 * broadcast to the owning user's WebSocket clients.
 */
export class CallService {
  private controllers = new Map<string, CallController>();
  private finishing = new Map<string, Promise<Call | null>>();

  constructor(
    private repo: Repository,
    private hub: Hub,
    private summaryOpts: { apiKey?: string; model: string; geminiApiKey?: string; geminiModel?: string; firebaseProjectId?: string },
  ) {}

  register(callId: string, ctrl: CallController): void {
    this.controllers.set(callId, ctrl);
  }

  unregister(callId: string): void {
    this.controllers.delete(callId);
  }

  hasController(callId: string): boolean {
    return this.controllers.has(callId);
  }

  async start(p: { userId: string; fromNumber: string; callerLabel?: string | null; twilioCallSid?: string | null; id?: string }): Promise<Call> {
    const stored = await this.repo.createCall({
      id: p.id ?? randomUUID(),
      userId: p.userId,
      fromNumber: p.fromNumber,
      callerLabel: p.callerLabel ?? null,
      status: "ringing",
      twilioCallSid: p.twilioCallSid ?? null,
    });
    const call = toPublicCall(stored);
    this.hub.broadcast(p.userId, { type: "call_started", call });
    void this.sendFcmCallAlert(p.userId, call);
    return call;
  }

  private async sendFcmCallAlert(userId: string, call: Call): Promise<void> {
    if (!this.summaryOpts.firebaseProjectId) return;
    try {
      const token = await this.repo.getFcmToken(userId);
      if (!token) return;
      await getMessaging(getFirebaseAdminApp(this.summaryOpts.firebaseProjectId)).send({
        token,
        android: { priority: "high" },
        data: {
          type: "call_started",
          callId: call.id,
          fromNumber: call.fromNumber,
          callerLabel: call.callerLabel ?? "",
        },
      });
    } catch (err) {
      console.warn("[fcm] push failed:", (err as Error).message);
    }
  }

  async get(callId: string): Promise<StoredCall | null> {
    return this.repo.getCall(callId);
  }

  async setStatus(callId: string, status: CallStatus): Promise<Call | null> {
    return this.update(callId, { status });
  }

  async update(callId: string, patch: Parameters<Repository["updateCall"]>[1]): Promise<Call | null> {
    const stored = await this.repo.updateCall(callId, patch);
    if (!stored) return null;
    const call = toPublicCall(stored);
    this.hub.broadcast(stored.userId, { type: "call_updated", call });
    return call;
  }

  async addTurn(callId: string, speaker: Speaker, text: string, tMs?: number): Promise<TranscriptTurn | null> {
    const stored = await this.repo.getCall(callId);
    if (!stored || !text.trim()) return null;
    const turn: TranscriptTurn = {
      speaker,
      text: text.trim(),
      tMs: tMs ?? Math.max(0, Date.now() - Date.parse(stored.startedAt)),
    };
    await this.repo.addTurn(callId, turn);
    this.hub.broadcast(stored.userId, { type: "transcript", callId, turn });
    return turn;
  }

  async setIntent(callId: string, intent: Intent, reason: string, extra: { callerLabel?: string | null; urgent?: boolean } = {}): Promise<Call | null> {
    const stored = await this.repo.getCall(callId);
    if (!stored) return null;
    this.hub.broadcast(stored.userId, { type: "intent", callId, intent, reason });
    return this.update(callId, {
      intent,
      spam: intent === "spam",
      ...(extra.callerLabel !== undefined ? { callerLabel: extra.callerLabel } : {}),
      ...(extra.urgent !== undefined ? { urgent: extra.urgent } : {}),
    });
  }

  /**
   * Finalise a call: compute (or accept) the summary, persist, broadcast
   * call_ended. Idempotent — concurrent/duplicate calls share one result.
   */
  async finish(callId: string, opts: { summary?: CallSummary; hints?: SummaryInput["hints"] } = {}): Promise<Call | null> {
    const existing = this.finishing.get(callId);
    if (existing) return existing;
    const p = this.doFinish(callId, opts);
    this.finishing.set(callId, p);
    try {
      return await p;
    } finally {
      // keep the entry briefly so racing callers still dedupe
      setTimeout(() => this.finishing.delete(callId), 5_000).unref?.();
    }
  }

  private async doFinish(callId: string, opts: { summary?: CallSummary; hints?: SummaryInput["hints"] }): Promise<Call | null> {
    this.unregister(callId);
    const stored = await this.repo.getCall(callId);
    if (!stored) return null;
    if (stored.status === "ended") return toPublicCall(stored);
    const config = await this.repo.getConfig(stored.userId);
    const hints = { intent: stored.intent, urgent: stored.urgent, callerLabel: stored.callerLabel, ...opts.hints };
    const s =
      opts.summary ??
      (await summarizeCall(
        { transcript: stored.transcript, config: config!, hints },
        {
          apiKey: this.summaryOpts.apiKey,
          model: this.summaryOpts.model,
          geminiApiKey: this.summaryOpts.geminiApiKey,
          geminiModel: this.summaryOpts.geminiModel,
        },
      ));
    const durationS = Math.max(0, Math.round((Date.now() - Date.parse(stored.startedAt)) / 1000));
    const updated = await this.repo.updateCall(callId, {
      status: "ended",
      durationS,
      summary: s.summary,
      intent: s.intent,
      spam: s.spam || s.intent === "spam",
      urgent: s.urgent || stored.urgent,
      actions: s.actions,
      callerLabel: stored.callerLabel ?? s.callerLabel,
    });
    const call = toPublicCall(updated!);
    this.hub.broadcast(stored.userId, { type: "call_ended", call });
    return call;
  }

  // ---- user actions (REST) ----

  private async requireLive(userId: string, callId: string): Promise<{ stored: StoredCall; ctrl: CallController }> {
    const stored = await this.repo.getCall(callId);
    if (!stored || stored.userId !== userId) throw new CallError(404, "call not found");
    const ctrl = this.controllers.get(callId);
    if (stored.status === "ended" || !ctrl) throw new CallError(409, "call is not live");
    return { stored, ctrl };
  }

  async reply(userId: string, callId: string, text: string): Promise<void> {
    const { ctrl } = await this.requireLive(userId, callId);
    await ctrl.reply(text);
  }

  async join(userId: string, callId: string): Promise<{ mode: "conference"; dialIn?: string }> {
    const { ctrl } = await this.requireLive(userId, callId);
    const res = await ctrl.join();
    await this.setStatus(callId, "user_joined");
    return res;
  }

  async end(userId: string, callId: string): Promise<void> {
    const stored = await this.repo.getCall(callId);
    if (!stored || stored.userId !== userId) throw new CallError(404, "call not found");
    if (stored.status === "ended") return;
    const ctrl = this.controllers.get(callId);
    if (ctrl) await ctrl.end();
    // Controllers normally call finish() themselves; this is a safety net.
    await this.finish(callId);
  }
}
