// Shared domain types. These mirror API_CONTRACT.md exactly — do not rename fields.

export const INTENTS = ["delivery", "spam", "marketing", "medical", "bank", "personal", "business", "unknown"] as const;
export type Intent = (typeof INTENTS)[number];

export const CALL_STATUSES = ["ringing", "ai_active", "user_joined", "ended"] as const;
export type CallStatus = (typeof CALL_STATUSES)[number];

export type Speaker = "caller" | "assistant" | "user";

export interface TranscriptTurn {
  speaker: Speaker;
  text: string;
  tMs: number;
}

export interface Call {
  id: string;
  fromNumber: string;
  callerLabel: string | null;
  status: CallStatus;
  intent: Intent;
  spam: boolean;
  urgent: boolean;
  startedAt: string; // ISO
  durationS: number;
  summary: string | null;
  actions: string[]; // e.g. "call_back", "add_to_calendar", "text_reply"
  recordingUrl: string | null;
  transcript: TranscriptTurn[];
}

export interface Instruction {
  id: string;
  category: string;
  text: string;
  enabled: boolean;
}

export interface Guardian {
  id: string;
  name: string;
  phone: string;
  relation: string;
}

export interface ScamReport {
  number: string;
  spamScore: number;
  label: string;
  reports: number;
}

export interface AssistantConfig {
  assistantName: string;
  userName: string;
  greeting: string;
  voice: string;
  screenUnknown: boolean;
  globalSpamMute: boolean;
  relayNumber: string;
  userPhone?: string;
}

export interface Stats {
  screenedToday: number;
  spamBlockedToday: number;
  needAttention: number;
}

/** Server → client WebSocket messages. */
export type WsMessage =
  | { type: "call_started"; call: Call }
  | { type: "transcript"; callId: string; turn: TranscriptTurn }
  | { type: "intent"; callId: string; intent: Intent; reason: string }
  | { type: "call_updated"; call: Call }
  | { type: "call_ended"; call: Call };

/** Result of the post-call summarizer. */
export interface CallSummary {
  summary: string;
  intent: Intent;
  urgent: boolean;
  spam: boolean;
  actions: string[];
  callerLabel: string | null;
}

export function isIntent(v: unknown): v is Intent {
  return typeof v === "string" && (INTENTS as readonly string[]).includes(v);
}

export type TransactionType = "debit" | "credit";
export type ExpenseCategory = "Food" | "Travel" | "Shopping" | "Bills" | "Transfers" | "Other";

export interface Transaction {
  id: string;
  amount: number;
  type: TransactionType;
  merchant: string;
  category: ExpenseCategory;
  sourceApp: string;
  rawText: string;
  timestamp: string;
}

export interface AutoPayMandate {
  id: string;
  serviceName: string;
  amount: number;
  appName: string;
  cycle: "Monthly" | "Yearly" | "Weekly";
  status: "Active" | "Paused";
  nextDueAt: string;
  rawText: string;
}


