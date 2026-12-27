import { createHmac, timingSafeEqual } from "node:crypto";
import type { FastifyInstance } from "fastify";
import type { Repository } from "../db/repository.js";
import { DEMO_USER_ID } from "../db/seed.js";
import type { Env } from "../env.js";
import type { CallService } from "../services/callService.js";
import { attachTwilioRealtimeBridge } from "../services/realtimeBridge.js";

function escapeXml(s: string): string {
  return s.replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;");
}

function validateTwilioSignature(
  authToken: string,
  signature: string | undefined,
  url: string,
  params: Record<string, string>,
): boolean {
  if (!signature) return false;
  const sortedKeys = Object.keys(params).sort();
  let data = url;
  for (const k of sortedKeys) data += k + params[k];
  const expected = createHmac("sha1", authToken).update(data).digest("base64");
  const a = Buffer.from(expected);
  const b = Buffer.from(signature);
  return a.length === b.length && timingSafeEqual(a, b);
}

export async function registerTwilioRoutes(
  app: FastifyInstance,
  deps: { env: Env; repo: Repository; calls: CallService },
): Promise<void> {
  const { env, repo, calls } = deps;

  app.post("/twilio/voice", async (req, reply) => {
    const body = (req.body ?? {}) as Record<string, string>;
    if (env.twilioAuthToken && env.twilioValidateSignature) {
      const host = env.publicHost || req.headers.host || "localhost";
      const proto = (req.headers["x-forwarded-proto"] as string) || "https";
      const fullUrl = `${proto}://${host}${req.url}`;
      const sig = req.headers["x-twilio-signature"] as string | undefined;
      if (!validateTwilioSignature(env.twilioAuthToken, sig, fullUrl, body)) {
        return reply.code(403).send({ error: "invalid twilio signature" });
      }
    }

    const fromNumber = body.From || "Unknown";
    const toNumber = body.To || "";
    const forwardedFrom = body.ForwardedFrom || "";
    const userId = (toNumber && (await repo.findUserIdByRelayNumber(toNumber))) || DEMO_USER_ID;

    const host = env.publicHost || req.headers.host || `localhost:${env.port}`;
    const streamUrl = `wss://${host}/twilio/media`;

    const twiml = `<?xml version="1.0" encoding="UTF-8"?>
<Response>
  <Connect>
    <Stream url="${escapeXml(streamUrl)}">
      <Parameter name="fromNumber" value="${escapeXml(fromNumber)}" />
      <Parameter name="forwardedFrom" value="${escapeXml(forwardedFrom)}" />
      <Parameter name="userId" value="${escapeXml(userId)}" />
    </Stream>
  </Connect>
</Response>`;

    return reply.type("text/xml").send(twiml);
  });

  app.get("/twilio/media", { websocket: true }, (socket) => {
    attachTwilioRealtimeBridge(socket, { env, repo, calls });
  });
}
