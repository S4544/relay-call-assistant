import type { Repository } from "../db/repository.js";
import type { Call, CallSummary, Intent, Speaker } from "../types.js";
import type { CallController, CallService } from "./callService.js";

export type SimScenario = "delivery" | "spam" | "medical";

interface ScriptStep {
  delayMs: number;
  speaker: Speaker;
  text: string;
  intent?: { value: Intent; reason: string; callerLabel?: string; urgent?: boolean };
}

const SCENARIOS: Record<SimScenario, { defaultFrom: string; label: string; steps: ScriptStep[]; summary: CallSummary }> = {
  delivery: {
    defaultFrom: "+14155550182",
    label: "DHL Delivery",
    steps: [
      { delayMs: 900, speaker: "assistant", text: "Hi, you've reached Alex's AI assistant. This call may be recorded. Who's calling, and what's it about?" },
      { delayMs: 1800, speaker: "caller", text: "Hey, I'm outside apartment 4B with a DHL package that needs a signature." },
      {
        delayMs: 900,
        speaker: "assistant",
        text: "Got it, a DHL delivery for apartment 4B. Let me check if Alex wants me to have you leave it at the door.",
        intent: { value: "delivery", reason: "DHL package at apartment 4B", callerLabel: "DHL Delivery" },
      },
      { delayMs: 2200, speaker: "caller", text: "Sure, I can wait a minute or leave it with the front desk if that's easier." },
      { delayMs: 1600, speaker: "assistant", text: "Thanks! Alex says please leave it at the front door. Have a great day." },
    ],
    summary: {
      summary: "DHL driver called from outside apartment 4B with a package requiring a signature; instructed to leave it at the front door.",
      intent: "delivery",
      urgent: false,
      spam: false,
      actions: ["call_back"],
      callerLabel: "DHL Delivery",
    },
  },
  spam: {
    defaultFrom: "+18885550199",
    label: "Scam Likely",
    steps: [
      { delayMs: 800, speaker: "assistant", text: "Hi, you've reached Alex's AI assistant. This call may be recorded. Who's calling?" },
      { delayMs: 1700, speaker: "caller", text: "Hello! Congratulations, you've been pre-approved for a low-interest debt consolidation loan offer today!" },
      {
        delayMs: 900,
        speaker: "assistant",
        text: "Thanks, but Alex isn't interested in promotional loan offers. Please remove this number from your list. Goodbye.",
        intent: { value: "spam", reason: "Promotional loan offer", callerLabel: "Spam — Loan offer" },
      },
    ],
    summary: {
      summary: "Automated promotional loan offer. Politely declined and asked to remove your number.",
      intent: "spam",
      urgent: false,
      spam: true,
      actions: [],
      callerLabel: "Spam — Loan offer",
    },
  },
  medical: {
    defaultFrom: "+14155550147",
    label: "Dr. Patel's Clinic",
    steps: [
      { delayMs: 900, speaker: "assistant", text: "Hi, you've reached Alex's AI assistant. This call may be recorded. Who's calling, and what's it about?" },
      { delayMs: 1900, speaker: "caller", text: "Hi, this is Maya from Dr. Patel's clinic calling to reschedule Alex's appointment to Tuesday at 3:00 PM." },
      {
        delayMs: 1000,
        speaker: "assistant",
        text: "Thanks Maya. Is there a deadline to confirm Tuesday at 3:00 PM, or a direct number to call back?",
        intent: { value: "medical", reason: "Reschedule appointment to Tue 3:00 PM", callerLabel: "Dr. Patel's Clinic", urgent: true },
      },
      { delayMs: 2000, speaker: "caller", text: "Yes, please ask Alex to confirm by today at 415-555-0147." },
      { delayMs: 1400, speaker: "assistant", text: "I've marked this urgent and will pass the message to Alex right away. Thank you!" },
    ],
    summary: {
      summary: "Dr. Patel's Clinic called to reschedule your appointment to Tuesday at 3:00 PM. Asked you to confirm today at 415-555-0147.",
      intent: "medical",
      urgent: true,
      spam: false,
      actions: ["call_back", "add_to_calendar"],
      callerLabel: "Dr. Patel's Clinic",
    },
  },
};

export async function startSimulatedCall(
  opts: { userId: string; fromNumber?: string; scenario?: SimScenario; delayScale: number },
  calls: CallService,
  repo: Repository,
): Promise<Call> {
  const scenarioKey: SimScenario = opts.scenario && opts.scenario in SCENARIOS ? opts.scenario : "delivery";
  const script = SCENARIOS[scenarioKey];
  const fromNumber = opts.fromNumber?.trim() || script.defaultFrom;
  const config = await repo.getConfig(opts.userId);
  const call = await calls.start({ userId: opts.userId, fromNumber, callerLabel: script.label });

  let cancelled = false;
  let joined = false;
  const timers: NodeJS.Timeout[] = [];

  const cleanup = () => {
    for (const t of timers) clearTimeout(t);
    timers.length = 0;
  };

  const ctrl: CallController = {
    async reply(text: string) {
      if (cancelled) return;
      await calls.addTurn(call.id, "assistant", text);
    },
    async join() {
      joined = true;
      cancelled = true;
      cleanup();
      await calls.addTurn(call.id, "user", "[Joined the call]");
      return { mode: "conference" };
    },
    async end() {
      cancelled = true;
      cleanup();
      await calls.finish(call.id, { summary: joined ? undefined : script.summary });
    },
  };

  calls.register(call.id, ctrl);
  await calls.setStatus(call.id, "ai_active");

  const scale = Math.max(0, opts.delayScale);
  const run = async () => {
    try {
      for (let i = 0; i < script.steps.length; i++) {
        if (cancelled) return;
        const step = script.steps[i];
        const ms = Math.round(step.delayMs * scale);
        if (ms > 0) {
          await new Promise<void>((resolve) => {
            const t = setTimeout(resolve, ms);
            timers.push(t);
          });
        }
        if (cancelled) return;
        const text =
          i === 0 && step.speaker === "assistant" && config?.greeting
            ? config.greeting
            : step.text;
        await calls.addTurn(call.id, step.speaker, text);
        if (step.intent) {
          await calls.setIntent(call.id, step.intent.value, step.intent.reason, {
            callerLabel: step.intent.callerLabel,
            urgent: step.intent.urgent,
          });
        }
      }
      if (!cancelled) {
        await calls.finish(call.id, { summary: script.summary });
      }
    } catch (err) {
      console.error("[simulator] error:", err);
      await calls.finish(call.id);
    }
  };

  void run();
  return (await calls.get(call.id)) ?? call;
}
