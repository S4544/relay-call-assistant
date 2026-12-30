import { getApps, initializeApp, type App } from "firebase-admin/app";
import { getFirestore, type Firestore } from "firebase-admin/firestore";
import type { AssistantConfig, Instruction, TranscriptTurn } from "../types.js";
import { isIntent } from "../types.js";
import type { CallPatch, NewCall, Repository, Reputation, StoredCall, User } from "./repository.js";

export function getFirebaseAdminApp(projectId?: string): App {
  const existing = getApps();
  if (existing.length > 0) return existing[0];
  return initializeApp(projectId ? { projectId } : undefined);
}

/**
 * Cloud Firestore (Enterprise / Native) implementation of Repository.
 * Uses named database `databaseId` (e.g. "relay-db") via firebase-admin.
 */
export class FirestoreRepository implements Repository {
  private db: Firestore;

  constructor(projectId: string | undefined, databaseId: string) {
    const app = getFirebaseAdminApp(projectId);
    this.db = getFirestore(app, databaseId);
    this.db.settings({ ignoreUndefinedProperties: true });
  }

  private userDoc(userId: string) {
    return this.db.collection("users").doc(userId);
  }

  private instructionsCol(userId: string) {
    return this.userDoc(userId).collection("instructions");
  }

  private callsCol() {
    return this.db.collection("calls");
  }

  private reputationCol() {
    return this.db.collection("phoneReputation");
  }

  async getUser(userId: string): Promise<User | null> {
    const snap = await this.userDoc(userId).get();
    if (!snap.exists) return null;
    const d = snap.data()!;
    return { id: snap.id, phone: (d.phone as string | null) ?? null };
  }

  async createUser(user: User, config: AssistantConfig): Promise<void> {
    const ref = this.userDoc(user.id);
    const snap = await ref.get();
    if (snap.exists) return;
    await ref.set({
      phone: user.phone ?? null,
      config,
      createdAt: new Date().toISOString(),
    });
  }

  async getConfig(userId: string): Promise<AssistantConfig | null> {
    const snap = await this.userDoc(userId).get();
    if (!snap.exists) return null;
    return (snap.data()?.config as AssistantConfig | undefined) ?? null;
  }

  async updateConfig(userId: string, config: AssistantConfig): Promise<AssistantConfig> {
    await this.userDoc(userId).set({ config }, { merge: true });
    return config;
  }

  async findUserIdByRelayNumber(relayNumber: string): Promise<string | null> {
    if (!relayNumber) return null;
    const q = await this.db.collection("users").where("config.relayNumber", "==", relayNumber).limit(1).get();
    return q.empty ? null : q.docs[0].id;
  }

  async saveFcmToken(userId: string, token: string): Promise<void> {
    await this.userDoc(userId).set({ fcmToken: token }, { merge: true });
  }

  async getFcmToken(userId: string): Promise<string | null> {
    const snap = await this.userDoc(userId).get();
    if (!snap.exists) return null;
    return (snap.data()?.fcmToken as string | undefined) ?? null;
  }

  async listInstructions(userId: string): Promise<Instruction[]> {
    const snap = await this.instructionsCol(userId).orderBy("createdAt", "asc").get();
    return snap.docs.map((doc) => {
      const d = doc.data();
      return {
        id: doc.id,
        category: String(d.category ?? ""),
        text: String(d.text ?? ""),
        enabled: Boolean(d.enabled),
      };
    });
  }

  async getInstruction(userId: string, id: string): Promise<Instruction | null> {
    const snap = await this.instructionsCol(userId).doc(id).get();
    if (!snap.exists) return null;
    const d = snap.data()!;
    return {
      id: snap.id,
      category: String(d.category ?? ""),
      text: String(d.text ?? ""),
      enabled: Boolean(d.enabled),
    };
  }

  async createInstruction(userId: string, ins: Instruction): Promise<Instruction> {
    await this.instructionsCol(userId).doc(ins.id).set({
      category: ins.category,
      text: ins.text,
      enabled: ins.enabled,
      createdAt: new Date().toISOString(),
    });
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
    await this.instructionsCol(userId).doc(id).set(
      { category: next.category, text: next.text, enabled: next.enabled },
      { merge: true },
    );
    return next;
  }

