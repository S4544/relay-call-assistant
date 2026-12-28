import { randomUUID } from "node:crypto";
import type { AssistantConfig, Instruction, Intent, TranscriptTurn } from "../types.js";
import type { Repository } from "./repository.js";

export const DEMO_USER_ID = "demo";

export function defaultConfig(userName = "Alex"): AssistantConfig {
  return {
    assistantName: "Relay",
    userName,
    greeting: `Hi, you've reached ${userName}'s AI assistant. This call may be recorded. Who's calling, and what's it about?`,
    voice: "alloy",
    screenUnknown: true,
    globalSpamMute: true,
    relayNumber: process.env.DEMO_RELAY_NUMBER || "+15555550100",
    userPhone: "",
  };
}

/** Starter Scam Shield rules for family & cyber-fraud protection. */
export function defaultInstructions(): Omit<Instruction, "id">[] {
  return [
    { category: "Digital Arrest & Police", text: "Flag any caller claiming CBI, Police, or Customs arrest/parcel seizure as HIGH RISK.", enabled: true },
    { category: "KYC / Bank / OTP", text: "Warn immediately if caller asks for OTP, UPI PIN, Aadhaar, or bank KYC update.", enabled: true },
    { category: "Fake Courier / Customs", text: "Flag calls claiming customs duty or illegal parcel detention.", enabled: true },
    { category: "Loan & Lottery", text: "Auto-flag promotional loan offers, prize/lottery, and electricity disconnect threats.", enabled: true },
  ];
}

/** Known India & global scam/spam numbers for the community scam feed. */
export const SEED_REPUTATION = [
  { number: "+911409901234", spamScore: 0.98, label: "Digital Arrest Scam", reports: 1842 },
  { number: "+918800550199", spamScore: 0.95, label: "Fake Bank KYC / OTP", reports: 1243 },
  { number: "+919820550142", spamScore: 0.92, label: "Customs / FedEx Scam", reports: 811 },
  { number: "+917045550173", spamScore: 0.88, label: "Electricity Disconnect Scam", reports: 489 },
  { number: "+18885550199", spamScore: 0.85, label: "Loan / Telemarketer", reports: 277 },
];

interface SeedCall {
  fromNumber: string;
  callerLabel: string;
  intent: Intent;
  spam: boolean;
  urgent: boolean;
  minutesAgo: number;
  durationS: number;
  summary: string;
  actions: string[];
  transcript: [TranscriptTurn["speaker"], string][];
}

