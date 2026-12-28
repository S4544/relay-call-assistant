import type { AssistantConfig, CallSummary, Intent, TranscriptTurn } from "../types.js";
import { isIntent } from "../types.js";

const ALLOWED_ACTIONS = ["call_back", "add_to_calendar", "text_reply"];

export interface SummaryInput {
  transcript: TranscriptTurn[];
  config: AssistantConfig;
  /** Signals gathered live by the voice agent (tool calls) — used as hints / fallbacks. */
  hints?: { intent?: Intent; urgent?: boolean; message?: string | null; callerLabel?: string | null };
}

/**
 * Post-call summary. Uses an OpenAI chat completion returning JSON when an
 * API key is configured, otherwise (or on any failure) a keyword heuristic.
 */
export async function summarizeCall(
  input: SummaryInput,
  opts: { apiKey?: string; model: string; geminiApiKey?: string; geminiModel?: string; fetchImpl?: typeof fetch },
): Promise<CallSummary> {
  if (opts.geminiApiKey && input.transcript.length > 0) {
    try {
      return await geminiSummary(input, opts.geminiApiKey, opts.geminiModel ?? "gemini-2.5-flash", opts.fetchImpl ?? fetch);
    } catch (err) {
      console.warn("[summary] Gemini summary failed, falling back:", (err as Error).message);
    }
  }
  if (opts.apiKey && input.transcript.length > 0) {
    try {
      return await openAiSummary(input, opts.apiKey, opts.model, opts.fetchImpl ?? fetch);
    } catch (err) {
      console.warn("[summary] OpenAI summary failed, using heuristic:", (err as Error).message);
    }
  }
  return heuristicSummary(input);
}

