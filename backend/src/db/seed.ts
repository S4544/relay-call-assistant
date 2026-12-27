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

/** The four starter rules from the design doc (Instructions screen). */
export function defaultInstructions(): Omit<Instruction, "id">[] {
  return [
    { category: "Deliveries", text: "Ask them to leave the package at the front door. No signature needed.", enabled: true },
    { category: "Sales & spam", text: "Politely decline, ask them to remove my number from their list, and end the call.", enabled: true },
    { category: "Doctors & banks", text: "Take a detailed message with a callback number and mark it urgent.", enabled: true },
    { category: "Unknown", text: "Find out who they are and why they're calling, then take a message.", enabled: true },
  ];
}

/** A few known spam / robocall numbers for the local reputation table. */
export const SEED_REPUTATION = [
  { number: "+18885550199", spamScore: 0.97, label: "Scam Likely", reports: 1243 },
  { number: "+18005550142", spamScore: 0.92, label: "Telemarketer", reports: 611 },
  { number: "+12025550173", spamScore: 0.88, label: "Car warranty robocall", reports: 389 },
  { number: "+14155550111", spamScore: 0.81, label: "Suspected spam", reports: 77 },
  { number: "+18775550123", spamScore: 0.05, label: "Amazon Logistics", reports: 0 },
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
