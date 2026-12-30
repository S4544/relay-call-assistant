import { randomUUID } from "node:crypto";
import { getAuth } from "firebase-admin/auth";
import type { FastifyInstance } from "fastify";
import { z } from "zod";
import { getFirebaseAdminApp } from "../db/firestore.js";
import type { Repository } from "../db/repository.js";
import { DEMO_USER_ID, ensureUser } from "../db/seed.js";
import type { Env } from "../env.js";
import type { Hub } from "../hub.js";
import { CallError, toPublicCall, type CallService } from "../services/callService.js";
import { startSimulatedCall } from "../services/simulator.js";

async function resolveUserId(
  req: { headers: Record<string, unknown> },
  env: Env,
  repo: Repository,
): Promise<string> {
  const authHeader = req.headers.authorization;
  if (typeof authHeader === "string" && authHeader.startsWith("Bearer ") && env.firebaseProjectId) {
    const token = authHeader.slice(7).trim();
    if (token) {
      try {
        const decoded = await getAuth(getFirebaseAdminApp(env.firebaseProjectId)).verifyIdToken(token);
        await ensureUser(repo, decoded.uid);
        return decoded.uid;
      } catch {
        throw new CallError(401, "invalid firebase token");
      }
    }
  }
  const h = req.headers["x-user-id"];
  const uid = typeof h === "string" && h.trim() ? h.trim() : DEMO_USER_ID;
  if (uid !== DEMO_USER_ID) await ensureUser(repo, uid);
  return uid;
}

const nonEmptyOrDefault = (fallback: string) =>
  z.preprocess((v) => (typeof v === "string" && v.trim() ? v.trim() : fallback), z.string());

const configSchema = z.object({
  assistantName: nonEmptyOrDefault("Relay"),
  userName: nonEmptyOrDefault("User"),
  greeting: nonEmptyOrDefault("Hi, you've reached my AI assistant. Who's calling, and what's it about?"),
  voice: nonEmptyOrDefault("alloy"),
  screenUnknown: z.boolean(),
  globalSpamMute: z.boolean(),
  relayNumber: z.string().nullish().transform((v) => (v ?? "").trim()),
  userPhone: z.string().nullish().transform((v) => (v ?? "").trim()),
});

const createInstructionSchema = z.object({
  category: z.string().trim().min(1),
  text: z.string().trim().min(1),
  enabled: z.boolean().default(true),
});

