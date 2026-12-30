import type { AssistantConfig, Call, CallStatus, Instruction, Intent, TranscriptTurn } from "../types.js";

/**
 * Storage abstraction. Every method is async so a Postgres (or any remote DB)
 * implementation can be dropped in without touching callers. The SQLite
 * implementation lives in ./sqlite.ts.
 */
export interface NewCall {
  id: string;
  userId: string;
  fromNumber: string;
  callerLabel?: string | null;
  status?: CallStatus;
  intent?: Intent;
  spam?: boolean;
  urgent?: boolean;
  startedAt?: string;
  durationS?: number;
  summary?: string | null;
  actions?: string[];
  recordingUrl?: string | null;
  twilioCallSid?: string | null;
}

export type CallPatch = Partial<
  Pick<Call, "callerLabel" | "status" | "intent" | "spam" | "urgent" | "durationS" | "summary" | "actions" | "recordingUrl">
> & { twilioCallSid?: string | null };

export interface StoredCall extends Call {
  userId: string;
  twilioCallSid: string | null;
}

export interface Reputation {
  number: string;
  spamScore: number;
  label: string;
  reports: number;
}

export interface User {
  id: string;
  phone: string | null;
}

export interface Repository {
  // users & config
  getUser(userId: string): Promise<User | null>;
  createUser(user: User, config: AssistantConfig): Promise<void>;
  getConfig(userId: string): Promise<AssistantConfig | null>;
  updateConfig(userId: string, config: AssistantConfig): Promise<AssistantConfig>;
  findUserIdByRelayNumber(relayNumber: string): Promise<string | null>;
  saveFcmToken(userId: string, token: string): Promise<void>;
  getFcmToken(userId: string): Promise<string | null>;

  // instructions
  listInstructions(userId: string): Promise<Instruction[]>;
  getInstruction(userId: string, id: string): Promise<Instruction | null>;
  createInstruction(userId: string, ins: Instruction): Promise<Instruction>;
  updateInstruction(userId: string, id: string, patch: Partial<Omit<Instruction, "id">>): Promise<Instruction | null>;
  deleteInstruction(userId: string, id: string): Promise<boolean>;

  // calls
  listCalls(userId: string, limit?: number): Promise<StoredCall[]>;
  getCall(id: string): Promise<StoredCall | null>;
  createCall(call: NewCall): Promise<StoredCall>;
  updateCall(id: string, patch: CallPatch): Promise<StoredCall | null>;
  deleteCall(id: string): Promise<boolean>;
  addTurn(callId: string, turn: TranscriptTurn): Promise<void>;
  getTranscript(callId: string): Promise<TranscriptTurn[]>;
  countCallsSince(userId: string, sinceIso: string, filter?: { spam?: boolean }): Promise<number>;
  countNeedAttention(userId: string, sinceIso: string): Promise<number>;
  countSpamCallsFrom(fromNumber: string): Promise<number>;
  lastCallerLabel(fromNumber: string): Promise<string | null>;

  // guardians (family protection)
  listGuardians(userId: string): Promise<import("../types.js").Guardian[]>;
  createGuardian(userId: string, g: import("../types.js").Guardian): Promise<import("../types.js").Guardian>;
  deleteGuardian(userId: string, id: string): Promise<boolean>;

  // reputation
  getReputation(number: string): Promise<Reputation | null>;
  listReputations(limit?: number): Promise<Reputation[]>;
  upsertReputation(rep: Reputation): Promise<void>;

  // UPI & expense tracker
  listTransactions(userId: string, limit?: number): Promise<import("../types.js").Transaction[]>;
  createTransaction(userId: string, tx: import("../types.js").Transaction): Promise<import("../types.js").Transaction>;
  deleteTransaction(userId: string, id: string): Promise<boolean>;
  getMonthlyBudget(userId: string): Promise<number>;
  setMonthlyBudget(userId: string, amount: number): Promise<number>;

  // AutoPay mandates & recurring bills
  listMandates(userId: string): Promise<import("../types.js").AutoPayMandate[]>;
  createMandate(userId: string, m: import("../types.js").AutoPayMandate): Promise<import("../types.js").AutoPayMandate>;
  updateMandateStatus(userId: string, id: string, status: "Active" | "Paused"): Promise<import("../types.js").AutoPayMandate | null>;
  deleteMandate(userId: string, id: string): Promise<boolean>;

  close(): Promise<void>;
}
