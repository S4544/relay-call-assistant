import { afterEach, describe, expect, it } from "vitest";
import WebSocket from "ws";
import { buildApp, type BuiltApp } from "../src/app.js";

describe("Relay API & WebSocket", () => {
  let built: BuiltApp | undefined;

  afterEach(async () => {
    if (built) {
      await built.app.close();
      built = undefined;
    }
  });

  it("serves health, stats, seeded calls, config, and instructions CRUD", async () => {
    built = await buildApp({ dbPath: ":memory:", simDelayScale: 0 });
    const { app } = built;

    const health = await app.inject({ method: "GET", url: "/health" });
    expect(health.statusCode).toBe(200);
    expect(health.json()).toEqual({ ok: true, mode: "simulated" });

    const calls = await app.inject({ method: "GET", url: "/api/calls" });
    expect(calls.statusCode).toBe(200);
    expect(calls.json().length).toBeGreaterThanOrEqual(4);

    const created = await app.inject({
      method: "POST",
      url: "/api/instructions",
      payload: { category: "VIP", text: "Always let my mom ring through.", enabled: true },
    });
    expect(created.statusCode).toBe(201);
    const id = created.json().id;

    const updated = await app.inject({
      method: "PUT",
      url: `/api/instructions/${id}`,
      payload: { category: null, text: null, enabled: false },
    });
    expect(updated.statusCode).toBe(200);
    expect(updated.json().enabled).toBe(false);

    const cfgSaved = await app.inject({
      method: "PUT",
      url: "/api/config",
      payload: {
        assistantName: "",
        userName: "Alex",
        greeting: "",
        voice: "alloy",
        screenUnknown: true,
        globalSpamMute: true,
        relayNumber: "",
        userPhone: "",
      },
    });
    expect(cfgSaved.statusCode).toBe(200);
    expect(cfgSaved.json().assistantName).toBe("Relay");

    const analyzed = await app.inject({
      method: "POST",
      url: "/api/analyze-call",
      payload: { fromNumber: "+14155550199", callerLabel: null, transcriptText: "Hi, I have an Amazon delivery at the door." },
    });
    expect(analyzed.statusCode).toBe(201);
    expect(analyzed.json().intent).toBe("delivery");
    const callId = analyzed.json().id;

    const markedSpam = await app.inject({
      method: "PUT",
      url: `/api/calls/${callId}`,
      payload: { spam: true },
    });
    expect(markedSpam.statusCode).toBe(200);
    expect(markedSpam.json().spam).toBe(true);

    const delCall = await app.inject({ method: "DELETE", url: `/api/calls/${callId}` });
    expect(delCall.statusCode).toBe(204);

    const del = await app.inject({ method: "DELETE", url: `/api/instructions/${id}` });
    expect(del.statusCode).toBe(204);

    const screen = await app.inject({
      method: "POST",
      url: "/api/screening-event",
      payload: { fromNumber: "+18885550199" },
    });
    expect(screen.statusCode).toBe(200);
    expect(screen.json().spamScore).toBeGreaterThan(0.8);
  });

  it("streams simulated call events over WebSocket end-to-end", async () => {
    built = await buildApp({ dbPath: ":memory:", simDelayScale: 0 });
    const addr = await built.app.listen({ port: 0, host: "127.0.0.1" });
    const wsUrl = addr.replace("http://", "ws://") + "/ws?userId=demo";

    const events: any[] = [];
    const ws = new WebSocket(wsUrl);
    await new Promise<void>((resolve, reject) => {
      ws.once("open", resolve);
      ws.once("error", reject);
    });
    const endedPromise = new Promise<void>((resolve) => {
      ws.on("message", (raw) => {
        const msg = JSON.parse(raw.toString());
        events.push(msg);
        if (msg.type === "call_ended") resolve();
      });
    });

    const res = await fetch(`${addr}/api/simulate-call`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ fromNumber: null, scenario: "delivery" }),
    });
    expect(res.status).toBe(201);

    await endedPromise;
    ws.close();

    const types = events.map((e) => e.type);
    expect(types).toContain("call_started");
    expect(types).toContain("transcript");
    expect(types).toContain("intent");
    expect(types).toContain("call_ended");
  });

  it("manages family guardians and community scam feed", async () => {
    built = await buildApp({ dbPath: ":memory:", simDelayScale: 0 });
    const { app } = built;

    // Guardians CRUD
    const emptyGuardians = await app.inject({ method: "GET", url: "/api/guardians" });
    expect(emptyGuardians.statusCode).toBe(200);
    expect(emptyGuardians.json()).toEqual([]);

    const createdGuardian = await app.inject({
      method: "POST",
      url: "/api/guardians",
      payload: { name: "Papa", phone: "+919876543210", relation: "Father" },
    });
    expect(createdGuardian.statusCode).toBe(201);
    const guardianId = createdGuardian.json().id;
    expect(createdGuardian.json().name).toBe("Papa");
    expect(createdGuardian.json().relation).toBe("Father");

    const listGuardians = await app.inject({ method: "GET", url: "/api/guardians" });
    expect(listGuardians.statusCode).toBe(200);
    expect(listGuardians.json()).toHaveLength(1);

    const delGuardian = await app.inject({ method: "DELETE", url: `/api/guardians/${guardianId}` });
    expect(delGuardian.statusCode).toBe(204);

    // Scam feed & reporting
    const feed = await app.inject({ method: "GET", url: "/api/scam-feed" });
    expect(feed.statusCode).toBe(200);
    expect(feed.json().length).toBeGreaterThanOrEqual(1);

    const report = await app.inject({
      method: "POST",
      url: "/api/scam-report",
      payload: { fromNumber: "+919900112233", label: "Digital Arrest Scam" },
    });
    expect(report.statusCode).toBe(201);
    expect(report.json().number).toBe("+919900112233");
    expect(report.json().label).toBe("Digital Arrest Scam");
    expect(report.json().spamScore).toBeGreaterThanOrEqual(0.8);

    const marketingMsg = await app.inject({
      method: "POST",
      url: "/api/analyze-call",
      payload: {
        fromNumber: "WhatsApp",
        callerLabel: "PromoBot (WhatsApp)",
        transcriptText: "Exclusive pre-approved personal loan offer with 50% discount and cashback!",
      },
    });
    expect(marketingMsg.statusCode).toBe(201);
    expect(marketingMsg.json().intent).toBe("marketing");
  });

  it("tracks UPI transactions and monthly budget", async () => {
    built = await buildApp({ dbPath: ":memory:", simDelayScale: 0 });
    const { app } = built;

    const budgetGet = await app.inject({ method: "GET", url: "/api/budget" });
    expect(budgetGet.statusCode).toBe(200);
    expect(budgetGet.json().monthlyBudget).toBe(15000);

    const budgetPut = await app.inject({
      method: "PUT",
      url: "/api/budget",
      payload: { monthlyBudget: 25000 },
    });
    expect(budgetPut.statusCode).toBe(200);
    expect(budgetPut.json().monthlyBudget).toBe(25000);

    const createdTx = await app.inject({
      method: "POST",
      url: "/api/transactions",
      payload: {
        sourceApp: "GPay",
        rawText: "Paid Rs. 349.50 to Zomato via UPI",
      },
    });
    expect(createdTx.statusCode).toBe(201);
    expect(createdTx.json().amount).toBe(349.5);
    expect(createdTx.json().type).toBe("debit");
    expect(createdTx.json().category).toBe("Food");
    const txId = createdTx.json().id;

    const listTx = await app.inject({ method: "GET", url: "/api/transactions" });
    expect(listTx.statusCode).toBe(200);
    expect(listTx.json()).toHaveLength(1);

    const delTx = await app.inject({ method: "DELETE", url: `/api/transactions/${txId}` });
    expect(delTx.statusCode).toBe(204);

    // AutoPay mandates
    const mCreate = await app.inject({
      method: "POST",
      url: "/api/mandates",
      payload: { serviceName: "Netflix", amount: 199, appName: "GPay", cycle: "Monthly" },
    });
    expect(mCreate.statusCode).toBe(201);
    const mandateId = mCreate.json().id;
    expect(mCreate.json().appName).toBe("GPay");
    expect(mCreate.json().status).toBe("Active");

    const mPause = await app.inject({
      method: "PUT",
      url: `/api/mandates/${mandateId}`,
      payload: { status: "Paused" },
    });
    expect(mPause.statusCode).toBe(200);
    expect(mPause.json().status).toBe("Paused");

    const mDel = await app.inject({ method: "DELETE", url: `/api/mandates/${mandateId}` });
    expect(mDel.statusCode).toBe(204);
  });
});