const patchInstructionSchema = z.object({
  category: z.string().trim().min(1).nullish(),
  text: z.string().trim().min(1).nullish(),
  enabled: z.boolean().nullish(),
});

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
    const userId = await resolveUserId(req, env, repo);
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
    const userId = await resolveUserId(req, env, repo);
    const list = await repo.listCalls(userId, 50);
    return list.map((c) => toPublicCall(c, false));
  });

  app.get<{ Params: { id: string } }>("/api/calls/:id", async (req, reply) => {
    const userId = await resolveUserId(req, env, repo);
    const c = await repo.getCall(req.params.id);
    if (!c || c.userId !== userId) return reply.code(404).send({ error: "call not found" });
    return toPublicCall(c, true);
  });

  app.put<{ Params: { id: string } }>("/api/calls/:id", async (req, reply) => {
    const userId = await resolveUserId(req, env, repo);
    const existing = await repo.getCall(req.params.id);
    if (!existing || existing.userId !== userId) return reply.code(404).send({ error: "call not found" });
    const body = z
      .object({
        spam: z.boolean().nullish(),
        urgent: z.boolean().nullish(),
        callerLabel: z.string().trim().nullish(),
      })
      .parse(req.body ?? {});
    const updated = await calls.update(req.params.id, {
      ...(body.spam != null ? { spam: body.spam, intent: body.spam ? "spam" : existing.intent === "spam" ? "unknown" : existing.intent } : {}),
      ...(body.urgent != null ? { urgent: body.urgent } : {}),
      ...(body.callerLabel != null ? { callerLabel: body.callerLabel || null } : {}),
    });
    if (body.spam != null && existing.fromNumber && existing.fromNumber !== "Unknown") {
      const prev = await repo.getReputation(existing.fromNumber);
      await repo.upsertReputation({
        number: existing.fromNumber,
        spamScore: body.spam ? Math.max(0.85, prev?.spamScore ?? 0.85) : 0.1,
        label: body.spam ? "Reported Spam" : prev?.label ?? "Safe Caller",
        reports: (prev?.reports ?? 0) + (body.spam ? 1 : 0),
      });
    }
    return updated;
  });

  app.delete<{ Params: { id: string } }>("/api/calls/:id", async (req, reply) => {
    const userId = await resolveUserId(req, env, repo);
    const existing = await repo.getCall(req.params.id);
    if (!existing || existing.userId !== userId) return reply.code(404).send({ error: "call not found" });
    await repo.deleteCall(req.params.id);
    return reply.code(204).send();
  });

  app.post<{ Params: { id: string } }>("/api/calls/:id/reply", async (req, reply) => {
    const userId = await resolveUserId(req, env, repo);
    const body = z.object({ text: z.string().min(1) }).parse(req.body);
    await calls.reply(userId, req.params.id, body.text);
    return reply.code(204).send();
  });

  app.post<{ Params: { id: string } }>("/api/calls/:id/join", async (req) => {
    const userId = await resolveUserId(req, env, repo);
    return calls.join(userId, req.params.id);
  });

  app.post<{ Params: { id: string } }>("/api/calls/:id/end", async (req, reply) => {
    const userId = await resolveUserId(req, env, repo);
    await calls.end(userId, req.params.id);
    return reply.code(204).send();
  });

  app.get("/api/config", async (req, reply) => {
    const userId = await resolveUserId(req, env, repo);
    const cfg = await repo.getConfig(userId);
    if (!cfg) return reply.code(404).send({ error: "config not found" });
    return cfg;
  });

  app.put("/api/config", async (req) => {
    const userId = await resolveUserId(req, env, repo);
    const cfg = configSchema.parse(req.body);
    return repo.updateConfig(userId, cfg);
  });

  app.get("/api/instructions", async (req) => {
    const userId = await resolveUserId(req, env, repo);
    return repo.listInstructions(userId);
  });

  app.post("/api/instructions", async (req, reply) => {
    const userId = await resolveUserId(req, env, repo);
    const body = createInstructionSchema.parse(req.body);
    const created = await repo.createInstruction(userId, { id: randomUUID(), ...body });
    return reply.code(201).send(created);
  });

  app.put<{ Params: { id: string } }>("/api/instructions/:id", async (req, reply) => {
    const userId = await resolveUserId(req, env, repo);
    const rawPatch = patchInstructionSchema.parse(req.body);
    const patch = {
      ...(rawPatch.category != null ? { category: rawPatch.category } : {}),
      ...(rawPatch.text != null ? { text: rawPatch.text } : {}),
      ...(rawPatch.enabled != null ? { enabled: rawPatch.enabled } : {}),
    };
    const updated = await repo.updateInstruction(userId, req.params.id, patch);
    if (!updated) return reply.code(404).send({ error: "instruction not found" });
    return updated;
  });

  app.delete<{ Params: { id: string } }>("/api/instructions/:id", async (req, reply) => {
    const userId = await resolveUserId(req, env, repo);
    const ok = await repo.deleteInstruction(userId, req.params.id);
    if (!ok) return reply.code(404).send({ error: "instruction not found" });
    return reply.code(204).send();
  });

  app.post("/api/simulate-call", async (req, reply) => {
    const userId = await resolveUserId(req, env, repo);
    const body = z
      .object({
        fromNumber: z.string().nullish(),
        scenario: z.enum(["delivery", "spam", "medical"]).nullish(),
      })
      .parse(req.body ?? {});
    const call = await startSimulatedCall(
      { userId, fromNumber: body.fromNumber ?? undefined, scenario: body.scenario ?? undefined, delayScale: env.simDelayScale },
      calls,
      repo,
    );
    return reply.code(201).send(toPublicCall(call as any, true));
  });

  app.post("/api/analyze-call", async (req, reply) => {
    const userId = await resolveUserId(req, env, repo);
    const body = z
      .object({
        fromNumber: z.string().nullish().transform((v) => (v && v.trim() ? v.trim() : "Unknown")),
        callerLabel: z.string().nullish().transform((v) => (v && v.trim() ? v.trim() : null)),
        transcriptText: z.string().trim().min(1),
      })
      .parse(req.body);
    const call = await calls.start({
      userId,
      fromNumber: body.fromNumber,
      callerLabel: body.callerLabel,
    });
    const lines = body.transcriptText
      .split(/\r?\n/)
      .map((l) => l.trim())
      .filter(Boolean);
    for (const [idx, line] of lines.entries()) {
      const m = line.match(/^(caller|assistant|relay|user)\s*:\s*(.+)$/i);
      const speaker =
        m?.[1]?.toLowerCase() === "assistant" || m?.[1]?.toLowerCase() === "relay"
          ? "assistant"
          : m?.[1]?.toLowerCase() === "user"
            ? "user"
            : "caller";
      await calls.addTurn(call.id, speaker, m ? m[2] : line, idx * 1000);
    }
    const ended = await calls.finish(call.id, {
      hints: { callerLabel: body.callerLabel ?? null },
    });
    return reply.code(201).send(ended);
  });

  app.post("/api/screening-event", async (req) => {
    const userId = await resolveUserId(req, env, repo);
    const body = z
      .object({
        fromNumber: z.string().min(1),
        logCall: z.boolean().optional().default(true),
      })
      .parse(req.body);
    const rep = await repo.getReputation(body.fromNumber);
    const priorSpam = await repo.countSpamCallsFrom(body.fromNumber);
    const lastLabel = await repo.lastCallerLabel(body.fromNumber);
    const spamScore = Math.min(1, (rep?.spamScore ?? 0) + priorSpam * 0.15);
    const label = rep?.label ?? lastLabel ?? (spamScore >= 0.7 ? "Suspected spam" : "Unknown caller");
    if (body.logCall) {
      const isSpam = spamScore >= 0.7;
      const call = await calls.start({
        userId,
        fromNumber: body.fromNumber,
        callerLabel: label,
      });
      await calls.finish(call.id, {
        summary: {
          summary: isSpam
            ? `Incoming suspected spam call (${Math.round(spamScore * 100)}% risk).`
            : `Incoming call from ${label} (${body.fromNumber}).`,
          intent: isSpam ? "spam" : "unknown",
          urgent: false,
          spam: isSpam,
          actions: isSpam ? [] : ["call_back"],
          callerLabel: label,
        },
      });
    }
    return { label, spamScore: Number(spamScore.toFixed(2)) };
  });

  app.get("/api/guardians", async (req) => {
    const userId = await resolveUserId(req, env, repo);
    return repo.listGuardians(userId);
  });

  app.post("/api/guardians", async (req, reply) => {
    const userId = await resolveUserId(req, env, repo);
    const body = z
      .object({
        name: z.string().trim().min(1),
        phone: z.string().trim().min(3),
        relation: z.string().trim().optional().default("Family"),
      })
      .parse(req.body);
    const created = await repo.createGuardian(userId, { id: randomUUID(), ...body });
    return reply.code(201).send(created);
  });

  app.delete<{ Params: { id: string } }>("/api/guardians/:id", async (req, reply) => {
    const userId = await resolveUserId(req, env, repo);
    const ok = await repo.deleteGuardian(userId, req.params.id);
    if (!ok) return reply.code(404).send({ error: "guardian not found" });
    return reply.code(204).send();
  });

  app.get("/api/scam-feed", async () => {
    return repo.listReputations(30);
  });

  app.post("/api/scam-report", async (req, reply) => {
    await resolveUserId(req, env, repo);
    const body = z
      .object({
        fromNumber: z.string().trim().min(3),
        label: z.string().trim().min(1),
      })
      .parse(req.body);
    const prev = await repo.getReputation(body.fromNumber);
    const rep = {
      number: body.fromNumber,
      spamScore: Math.max(0.9, prev?.spamScore ?? 0.9),
      label: body.label,
      reports: (prev?.reports ?? 0) + 1,
    };
    await repo.upsertReputation(rep);
    return reply.code(201).send(rep);
  });

  app.post("/api/devices/fcm-token", async (req, reply) => {
    const userId = await resolveUserId(req, env, repo);
    const body = z.object({ token: z.string().min(1) }).parse(req.body);
    await repo.saveFcmToken(userId, body.token);
    return reply.code(204).send();
  });

  app.get("/api/transactions", async (req) => {
    const userId = await resolveUserId(req, env, repo);
    return repo.listTransactions(userId, 100);
  });

  app.post("/api/transactions", async (req, reply) => {
    const userId = await resolveUserId(req, env, repo);
    const body = z
      .object({
        amount: z.number().positive().optional(),
        type: z.enum(["debit", "credit"]).optional(),
        merchant: z.string().trim().optional(),
        category: z.enum(["Food", "Travel", "Shopping", "Bills", "Transfers", "Other"]).optional(),
        sourceApp: z.string().trim().optional(),
        rawText: z.string().trim().optional(),
      })
      .parse(req.body);

    const rawText = body.rawText ?? "";
    const parsed = parseUpiText(rawText);
    const amount = body.amount ?? parsed.amount;
    if (!amount || amount <= 0) {
      return reply.code(400).send({ error: "Could not detect amount. Enter amount manually." });
    }
    const merchant = body.merchant?.trim() || parsed.merchant || "UPI Payment";
    const type = body.type ?? parsed.type;
    const category = body.category ?? guessExpenseCategory(`${merchant} ${rawText}`);
    const tx = await repo.createTransaction(userId, {
      id: randomUUID(),
      amount,
      type,
      merchant,
      category,
      sourceApp: body.sourceApp?.trim() || "Manual",
      rawText,
      timestamp: new Date().toISOString(),
    });
    return reply.code(201).send(tx);
  });

  app.delete<{ Params: { id: string } }>("/api/transactions/:id", async (req, reply) => {
    const userId = await resolveUserId(req, env, repo);
    const ok = await repo.deleteTransaction(userId, req.params.id);
    if (!ok) return reply.code(404).send({ error: "transaction not found" });
    return reply.code(204).send();
  });

  app.get("/api/budget", async (req) => {
    const userId = await resolveUserId(req, env, repo);
    const monthlyBudget = await repo.getMonthlyBudget(userId);
    return { monthlyBudget };
  });

  app.put("/api/budget", async (req) => {
    const userId = await resolveUserId(req, env, repo);
    const body = z.object({ monthlyBudget: z.number().positive() }).parse(req.body);
    const monthlyBudget = await repo.setMonthlyBudget(userId, body.monthlyBudget);
    return { monthlyBudget };
  });

  app.get("/api/mandates", async (req) => {
    const userId = await resolveUserId(req, env, repo);
    return repo.listMandates(userId);
  });

  app.post("/api/mandates", async (req, reply) => {
    const userId = await resolveUserId(req, env, repo);
    const body = z
      .object({
        serviceName: z.string().trim().min(1),
        amount: z.number().positive(),
        appName: z.string().trim().default("UPI"),
        cycle: z.enum(["Monthly", "Yearly", "Weekly"]).default("Monthly"),
        status: z.enum(["Active", "Paused"]).default("Active"),
        nextDueAt: z.string().trim().default("Monthly"),
        rawText: z.string().trim().default(""),
      })
      .parse(req.body);
    const created = await repo.createMandate(userId, { id: randomUUID(), ...body });
    return reply.code(201).send(created);
  });

  app.put<{ Params: { id: string } }>("/api/mandates/:id", async (req, reply) => {
    const userId = await resolveUserId(req, env, repo);
    const body = z.object({ status: z.enum(["Active", "Paused"]) }).parse(req.body);
    const updated = await repo.updateMandateStatus(userId, req.params.id, body.status);
    if (!updated) return reply.code(404).send({ error: "mandate not found" });
    return updated;
  });

  app.delete<{ Params: { id: string } }>("/api/mandates/:id", async (req, reply) => {
    const userId = await resolveUserId(req, env, repo);
    const ok = await repo.deleteMandate(userId, req.params.id);
    if (!ok) return reply.code(404).send({ error: "mandate not found" });
    return reply.code(204).send();
  });

  app.get("/ws", { websocket: true }, async (socket, req) => {
    const q = (req.query as Record<string, unknown>) ?? {};
    let userId = typeof q.userId === "string" && q.userId.trim() ? q.userId.trim() : DEMO_USER_ID;
    const token = typeof q.token === "string" ? q.token.trim() : "";
    if (token && env.firebaseProjectId) {
      try {
        const decoded = await getAuth(getFirebaseAdminApp(env.firebaseProjectId)).verifyIdToken(token);
        userId = decoded.uid;
      } catch {
        socket.close(4401, "invalid token");
        return;
      }
    }
    hub.add(userId, socket);
  });
}