  async deleteInstruction(userId: string, id: string): Promise<boolean> {
    const ref = this.instructionsCol(userId).doc(id);
    const snap = await ref.get();
    if (!snap.exists) return false;
    await ref.delete();
    return true;
  }

  private mapCall(id: string, d: FirebaseFirestore.DocumentData, transcript: TranscriptTurn[]): StoredCall {
    return {
      id,
      userId: String(d.userId ?? ""),
      fromNumber: String(d.fromNumber ?? ""),
      callerLabel: (d.callerLabel as string | null) ?? null,
      status: d.status ?? "ringing",
      intent: isIntent(d.intent) ? d.intent : "unknown",
      spam: Boolean(d.spam),
      urgent: Boolean(d.urgent),
      startedAt: String(d.startedAt ?? new Date().toISOString()),
      durationS: Number(d.durationS ?? 0),
      summary: (d.summary as string | null) ?? null,
      actions: Array.isArray(d.actions) ? d.actions.map(String) : [],
      recordingUrl: (d.recordingUrl as string | null) ?? null,
      twilioCallSid: (d.twilioCallSid as string | null) ?? null,
      transcript,
    };
  }

  async listCalls(userId: string, limit = 50): Promise<StoredCall[]> {
    const snap = await this.callsCol()
      .where("userId", "==", userId)
      .orderBy("startedAt", "desc")
      .limit(limit)
      .get();
    return snap.docs.map((doc) => this.mapCall(doc.id, doc.data(), []));
  }

  async getCall(id: string): Promise<StoredCall | null> {
    const snap = await this.callsCol().doc(id).get();
    if (!snap.exists) return null;
    const d = snap.data()!;
    const transcript = await this.getTranscript(id);
    return this.mapCall(snap.id, d, transcript);
  }

  async createCall(call: NewCall): Promise<StoredCall> {
    const startedAt = call.startedAt ?? new Date().toISOString();
    const docData = {
      userId: call.userId,
      fromNumber: call.fromNumber,
      callerLabel: call.callerLabel ?? null,
      status: call.status ?? "ringing",
      intent: call.intent ?? "unknown",
      spam: call.spam ?? false,
      urgent: call.urgent ?? false,
      startedAt,
      durationS: call.durationS ?? 0,
      summary: call.summary ?? null,
      actions: call.actions ?? [],
      recordingUrl: call.recordingUrl ?? null,
      twilioCallSid: call.twilioCallSid ?? null,
      transcript: [] as TranscriptTurn[],
    };
    await this.callsCol().doc(call.id).set(docData);
    void this.pruneOldCalls(call.userId).catch((err) => {
      console.warn("[firestore] pruneOldCalls failed:", (err as Error).message);
    });
    return this.mapCall(call.id, docData, []);
  }

  private async pruneOldCalls(userId: string): Promise<void> {
    const cutoffIso = new Date(Date.now() - 7 * 24 * 60 * 60 * 1000).toISOString();
    const snap = await this.callsCol()
      .where("userId", "==", userId)
      .orderBy("startedAt", "desc")
      .get();
    if (snap.empty) return;
    const toDelete = snap.docs.filter((doc, index) => {
      if (index >= 50) return true;
      const startedAt = String(doc.data().startedAt ?? "");
      return startedAt !== "" && startedAt < cutoffIso;
    });
    if (toDelete.length === 0) return;
    const batch = this.db.batch();
    for (const doc of toDelete.slice(0, 100)) {
      batch.delete(doc.ref);
    }
    await batch.commit();
  }

  async updateCall(id: string, patch: CallPatch): Promise<StoredCall | null> {
    const ref = this.callsCol().doc(id);
    const snap = await ref.get();
    if (!snap.exists) return null;
    await ref.set(patch, { merge: true });
    return this.getCall(id);
  }

  async deleteCall(id: string): Promise<boolean> {
    const ref = this.callsCol().doc(id);
    const snap = await ref.get();
    if (!snap.exists) return false;
    await ref.delete();
    return true;
  }