async function geminiSummary(input: SummaryInput, apiKey: string, model: string, fetchImpl: typeof fetch): Promise<CallSummary> {
  const lines = input.transcript.map((t) => `${t.speaker.toUpperCase()}: ${t.text}`).join("\n");
  const sys =
    `You analyze and summarize phone calls screened by an AI assistant on behalf of ${input.config.userName}. ` +
    `Return ONLY a JSON object: {"summary": string (1-2 sentences, addressed to ${input.config.userName}, include names, dates, numbers), ` +
    `"intent": one of "delivery","spam","marketing","medical","bank","personal","business","unknown", "urgent": boolean, "spam": boolean, ` +
    `"actions": array subset of ["call_back","add_to_calendar","text_reply"], "callerLabel": short caller name/org or null}.`;
  const hints = input.hints ? `\nLive hints: ${JSON.stringify(input.hints)}` : "";
  const url = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(model)}:generateContent?key=${encodeURIComponent(apiKey)}`;
  const res = await fetchImpl(url, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({
      systemInstruction: { parts: [{ text: sys }] },
      contents: [{ role: "user", parts: [{ text: `Transcript:\n${lines}${hints}` }] }],
      generationConfig: { responseMimeType: "application/json", temperature: 0.2 },
    }),
    signal: AbortSignal.timeout(15_000),
  });
  if (!res.ok) throw new Error(`HTTP ${res.status}: ${(await res.text()).slice(0, 200)}`);
  const data = (await res.json()) as any;
  const text = data.candidates?.[0]?.content?.parts?.[0]?.text ?? "{}";
  const parsed = JSON.parse(text);
  const intent: Intent = isIntent(parsed.intent) ? parsed.intent : input.hints?.intent ?? "unknown";
  return {
    summary: String(parsed.summary ?? "").trim() || heuristicSummary(input).summary,
    intent,
    urgent: Boolean(parsed.urgent ?? input.hints?.urgent),
    spam: Boolean(parsed.spam ?? intent === "spam"),
    actions: Array.isArray(parsed.actions) ? parsed.actions.filter((a: unknown) => ALLOWED_ACTIONS.includes(String(a))) : [],
    callerLabel: typeof parsed.callerLabel === "string" && parsed.callerLabel.trim() ? parsed.callerLabel.trim() : input.hints?.callerLabel ?? null,
  };
}

async function openAiSummary(input: SummaryInput, apiKey: string, model: string, fetchImpl: typeof fetch): Promise<CallSummary> {
  const lines = input.transcript.map((t) => `${t.speaker.toUpperCase()}: ${t.text}`).join("\n");
  const sys =
    `You summarize phone calls screened by an AI assistant on behalf of ${input.config.userName}. ` +
    `Return ONLY a JSON object: {"summary": string (1-2 sentences, addressed to ${input.config.userName}, include names, dates, numbers), ` +
    `"intent": one of "delivery","spam","marketing","medical","bank","personal","business","unknown", "urgent": boolean, "spam": boolean, ` +
    `"actions": array subset of ["call_back","add_to_calendar","text_reply"], "callerLabel": short caller name/org or null}.`;
  const hints = input.hints ? `\nLive hints from the call agent: ${JSON.stringify(input.hints)}` : "";
  const res = await fetchImpl("https://api.openai.com/v1/chat/completions", {
    method: "POST",
    headers: { Authorization: `Bearer ${apiKey}`, "Content-Type": "application/json" },
    body: JSON.stringify({
      model,
      response_format: { type: "json_object" },
      temperature: 0.2,
      messages: [
        { role: "system", content: sys },
        { role: "user", content: `Transcript:\n${lines}${hints}` },
      ],
    }),
    signal: AbortSignal.timeout(15_000),
  });
  if (!res.ok) throw new Error(`HTTP ${res.status}: ${(await res.text()).slice(0, 200)}`);
  const data = (await res.json()) as any;
  const parsed = JSON.parse(data.choices?.[0]?.message?.content ?? "{}");
  const intent: Intent = isIntent(parsed.intent) ? parsed.intent : input.hints?.intent ?? "unknown";
  return {
    summary: String(parsed.summary ?? "").trim() || heuristicSummary(input).summary,
    intent,
    urgent: Boolean(parsed.urgent ?? input.hints?.urgent),
    spam: Boolean(parsed.spam ?? intent === "spam"),
    actions: Array.isArray(parsed.actions) ? parsed.actions.filter((a: unknown) => ALLOWED_ACTIONS.includes(String(a))) : [],
    callerLabel: typeof parsed.callerLabel === "string" && parsed.callerLabel.trim() ? parsed.callerLabel.trim() : input.hints?.callerLabel ?? null,
  };
}

const KEYWORDS: [Intent, RegExp][] = [
  [
    "spam",
    /\b(digital arrest|cbi|ncb|trai|police|kyc|otp|upi|aadhaar|pan card|customs|seized|electricity.*disconnect|lottery|prize|winner|crypto|irs|social security|arrest warrant|share pin)\b/i,
  ],
  [
    "marketing",
    /\b(offer|promotion|discount|sale|cashback|promo|coupon|pre-approved|credit card|personal loan|insurance|emi|warranty|extended|survey|voucher|limited time)\b/i,
  ],
  ["delivery", /\b(deliver|delivery|package|parcel|courier|amazon|flipkart|swiggy|zomato|bluedart|delhivery|dtdc|fedex|ups|usps|dhl|driver|door|out for delivery)\b/i],
  ["medical", /\b(doctor|dr\.|dental|dentist|clinic|hospital|appointment|pharmacy|prescription|medical|nurse)\b/i],
  ["bank", /\b(bank|sbi|hdfc|icici|axis|kotak|chase|card|transaction|account|payment|credit|neft|imps|rtgs)\b/i],
  ["business", /\b(recruit|interview|invoice|meeting|client|contract|proposal|role|position)\b/i],
  ["personal", /\b(mom|dad|friend|brother|sister|family|it's me|buddy)\b/i],
];

export function guessIntent(text: string): Intent {
  for (const [intent, re] of KEYWORDS) if (re.test(text)) return intent;
  return "unknown";
}

export function heuristicSummary(input: SummaryInput): CallSummary {
  const callerText = input.transcript
    .filter((t) => t.speaker === "caller")
    .map((t) => t.text)
    .join(" ");
  const intent = input.hints?.intent && input.hints.intent !== "unknown" ? input.hints.intent : guessIntent(callerText);
  const urgent = Boolean(input.hints?.urgent) || /\b(urgent|asap|emergency|immediately|today)\b/i.test(callerText);
  const spam = intent === "spam";
  const actions: string[] = [];
  if (!spam && /\b(call (me |us )?back|callback|reach me|my number)\b/i.test(callerText)) actions.push("call_back");
  if (!spam && /\b(appointment|tomorrow|monday|tuesday|wednesday|thursday|friday|saturday|sunday|\d{1,2}(:\d{2})?\s?(am|pm))\b/i.test(callerText))
    actions.push("add_to_calendar");
  if (!spam && /\btext\b/i.test(callerText)) actions.push("text_reply");
  if (!spam && urgent && !actions.includes("call_back")) actions.push("call_back");

  let summary: string;
  if (input.hints?.message) summary = `Message: ${input.hints.message}`;
  else if (!callerText) summary = "The caller didn't say anything before hanging up.";
  else if (spam) summary = `Likely spam call: "${truncate(callerText, 120)}" Declined politely.`;
  else summary = `Caller said: "${truncate(callerText, 180)}"`;
  return { summary, intent, urgent, spam, actions, callerLabel: input.hints?.callerLabel ?? null };
}

function truncate(s: string, n: number): string {
  return s.length <= n ? s : s.slice(0, n - 1).trimEnd() + "…";
}