function parseUpiText(text: string): { amount: number | null; type: "debit" | "credit"; merchant: string } {
  const amountMatch = text.match(/(?:rs\.?|inr|₹)\s*([0-9,]+(?:\.[0-9]{1,2})?)/i);
  const amount = amountMatch ? Number(amountMatch[1].replace(/,/g, "")) : null;
  const isCredit = /\b(credited|received|refund|cashback|deposited)\b/i.test(text) && !/\b(debited|paid|sent|spent)\b/i.test(text);
  const merchantMatch = text.match(/\b(?:to|at|from|paid to|sent to)\s+([A-Za-z0-9 &._-]{2,32})/i);
  const merchant = merchantMatch ? merchantMatch[1].trim().replace(/[.,;]+$/, "") : "";
  return { amount: amount && Number.isFinite(amount) ? amount : null, type: isCredit ? "credit" : "debit", merchant };
}

function guessExpenseCategory(text: string): "Food" | "Travel" | "Shopping" | "Bills" | "Transfers" | "Other" {
  if (/\b(swiggy|zomato|cafe|coffee|tea|chai|restaurant|pizza|burger|food|bakery|blinkit|zepto|instamart)\b/i.test(text)) return "Food";
  if (/\b(uber|ola|rapido|metro|irctc|train|flight|petrol|diesel|fuel|fastag|bus|auto)\b/i.test(text)) return "Travel";
  if (/\b(amazon|flipkart|myntra|ajio|meesho|nykaa|dmart|reliance|mall|store|shop)\b/i.test(text)) return "Shopping";
  if (/\b(jio|airtel|vi|bsnl|electricity|bescom|tata power|water|gas|recharge|bill|netflix|spotify|wifi|broadband)\b/i.test(text)) return "Bills";
  if (/\b(upi|transfer|sent to|received from|paytm|gpay|phonepe)\b/i.test(text)) return "Transfers";
  return "Other";
}