  async addTurn(callId: string, turn: TranscriptTurn): Promise<void> {
    const ref = this.callsCol().doc(callId);
    await this.db.runTransaction(async (tx) => {
      const snap = await tx.get(ref);
      if (!snap.exists) return;
      const cur = (snap.data()?.transcript as TranscriptTurn[] | undefined) ?? [];
      tx.update(ref, { transcript: [...cur, turn] });
    });
  }

  async getTranscript(callId: string): Promise<TranscriptTurn[]> {
    const snap = await this.callsCol().doc(callId).get();
    if (!snap.exists) return [];
    const list = snap.data()?.transcript;
    return Array.isArray(list) ? (list as TranscriptTurn[]) : [];
  }

  async countCallsSince(userId: string, sinceIso: string, filter?: { spam?: boolean }): Promise<number> {
    const snap = await this.callsCol()
      .where("userId", "==", userId)
      .where("startedAt", ">=", sinceIso)
      .get();
    if (filter?.spam === undefined) return snap.size;
    return snap.docs.filter((d) => Boolean(d.data().spam) === filter.spam).length;
  }

  async countNeedAttention(userId: string, sinceIso: string): Promise<number> {
    const snap = await this.callsCol()
      .where("userId", "==", userId)
      .where("startedAt", ">=", sinceIso)
      .get();
    return snap.docs.filter((d) => Boolean(d.data().urgent)).length;
  }

  async countSpamCallsFrom(fromNumber: string): Promise<number> {
    const snap = await this.callsCol().where("fromNumber", "==", fromNumber).get();
    return snap.docs.filter((d) => Boolean(d.data().spam)).length;
  }

  async lastCallerLabel(fromNumber: string): Promise<string | null> {
    const snap = await this.callsCol()
      .where("fromNumber", "==", fromNumber)
      .orderBy("startedAt", "desc")
      .limit(5)
      .get();
    for (const doc of snap.docs) {
      const lbl = doc.data().callerLabel;
      if (typeof lbl === "string" && lbl.trim()) return lbl;
    }
    return null;
  }

  private guardiansCol(userId: string) {
    return this.userDoc(userId).collection("guardians");
  }

  async listGuardians(userId: string): Promise<import("../types.js").Guardian[]> {
    const snap = await this.guardiansCol(userId).orderBy("createdAt", "asc").get();
    return snap.docs.map((doc) => {
      const d = doc.data();
      return {
        id: doc.id,
        name: String(d.name ?? ""),
        phone: String(d.phone ?? ""),
        relation: String(d.relation ?? "Family"),
      };
    });
  }

  async createGuardian(userId: string, g: import("../types.js").Guardian): Promise<import("../types.js").Guardian> {
    await this.guardiansCol(userId).doc(g.id).set({
      name: g.name,
      phone: g.phone,
      relation: g.relation,
      createdAt: new Date().toISOString(),
    });
    return g;
  }

  async deleteGuardian(userId: string, id: string): Promise<boolean> {
    const ref = this.guardiansCol(userId).doc(id);
    const snap = await ref.get();
    if (!snap.exists) return false;
    await ref.delete();
    return true;
  }

  async getReputation(number: string): Promise<Reputation | null> {
    const snap = await this.reputationCol().doc(encodeURIComponent(number)).get();
    if (!snap.exists) return null;
    const d = snap.data()!;
    return {
      number: String(d.number ?? number),
      spamScore: Number(d.spamScore ?? 0),
      label: String(d.label ?? ""),
      reports: Number(d.reports ?? 0),
    };
  }

  async listReputations(limit = 30): Promise<Reputation[]> {
    const snap = await this.reputationCol().orderBy("reports", "desc").limit(limit).get();
    return snap.docs.map((doc) => {
      const d = doc.data();
      return {
        number: String(d.number ?? ""),
        spamScore: Number(d.spamScore ?? 0),
        label: String(d.label ?? ""),
        reports: Number(d.reports ?? 0),
      };
    });
  }

  async upsertReputation(rep: Reputation): Promise<void> {
    await this.reputationCol().doc(encodeURIComponent(rep.number)).set(rep, { merge: true });
  }

  private transactionsCol(userId: string) {
    return this.userDoc(userId).collection("transactions");
  }

