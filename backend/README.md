# Relay Backend

Node 22 + TypeScript + Fastify server for the Relay AI call assistant.

## Modes
- **Simulated mode (default):** Runs out of the box with no API keys. Includes seeded calls, instructions, and `POST /api/simulate-call` which streams a scripted call over WebSocket (`/ws`).
- **Live mode:** Enabled when `OPENAI_API_KEY`, `TWILIO_ACCOUNT_SID`, and `TWILIO_AUTH_TOKEN` are set. Bridges Twilio Media Streams (`g711_ulaw` 8kHz) to the OpenAI Realtime API.

## Quick start
```bash
npm install
npm run dev      # development with watch
npm run build    # compile TypeScript to dist/
npm start        # run compiled server
npm test         # run Vitest suite
```

## Twilio setup (for live phone screening)
1. Expose your local server with HTTPS (e.g. `ngrok http 8080`) or deploy to Cloud Run, and set `PUBLIC_HOST` to that hostname (without `https://`).
2. Buy a Twilio phone number and set its **Voice -> A call comes in** webhook to `https://<PUBLIC_HOST>/twilio/voice` (`HTTP POST`).
3. Set `DEMO_RELAY_NUMBER` (or update `relayNumber` in `/api/config`) to that Twilio number.
4. On Android, Relay's onboarding dials carrier conditional call-forwarding codes (`**67*`, `**61*`, `**62*` on GSM; `*71` on Verizon) so rejected/unanswered calls forward to your Twilio number.
