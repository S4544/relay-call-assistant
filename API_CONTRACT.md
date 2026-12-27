# Relay API contract (v0)

Base URL: `http://<host>:8080` (Android emulator: `http://10.0.2.2:8080`).
Auth (MVP): header `X-User-Id: <userId>`; default demo user `demo`. (Firebase Auth later.)

## JSON types
```ts
type Intent = "delivery" | "spam" | "medical" | "bank" | "personal" | "business" | "unknown";
type CallStatus = "ringing" | "ai_active" | "user_joined" | "ended";
interface TranscriptTurn { speaker: "caller" | "assistant" | "user"; text: string; tMs: number }
interface Call {
  id: string; fromNumber: string; callerLabel: string | null;
  status: CallStatus; intent: Intent; spam: boolean; urgent: boolean;
  startedAt: string /* ISO */; durationS: number;
  summary: string | null; actions: string[] /* e.g. "call_back","add_to_calendar","text_reply" */;
  recordingUrl: string | null; transcript: TranscriptTurn[];
}
interface Instruction { id: string; category: string; text: string; enabled: boolean }
interface AssistantConfig { assistantName: string; userName: string; greeting: string; voice: string; screenUnknown: boolean; globalSpamMute: boolean; relayNumber: string }
interface Stats { screenedToday: number; spamBlockedToday: number; needAttention: number }
```

## REST
| Method | Path | Body / Response |
|---|---|---|
| GET | /health | `{ok:true, mode:"live"|"simulated"}` |
| GET | /api/stats | `Stats` |
| GET | /api/calls | `Call[]` (newest first, transcript may be empty in list) |
| GET | /api/calls/:id | `Call` |
| POST | /api/calls/:id/reply | `{text}` → 204. Assistant says this text to caller. |
| POST | /api/calls/:id/join | → `{mode:"conference", dialIn?:string}`; marks status `user_joined` |
| POST | /api/calls/:id/end | → 204 |
| GET/PUT | /api/config | `AssistantConfig` |
| GET | /api/instructions | `Instruction[]` |
| POST | /api/instructions | `{category,text,enabled}` → `Instruction` |
| PUT | /api/instructions/:id | partial → `Instruction` |
| DELETE | /api/instructions/:id | 204 |
| POST | /api/simulate-call | `{fromNumber?, scenario?: "delivery"|"spam"|"medical"}` → `Call` (fake call for demos/testing, streams over WS) |
| POST | /api/screening-event | `{fromNumber}` from Android CallScreeningService → `{label, spamScore}` |

## WebSocket `/ws?userId=demo`
Server → client messages (JSON):
```ts
{ type: "call_started", call: Call }
{ type: "transcript", callId: string, turn: TranscriptTurn }
{ type: "intent", callId: string, intent: Intent, reason: string }
{ type: "call_updated", call: Call }
{ type: "call_ended", call: Call }   // includes summary
```

## Twilio (backend only)
- POST /twilio/voice — incoming forwarded call webhook → TwiML `<Connect><Stream url="wss://host/twilio/media"/></Connect>` with greeting/disclosure.
- WS /twilio/media — Twilio Media Streams (g711 μ-law) bridged to OpenAI Realtime.
