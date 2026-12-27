import { buildApp } from "./app.js";

async function main() {
  const { app, env } = await buildApp();
  await app.listen({ port: env.port, host: env.host });
  console.log(`Relay backend listening on http://${env.host}:${env.port} (mode=${env.mode})`);
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});