  async listTransactions(userId: string, limit = 100): Promise<import("../types.js").Transaction[]> {
    const snap = await this.transactionsCol(userId).orderBy("timestamp", "desc").limit(limit).get();
    return snap.docs.map((doc) => {
      const d = doc.data();
      return {
        id: doc.id,
        amount: Number(d.amount ?? 0),
        type: d.type === "credit" ? "credit" : "debit",
        merchant: String(d.merchant ?? "Unknown"),
        category: (d.category as import("../types.js").ExpenseCategory) ?? "Other",
        sourceApp: String(d.sourceApp ?? "Manual"),
        rawText: String(d.rawText ?? ""),
        timestamp: String(d.timestamp ?? new Date().toISOString()),
      };
    });
  }

  async createTransaction(userId: string, tx: import("../types.js").Transaction): Promise<import("../types.js").Transaction> {
    await this.transactionsCol(userId).doc(tx.id).set({
      amount: tx.amount,
      type: tx.type,
      merchant: tx.merchant,
      category: tx.category,
      sourceApp: tx.sourceApp,
      rawText: tx.rawText,
      timestamp: tx.timestamp,
    });
    return tx;
  }

  async deleteTransaction(userId: string, id: string): Promise<boolean> {
    const ref = this.transactionsCol(userId).doc(id);
    const snap = await ref.get();
    if (!snap.exists) return false;
    await ref.delete();
    return true;
  }

  async getMonthlyBudget(userId: string): Promise<number> {
    const snap = await this.userDoc(userId).get();
    const val = snap.data()?.monthlyBudget;
    return typeof val === "number" && val > 0 ? val : 15000;
  }

  async setMonthlyBudget(userId: string, amount: number): Promise<number> {
    await this.userDoc(userId).set({ monthlyBudget: amount }, { merge: true });
    return amount;
  }

  private mandatesCol(userId: string) {
    return this.userDoc(userId).collection("mandates");
  }

  async listMandates(userId: string): Promise<import("../types.js").AutoPayMandate[]> {
    const snap = await this.mandatesCol(userId).orderBy("createdAt", "desc").get();
    return snap.docs.map((doc) => {
      const d = doc.data();
      return {
        id: doc.id,
        serviceName: String(d.serviceName ?? "AutoPay"),
        amount: Number(d.amount ?? 0),
        appName: String(d.appName ?? "UPI"),
        cycle: (d.cycle as "Monthly" | "Yearly" | "Weekly") ?? "Monthly",
        status: d.status === "Paused" ? "Paused" : "Active",
        nextDueAt: String(d.nextDueAt ?? ""),
        rawText: String(d.rawText ?? ""),
      };
    });
  }

  async createMandate(userId: string, m: import("../types.js").AutoPayMandate): Promise<import("../types.js").AutoPayMandate> {
    await this.mandatesCol(userId).doc(m.id).set({
      serviceName: m.serviceName,
      amount: m.amount,
      appName: m.appName,
      cycle: m.cycle,
      status: m.status,
      nextDueAt: m.nextDueAt,
      rawText: m.rawText,
      createdAt: new Date().toISOString(),
    });
    return m;
  }

  async updateMandateStatus(userId: string, id: string, status: "Active" | "Paused"): Promise<import("../types.js").AutoPayMandate | null> {
    const ref = this.mandatesCol(userId).doc(id);
    const snap = await ref.get();
    if (!snap.exists) return null;
    await ref.set({ status }, { merge: true });
    const d = (await ref.get()).data()!;
    return {
      id,
      serviceName: String(d.serviceName ?? "AutoPay"),
      amount: Number(d.amount ?? 0),
      appName: String(d.appName ?? "UPI"),
      cycle: (d.cycle as "Monthly" | "Yearly" | "Weekly") ?? "Monthly",
      status: d.status === "Paused" ? "Paused" : "Active",
      nextDueAt: String(d.nextDueAt ?? ""),
      rawText: String(d.rawText ?? ""),
    };
  }

  async deleteMandate(userId: string, id: string): Promise<boolean> {
    const ref = this.mandatesCol(userId).doc(id);
    const snap = await ref.get();
    if (!snap.exists) return false;
    await ref.delete();
    return true;
  }

  async close(): Promise<void> {
    // Firestore Admin SDK manages its own lifecycle
  }
}
