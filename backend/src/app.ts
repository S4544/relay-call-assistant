import formbody from "@fastify/formbody";
import websocket from "@fastify/websocket";
import Fastify, { type FastifyInstance } from "fastify";
import { FirestoreRepository } from "./db/firestore.js";
import { PostgresRepository } from "./db/postgres.js";
import type { Repository } from "./db/repository.js";
import { seed } from "./db/seed.js";
import { SqliteRepository } from "./db/sqlite.js";
import { loadEnv, type Env } from "./env.js";
import { Hub } from "./hub.js";
import { registerApiRoutes } from "./routes/api.js";
import { registerTwilioRoutes } from "./routes/twilio.js";
import { CallService } from "./services/callService.js";

export interface BuiltApp {
  app: FastifyInstance;
  env: Env;
  repo: Repository;
  hub: Hub;
  calls: CallService;
}

export async function buildApp(envOverrides: Partial<Env> = {}): Promise<BuiltApp> {
  const env = loadEnv(envOverrides);
  const repo: Repository =
    env.firestoreDatabaseId && env.dbPath !== ":memory:"
      ? new FirestoreRepository(env.firebaseProjectId, env.firestoreDatabaseId)
      : env.databaseUrl
        ? new PostgresRepository(env.databaseUrl)
        : new SqliteRepository(env.dbPath);
  await seed(repo);

  const hub = new Hub();
  const calls = new CallService(repo, hub, {
    apiKey: env.openaiApiKey,
    model: env.openaiSummaryModel,
    geminiApiKey: env.geminiApiKey,
    geminiModel: env.geminiModel,
    firebaseProjectId: env.firebaseProjectId,
  });

  const app = Fastify({ logger: process.env.NODE_ENV !== "test" });
  await app.register(formbody);
  await app.register(websocket);

  await registerApiRoutes(app, { env, repo, hub, calls });
  await registerTwilioRoutes(app, { env, repo, calls });

  app.addHook("onClose", async () => {
    hub.closeAll();
    await repo.close();
  });

  return { app, env, repo, hub, calls };
}
