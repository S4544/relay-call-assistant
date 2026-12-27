# Relay Backend

Node 22 + TypeScript + Fastify server for the Relay AI call assistant.

## Database Providers
- **SQLite (default):** Zero setup (`./data/relay.db`).
- **Supabase / PostgreSQL:** Set `DATABASE_URL` (e.g. your Supabase **Transaction/Session Pooler** URI) and Relay automatically creates all tables and seeds the demo user on startup.

## Deploy to Render + Supabase (Free Tier, Mobile-Friendly)
1. **Database (Supabase):** Create a project at [supabase.com](https://supabase.com), open **Connect -> Connection String**, and copy the **Session pooler** URI (`postgresql://...`).
2. **Server (Render):** Go to [dashboard.render.com](https://dashboard.render.com) -> **New -> Blueprint**, connect `S4544/relay-call-assistant` (it reads `render.yaml` automatically), and paste your `DATABASE_URL` (or leave it blank to use SQLite).
3. Copy your live Render URL (e.g. `https://relay-backend-xxxx.onrender.com`).
4. In the **Relay Android app**, open **Settings -> Backend connection -> Server URL**, paste that URL, and tap **Save & reconnect**.

## Modes
- **Simulated mode (default):** Runs out of the box with no API keys. Includes seeded calls, instructions, and `POST /api/simulate-call` which streams a scripted call over WebSocket (`/ws`).
- **Live mode:** Enabled when `OPENAI_API_KEY`, `TWILIO_ACCOUNT_SID`, and `TWILIO_AUTH_TOKEN` are set. Bridges Twilio Media Streams (`g711_ulaw` 8kHz) to the OpenAI Realtime API.

## Local Quick Start
```bash
npm install
npm run dev      # development with watch
npm run build    # compile TypeScript to dist/
npm start        # run compiled server
npm test         # run Vitest suite
```

## Twilio Setup (for live phone screening)
1. Set `PUBLIC_HOST` to your deployed hostname (without `https://`, e.g. `relay-backend-xxxx.onrender.com`).
2. Buy a Twilio phone number and set its **Voice -> A call comes in** webhook to `https://<PUBLIC_HOST>/twilio/voice` (`HTTP POST`).
3. Set `DEMO_RELAY_NUMBER` (or update `relayNumber` in `/api/config`) to that Twilio number.
4. On Android, Relay's onboarding dials carrier conditional call-forwarding codes (`**67*`, `**61*`, `**62*` on GSM; `*71` on Verizon) so rejected/unanswered calls forward to your Twilio number.
