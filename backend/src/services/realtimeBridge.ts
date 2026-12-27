import WebSocket from "ws";
import type { Repository } from "../db/repository.js";
import type { Env } from "../env.js";
import { isIntent, type Intent } from "../types.js";
import type { CallController, CallService } from "./callService.js";

interface StartMeta {
  streamSid: string;
  callSid: string;
  fromNumber: string;
  userId: string;
}

const TOOLS = [
  {
    type: "function",
    name: "classify_intent",
    description: "Classify why the caller is calling as soon as you know.",
    parameters: {
      type: "object",
      properties: {
        intent: { type: "string", enum: ["delivery", "spam", "medical", "bank", "personal", "business", "unknown"] },
        reason: { type: "string", description: "Short 3-8 word summary of caller intent" },
        caller_label: { type: "string", description: "Caller name or organization if known" },
      },
      required: ["intent", "reason"],
    },
  },
  {
    type: "function",
    name: "mark_urgent",
    description: "Mark the call urgent when a doctor, bank, emergency, or time-sensitive matter needs immediate attention.",
    parameters: {
      type: "object",
      properties: { reason: { type: "string" } },
      required: ["reason"],
    },
  },
  {
    type: "function",
    name: "take_message",
    description: "Record the final message for the user.",
    parameters: {
      type: "object",
      properties: { message: { type: "string" } },
      required: ["message"],
    },
  },
  {
    type: "function",
    name: "end_call",
    description: "Politely end the call once finished or when declining spam.",
    parameters: { type: "object", properties: {} },
  },
];

/**
 * Bridges a Twilio Media Streams WebSocket (8kHz g711_ulaw) with the
 * OpenAI Realtime API WebSocket.
 */