const SEED_CALLS: SeedCall[] = [
  {
    fromNumber: "+18775550123",
    callerLabel: "Amazon delivery",
    intent: "delivery",
    spam: false,
    urgent: false,
    minutesAgo: 25,
    durationS: 38,
    summary: "Amazon driver had a package for you. Asked them to leave it at the front door; they confirmed drop-off.",
    actions: [],
    transcript: [
      ["assistant", "Hi, you've reached Alex's AI assistant. This call may be recorded. Who's calling, and what's it about?"],
      ["caller", "Hey, this is the Amazon driver, I've got a package for Alex but nobody's answering the door."],
      ["assistant", "Thanks! Please leave it at the front door, no signature needed."],
      ["caller", "Perfect, I'll drop it by the door. Have a good one."],
      ["assistant", "Thank you, bye!"],
    ],
  },
  {
    fromNumber: "+12025550173",
    callerLabel: "Car warranty robocall",
    intent: "spam",
    spam: true,
    urgent: false,
    minutesAgo: 70,
    durationS: 21,
    summary: "Robocall about an 'expiring vehicle warranty'. Declined and asked to be removed from the list.",
    actions: [],
    transcript: [
      ["assistant", "Hi, you've reached Alex's AI assistant. This call may be recorded. Who's calling, and what's it about?"],
      ["caller", "We've been trying to reach you about your car's extended warranty, which is about to expire."],
      ["assistant", "Alex isn't interested. Please remove this number from your list. Goodbye."],
    ],
  },
  {
    fromNumber: "+16505550188",
    callerLabel: "Bay Dental",
    intent: "medical",
    spam: false,
    urgent: true,
    minutesAgo: 180,
    durationS: 64,
    summary: "Bay Dental called to confirm tomorrow's 10:30 AM cleaning and needs a callback to confirm by 5 PM today.",
    actions: ["call_back", "add_to_calendar"],
    transcript: [
      ["assistant", "Hi, you've reached Alex's AI assistant. This call may be recorded. Who's calling, and what's it about?"],
      ["caller", "Hi, this is Maria from Bay Dental. I'm calling to confirm Alex's cleaning tomorrow at 10:30."],
      ["assistant", "Thanks Maria. I'll pass that along. Is there anything Alex needs to do?"],
      ["caller", "Just call us back to confirm by 5 PM today, otherwise we may release the slot. Our number is 650-555-0188."],
      ["assistant", "Got it — confirm by 5 PM at 650-555-0188. I'll mark this as urgent for Alex."],
      ["caller", "Great, thank you!"],
    ],
  },
  {
    fromNumber: "+14085550147",
    callerLabel: "Chase Fraud Dept.",
    intent: "bank",
    spam: false,
    urgent: true,
    minutesAgo: 60 * 26,
    durationS: 72,
    summary: "Chase fraud department flagged a $412 card transaction and asked Alex to call the number on the back of the card.",
    actions: ["call_back"],
    transcript: [
      ["assistant", "Hi, you've reached Alex's AI assistant. This call may be recorded. Who's calling, and what's it about?"],
      ["caller", "This is the Chase fraud department regarding a suspicious transaction of $412 on Alex's card."],
      ["assistant", "Thank you. I can't share account details, but I'll make sure Alex gets this. Is there a reference number?"],
      ["caller", "Reference 88-2041. Please have Alex call the number on the back of the card."],
      ["assistant", "Noted: reference 88-2041, call the number on the back of the card. I'll flag it as urgent."],
    ],
  },
  {
    fromNumber: "+13125550164",
    callerLabel: "Jordan (recruiter)",
    intent: "business",
    spam: false,
    urgent: false,
    minutesAgo: 60 * 50,
    durationS: 55,
    summary: "Jordan, a recruiter at Northwind, wants to chat about a senior product role. Prefers a text to schedule.",
    actions: ["text_reply", "call_back"],
    transcript: [
      ["assistant", "Hi, you've reached Alex's AI assistant. This call may be recorded. Who's calling, and what's it about?"],
      ["caller", "Hi! I'm Jordan, a recruiter at Northwind. I'd love to chat with Alex about a senior product role."],
      ["assistant", "Thanks Jordan. What's the best way for Alex to reach you?"],
      ["caller", "A text to this number is perfect, and we can set up a time."],
      ["assistant", "Great, I'll let Alex know. Thanks for calling!"],
    ],
  },
];

/** Seed reputation rows (idempotent) and the demo user with sample data (only if missing). */
export async function seed(repo: Repository): Promise<void> {
  for (const rep of SEED_REPUTATION) {
    if (!(await repo.getReputation(rep.number))) await repo.upsertReputation(rep);
  }
  if (await repo.getUser(DEMO_USER_ID)) return;

  await repo.createUser({ id: DEMO_USER_ID, phone: process.env.DEMO_USER_PHONE || null }, defaultConfig());
  for (const ins of defaultInstructions()) await repo.createInstruction(DEMO_USER_ID, { id: randomUUID(), ...ins });

  for (const c of SEED_CALLS) {
    const id = randomUUID();
    await repo.createCall({
      id,
      userId: DEMO_USER_ID,
      fromNumber: c.fromNumber,
      callerLabel: c.callerLabel,
      status: "ended",
      intent: c.intent,
      spam: c.spam,
      urgent: c.urgent,
      startedAt: new Date(Date.now() - c.minutesAgo * 60_000).toISOString(),
      durationS: c.durationS,
      summary: c.summary,
      actions: c.actions,
    });
    const step = Math.floor((c.durationS * 1000) / c.transcript.length);
    for (const [i, [speaker, text]] of c.transcript.entries()) {
      await repo.addTurn(id, { speaker, text, tMs: i * step });
    }
  }
}

/** Ensure a user exists (MVP auth: any X-User-Id is auto-provisioned with defaults). */
export async function ensureUser(repo: Repository, userId: string): Promise<void> {
  if (await repo.getUser(userId)) return;
  const cfg = defaultConfig();
  // Avoid relay-number collisions with the demo user for auto-provisioned users.
  cfg.relayNumber = "";
  await repo.createUser({ id: userId, phone: null }, cfg);
  for (const ins of defaultInstructions()) await repo.createInstruction(userId, { id: randomUUID(), ...ins });
}
