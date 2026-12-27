import "dotenv/config";

/** Centralised, typed access to environment configuration. */
export interface Env {
  port: number;
  host: string;
  dbPath: string;
  databaseUrl: string | undefined;
  publicHost: string | undefined;
  openaiApiKey: string | undefined;
  openaiRealtimeModel: string;
  /** "ga" (default, gpt-realtime) or "beta" (gpt-4o-realtime-preview + OpenAI-Beta header). */
  openaiRealtimeApi: "ga" | "beta";
  openaiSummaryModel: string;
  twilioAccountSid: string | undefined;
  twilioAuthToken: string | undefined;
  /** Validate X-Twilio-Signature on webhooks (only when twilioAuthToken is set). */
  twilioValidateSignature: boolean;
  /** Multiplier applied to simulated-call delays (1 = realistic, 0 = instant). */
  simDelayScale: number;
  mode: "live" | "simulated";
}

export function loadEnv(overrides: Partial<Env> = {}): Env {
  const e = process.env;
  const openaiApiKey = e.OPENAI_API_KEY || undefined;
  const twilioAccountSid = e.TWILIO_ACCOUNT_SID || undefined;
  const twilioAuthToken = e.TWILIO_AUTH_TOKEN || undefined;
  const forced = e.RELAY_MODE === "live" || e.RELAY_MODE === "simulated" ? e.RELAY_MODE : undefined;
  const base: Env = {
    port: Number(e.PORT ?? 8080),
    host: e.HOST ?? "0.0.0.0",
    dbPath: e.DB_PATH ?? "./data/relay.db",
    databaseUrl: e.DATABASE_URL || undefined,
    publicHost: e.PUBLIC_HOST || undefined,
    openaiApiKey,
    openaiRealtimeModel: e.OPENAI_REALTIME_MODEL || "gpt-realtime",
    openaiRealtimeApi: e.OPENAI_REALTIME_API === "beta" ? "beta" : "ga",
    openaiSummaryModel: e.OPENAI_SUMMARY_MODEL || "gpt-4o-mini",
    twilioAccountSid,
    twilioAuthToken,
    twilioValidateSignature: e.TWILIO_VALIDATE_SIGNATURE !== "false",
    simDelayScale: e.SIM_DELAY_SCALE !== undefined ? Number(e.SIM_DELAY_SCALE) : 1,
    mode: forced ?? (openaiApiKey && twilioAccountSid && twilioAuthToken ? "live" : "simulated"),
  };
  return { ...base, ...overrides };
}