export function attachTwilioRealtimeBridge(
  twilioWs: WebSocket,
  deps: { env: Env; repo: Repository; calls: CallService },
): void {
  let meta: StartMeta | null = null;
  let callId: string | null = null;
  let openaiWs: WebSocket | null = null;
  let lastAssistantItemId: string | null = null;
  let responseStartTs: number | null = null;
  let latestMediaTs = 0;
  let closed = false;
  const hints: { intent?: Intent; urgent?: boolean; message?: string | null; callerLabel?: string | null } = {};

  const closeAll = async () => {
    if (closed) return;
    closed = true;
    try {
      if (openaiWs && openaiWs.readyState === WebSocket.OPEN) openaiWs.close();
    } catch {}
    try {
      if (twilioWs.readyState === WebSocket.OPEN) twilioWs.close();
    } catch {}
    if (callId) await deps.calls.finish(callId, { hints });
  };

  const sendToTwilio = (payload: unknown) => {
    if (twilioWs.readyState === WebSocket.OPEN) twilioWs.send(JSON.stringify(payload));
  };

  const sendToOpenAi = (payload: unknown) => {
    if (openaiWs && openaiWs.readyState === WebSocket.OPEN) openaiWs.send(JSON.stringify(payload));
  };

  const startOpenAiSession = async (m: StartMeta) => {
    const config = await deps.repo.getConfig(m.userId);
    const instructions = (await deps.repo.listInstructions(m.userId)).filter((i) => i.enabled);
    const userName = config?.userName ?? "Alex";
    const assistantName = config?.assistantName ?? "Relay";
    const rulesText = instructions.map((i) => `- ${i.category}: ${i.text}`).join("\n");

    const systemPrompt =
      `You are ${assistantName}, ${userName}'s personal AI call-screening assistant.\n` +
      `Open the call immediately with: "${config?.greeting ?? `Hi, you've reached ${userName}'s AI assistant. This call may be recorded. Who's calling, and what's it about?`}"\n` +
      `Be concise, natural, and polite (1-2 short sentences per turn). Find out who is calling and why.\n` +
      `User instructions:\n${rulesText || "- Take a message and ask for a callback number."}\n` +
      `Call classify_intent as soon as you understand the caller's purpose. Call mark_urgent if time-sensitive. Call end_call when done.`;

    const call = await deps.calls.start({
      userId: m.userId,
      fromNumber: m.fromNumber,
      twilioCallSid: m.callSid,
    });
    callId = call.id;
    await deps.calls.setStatus(call.id, "ai_active");

    const ctrl: CallController = {
      async reply(text: string) {
        if (!callId) return;
        await deps.calls.addTurn(callId, "user", text);
        sendToOpenAi({
          type: "conversation.item.create",
          item: {
            type: "message",
            role: "user",
            content: [{ type: "input_text", text: `Please tell the caller right now: ${text}` }],
          },
        });
        sendToOpenAi({ type: "response.create" });
      },
      async join() {
        if (!deps.env.twilioAccountSid || !deps.env.twilioAuthToken || !meta?.callSid) {
          return { mode: "conference" };
        }
        const confName = `call-${call.id}`;
        const twiml = `<Response><Dial><Conference>${confName}</Conference></Dial></Response>`;
        const auth = Buffer.from(`${deps.env.twilioAccountSid}:${deps.env.twilioAuthToken}`).toString("base64");
        // 1. Move the caller into the conference
        await fetch(`https://api.twilio.com/2010-04-01/Accounts/${deps.env.twilioAccountSid}/Calls/${meta.callSid}.json`, {
          method: "POST",
          headers: { Authorization: `Basic ${auth}`, "Content-Type": "application/x-www-form-urlencoded" },
          body: new URLSearchParams({ Twiml: twiml }),
        });
        // 2. If userPhone is configured, call the user's phone and bridge them into the same conference
        const latestCfg = await deps.repo.getConfig(m.userId);
        const userPhone = latestCfg?.userPhone?.trim();
        const fromRelay = latestCfg?.relayNumber?.trim();
        if (userPhone && fromRelay) {
          await fetch(`https://api.twilio.com/2010-04-01/Accounts/${deps.env.twilioAccountSid}/Calls.json`, {
            method: "POST",
            headers: { Authorization: `Basic ${auth}`, "Content-Type": "application/x-www-form-urlencoded" },
            body: new URLSearchParams({ To: userPhone, From: fromRelay, Twiml: twiml }),
          }).catch((e) => console.warn("[twilio] user callback failed:", (e as Error).message));
        }
        return { mode: "conference", dialIn: confName };
      },
      async end() {
        if (deps.env.twilioAccountSid && deps.env.twilioAuthToken && meta?.callSid) {
          const auth = Buffer.from(`${deps.env.twilioAccountSid}:${deps.env.twilioAuthToken}`).toString("base64");
          await fetch(`https://api.twilio.com/2010-04-01/Accounts/${deps.env.twilioAccountSid}/Calls/${meta.callSid}.json`, {
            method: "POST",
            headers: { Authorization: `Basic ${auth}`, "Content-Type": "application/x-www-form-urlencoded" },
            body: new URLSearchParams({ Status: "completed" }),
          }).catch(() => {});
        }
        await closeAll();
      },
    };
    deps.calls.register(call.id, ctrl);

    if (!deps.env.openaiApiKey) {
      console.warn("[realtime] OPENAI_API_KEY missing; closing Twilio stream");
      await closeAll();
      return;
    }

    const url = `wss://api.openai.com/v1/realtime?model=${encodeURIComponent(deps.env.openaiRealtimeModel)}`;
    const headers: Record<string, string> = { Authorization: `Bearer ${deps.env.openaiApiKey}` };
    if (deps.env.openaiRealtimeApi === "beta") headers["OpenAI-Beta"] = "realtime=v1";

    openaiWs = new WebSocket(url, { headers });

    openaiWs.on("open", () => {
      sendToOpenAi({
        type: "session.update",
        session: {
          turn_detection: { type: "server_vad" },
          input_audio_format: "g711_ulaw",
          output_audio_format: "g711_ulaw",
          voice: config?.voice || "alloy",
          instructions: systemPrompt,
          modalities: ["text", "audio"],
          input_audio_transcription: { model: "whisper-1" },
          tools: TOOLS,
        },
      });
      // Prompt the assistant to deliver its opening disclosure immediately
      sendToOpenAi({ type: "response.create" });
    });

    openaiWs.on("message", async (raw) => {
      let ev: any;
      try {
        ev = JSON.parse(raw.toString());
      } catch {
        return;
      }

      if (ev.type === "response.audio.delta" && ev.delta && meta) {
        if (responseStartTs === null) responseStartTs = latestMediaTs;
        if (ev.item_id) lastAssistantItemId = ev.item_id;
        sendToTwilio({ event: "media", streamSid: meta.streamSid, media: { payload: ev.delta } });
      } else if (ev.type === "input_audio_buffer.speech_started" && meta) {
        // Barge-in: clear queued audio on Twilio and truncate OpenAI's assistant item
        sendToTwilio({ event: "clear", streamSid: meta.streamSid });
        if (lastAssistantItemId && responseStartTs !== null) {
          const elapsedMs = Math.max(0, latestMediaTs - responseStartTs);
          sendToOpenAi({ type: "conversation.item.truncate", item_id: lastAssistantItemId, content_index: 0, audio_end_ms: elapsedMs });
        }
        lastAssistantItemId = null;
        responseStartTs = null;
      } else if (ev.type === "conversation.item.input_audio_transcription.completed" && ev.transcript && callId) {
        await deps.calls.addTurn(callId, "caller", ev.transcript);
      } else if (ev.type === "response.audio_transcript.done" && ev.transcript && callId) {
        await deps.calls.addTurn(callId, "assistant", ev.transcript);
      } else if (ev.type === "response.function_call_arguments.done" && callId) {
        await handleToolCall(ev.name, ev.call_id, ev.arguments);
      }
    });

    openaiWs.on("close", () => void closeAll());
    openaiWs.on("error", (err) => {
      console.error("[realtime] OpenAI WS error:", err.message);
      void closeAll();
    });
  };

  const handleToolCall = async (name: string, toolCallId: string, argsRaw: string) => {
    let args: any = {};
    try {
      args = JSON.parse(argsRaw || "{}");
    } catch {}

    if (name === "classify_intent" && callId && isIntent(args.intent)) {
      hints.intent = args.intent;
      if (args.caller_label) hints.callerLabel = String(args.caller_label);
      await deps.calls.setIntent(callId, args.intent, String(args.reason ?? ""), {
        callerLabel: hints.callerLabel,
      });
    } else if (name === "mark_urgent" && callId) {
      hints.urgent = true;
      await deps.calls.update(callId, { urgent: true });
    } else if (name === "take_message") {
      hints.message = String(args.message ?? "");
    } else if (name === "end_call") {
      sendToOpenAi({
        type: "conversation.item.create",
        item: { type: "function_call_output", call_id: toolCallId, output: JSON.stringify({ ok: true }) },
      });
      setTimeout(() => void closeAll(), 1500);
      return;
    }

    sendToOpenAi({
      type: "conversation.item.create",
      item: { type: "function_call_output", call_id: toolCallId, output: JSON.stringify({ ok: true }) },
    });
    sendToOpenAi({ type: "response.create" });
  };

  twilioWs.on("message", (raw) => {
    let msg: any;
    try {
      msg = JSON.parse(raw.toString());
    } catch {
      return;
    }
    if (msg.event === "start" && msg.start) {
      const p = msg.start.customParameters ?? {};
      meta = {
        streamSid: msg.start.streamSid,
        callSid: msg.start.callSid,
        fromNumber: String(p.fromNumber ?? "Unknown"),
        userId: String(p.userId ?? "demo"),
      };
      void startOpenAiSession(meta);
    } else if (msg.event === "media" && msg.media) {
      latestMediaTs = Number(msg.media.timestamp ?? latestMediaTs);
      if (msg.media.payload) sendToOpenAi({ type: "input_audio_buffer.append", audio: msg.media.payload });
    } else if (msg.event === "stop") {
      void closeAll();
    }
  });

  twilioWs.on("close", () => void closeAll());
  twilioWs.on("error", () => void closeAll());
}
