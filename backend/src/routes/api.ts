import { randomUUID } from "node:crypto";
import type { FastifyInstance } from "fastify";
import { z } from "zod";
import type { Repository } from "../db/repository.js";
import { DEMO_USER_ID } from "../db/seed.js";
import type { Env } from "../env.js";
import type { Hub } from "../hub.js";
import { CallError, toPublicCall, type CallService } from "../services/callService.js";
import { startSimulatedCall } from "../services/simulator.js";

function userIdFromReq(req: { headers: Record<string, unknown> }): string {
  const h = req.headers["x-user-id"];
  return typeof h === "string" && h.trim() ? h.trim() : DEMO_USER_ID;
}

const configSchema = z.object({
  assistantName: z.string().min(1),
  userName: z.string().min(1),
  greeting: z.string().min(1),
  voice: z.string().min(1),
  screenUnknown: z.boolean(),
  globalSpamMute: z.boolean(),
  relayNumber: z.string().min(1),
});

const createInstructionSchema = z.object({
  category: z.string().min(1),
  text: z.string().min(1),
  enabled: z.boolean().default(true),
});

const patchInstructionSchema = createInstructionSchema.partial();

export async function registerApiRoutes(
  app: FastifyInstance,
  deps: { env: Env; repo: Repository; hub: Hub; calls: CallService },
): Promise<void> {
  const { env, repo, hub, calls } = deps;

  app.setErrorHandler((err, _req, reply) => {
    if (err instanceof CallError) return reply.code(err.statusCode).send({ error: err.message });
    if (err instanceof z.ZodError) return reply.code(400).send({ error: "validation_error", issues: err.issues });
    app.log.error(err);
    return reply.code(500).send({ error: "internal_error" });
  });

  app.get("/health", async () => ({ ok: true, mode: env.mode }));

  app.get("/api/stats", async (req) => {
    const userId = userIdFromReq(req);
    const startOfDay = new Date();
    startOfDay.setUTCHours(0, 0, 0, 0);
    const sinceIso = startOfDay.toISOString();
    const [screenedToday, spamBlockedToday, needAttention] = await Promise.all([
      repo.countCallsSince(userId, sinceIso),
      repo.countCallsSince(userId, sinceIso, { spam: true }),
      repo.countNeedAttention(userId, sinceIso),
    ]);
    return { screenedToday, spamBlockedToday, needAttention };
  });

  app.get("/api/calls", async (req) => {
    const userId = userIdFromReq(req);
    const list = await repo.listCalls(userId, 50);
    return list.map((c) => toPublicCall(c, false));
  });

  app.get<{ Params: { id: string } }>("/api/calls/:id", async (req, reply) => {
    const userId = userIdFromReq(req);
    const c = await repo.getCall(req.params.id);
    if (!c || c.userId !== userId) return reply.code(404).send({ error: "call not found" });
    return toPublicCall(c, true);
  });

  app.post<{ Params: { id: string } }>("/api/calls/:id/reply", async (req, reply) => {
    const userId = userIdFromReq(req);
    const body = z.object({ text: z.string().min(1) }).parse(req.body);
    await calls.reply(userId, req.params.id, body.text);
    return reply.code(204).send();
  });

  app.post<{ Params: { id: string } }>("/api/calls/:id/join", async (req) => {
    const userId = userIdFromReq(req);
    return calls.join(userId, req.params.id);
  });

  app.post<{ Params: { id: string } }>("/api/calls/:id/end", async (req, reply) => {
    const userId = userIdFromReq(req);
    await calls.end(userId, req.params.id);
    return reply.code(204).send();
  });

  app.get("/api/config", async (req, reply) => {
    const userId = userIdFromReq(req);
    const cfg = await repo.getConfig(userId);
    if (!cfg) return reply.code(404).send({ error: "config not found" });
    return cfg;
  });

  app.put("/api/config", async (req) => {
    const userId = userIdFromReq(req);
    const cfg = configSchema.parse(req.body);
    return repo.updateConfig(userId, cfg);
  });

  app.get("/api/instructions", async (req) => {
    const userId = userIdFromReq(req);
    return repo.listInstructions(userId);
  });

  app.post("/api/instructions", async (req, reply) => {
    const userId = userIdFromReq(req);
    const body = createInstructionSchema.parse(req.body);
    const created = await repo.createInstruction(userId, { id: randomUUID(), ...body });
    return reply.code(201).send(created);
  });

  app.put<{ Params: { id: string } }>("/api/instructions/:id", async (req, reply) => {
    const userId = userIdFromReq(req);
    const patch = patchInstructionSchema.parse(req.body);
    const updated = await repo.updateInstruction(userId, req.params.id, patch);
    if (!updated) return reply.code(404).send({ error: "instruction not found" });
    return updated;
  });

  app.delete<{ Params: { id: string } }>("/api/instructions/:id", async (req, reply) => {
    const userId = userIdFromReq(req);
    const ok = await repo.deleteInstruction(userId, req.params.id);
    if (!ok) return reply.code(404).send({ error: "instruction not found" });
    return reply.code(204).send();
  });

  app.post("/api/simulate-call", async (req, reply) => {
    const userId = userIdFromReq(req);
    const body = z
      .object({
        fromNumber: z.string().optional(),
        scenario: z.enum(["delivery", "spam", "medical"]).optional(),
      })
      .parse(req.body ?? {});
    const call = await startSimulatedCall(
      { userId, fromNumber: body.fromNumber, scenario: body.scenario, delayScale: env.simDelayScale },
      calls,
      repo,
    );
    return reply.code(201).send(toPublicCall(call as any, true));
  });

  app.post("/api/screening-event", async (req) => {
    const body = z.object({ fromNumber: z.string().min(1) }).parse(req.body);
    const rep = await repo.getReputation(body.fromNumber);
    const priorSpam = await repo.countSpamCallsFrom(body.fromNumber);
    const lastLabel = await repo.lastCallerLabel(body.fromNumber);
    const spamScore = Math.min(1, (rep?.spamScore ?? 0) + priorSpam * 0.15);
    const label = rep?.label ?? lastLabel ?? (spamScore >= 0.7 ? "Suspected spam" : "Unknown caller");
    return { label, spamScore: Number(spamScore.toFixed(2)) };
  });

  app.get("/ws", { websocket: true }, (socket, req) => {
    const q = (req.query as Record<string, unknown>) ?? {};
    const userId = typeof q.userId === "string" && q.userId.trim() ? q.userId.trim() : DEMO_USER_ID;
    hub.add(userId, socket);
  });
}
