const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_trader_01";
const BOB_UID = "bob_trader_02";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msAgo = 5000) {
  return new Date(Date.now() - msAgo);
}

function validStrategy(uid) {
  const ts = pastDate();
  return {
    userId: uid,
    name: "EMA 9/21 + RSI Confluence",
    description: "Dual EMA crossover with RSI confirmation.",
    category: "CONFLUENCE",
    indicators: ["EMA 9", "EMA 21", "RSI 14"],
    callConditions: ["EMA 9 > EMA 21", "RSI 14 > 52"],
    putConditions: ["EMA 9 < EMA 21", "RSI 14 < 48"],
    confirmationRules: ["Candle close confirms direction"],
    invalidConditions: ["Doji exhaustion bar"],
    timeframeSeconds: 60,
    expirySeconds: 60,
    entryTimingLabel: "Next candle open after confirmation",
    entryWindowSecondsBeforeClose: 5,
    riskFilter: "Avoid low-volatility flat ranges",
    enabled: true,
    builtIn: false,
    totalBacktestTrades: 40,
    backtestWinRate: 57.5,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validSignal(uid) {
  const ts = pastDate();
  return {
    userId: uid,
    platform: "Pocket Option",
    asset: "EUR/USD",
    marketType: "REGULAR",
    timeframeSeconds: 60,
    expirySeconds: 60,
    direction: "CALL",
    strategyId: "ema_rsi_pa",
    strategyName: "EMA 9 + EMA 21 + RSI 14",
    confidenceScore: 64.0,
    confidenceSource: "Sampled historical model backtest (40 bars)",
    entryWindowLabel: "Wait for candle close confirmation",
    reasons: ["EMA 9 above EMA 21", "RSI momentum above 52"],
    candlePattern: "Bullish Engulfing",
    status: "ACTIVE",
    dataSourceType: "TECHNICAL_ANALYSIS",
    notes: "Signal only - manual verification required",
    createdAt: ts,
    updatedAt: ts,
  };
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: { rules, host: emulatorHost, port: emulatorPort },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated user cannot read or write any collection", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("strategies").get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("signals").doc("sig_1").set(validSignal(ALICE_UID)));
});

test("Owner can create and update profile; cross-user denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Quant",
      dailyRiskLimitPct: 3.0,
      maxConsecutiveLosses: 3,
      cooldownMinutes: 30,
      sessionLimitTrades: 12,
      voiceLanguage: "en-US",
      voiceAlertsEnabled: true,
      voiceGender: "AUTO",
      alertVolume: 0.85,
      selectedPlatform: "Quotex",
      selectedTimeframeSeconds: 60,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      voiceLanguage: "gu-IN",
      updatedAt: pastDate(1000),
    })
  );

  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Hijack", updatedAt: pastDate(1000) }));
});

test("Strategies enforce schema, owner isolation, and reject ghost/id fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("strategies").doc("strat_1").set(validStrategy(ALICE_UID))
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("strategies").get()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("strategies").doc("strat_1").update({
      enabled: false,
      updatedAt: pastDate(1000),
    })
  );

  // Reject ghost field & @DocumentId 'id' leak
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("strategies").doc("strat_2").set({
      ...validStrategy(ALICE_UID),
      id: "strat_2",
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("strategies").doc("strat_3").set({
      ...validStrategy(ALICE_UID),
      createdAt: new Date(Date.now() + 60000),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("strategies").doc("strat_1").get()
  );
});

test("Signals enforce terminal state locking after WON/LOST", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("signals").doc("sig_1").set(validSignal(ALICE_UID))
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("signals").doc("sig_1").update({
      status: "WON",
      notes: "Verified manually by user",
      updatedAt: pastDate(1000),
    })
  );
  // Once settled as WON, subsequent status mutations must be blocked
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("signals").doc("sig_1").update({
      status: "LOST",
      updatedAt: pastDate(500),
    })
  );
});

test("Journal entries support owner CRUD and reject invalid emotions or cross-user reads", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("journal").doc("j_1").set({
      userId: ALICE_UID,
      asset: "EUR/USD",
      platform: "Deriv",
      direction: "CALL",
      outcome: "WIN",
      strategyName: "EMA 9 + EMA 21",
      timeframeSeconds: 60,
      stakeRiskPct: 1.5,
      pnlAmount: 12.75,
      emotion: "DISCIPLINED",
      notes: "Followed pullback setup cleanly.",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("journal").doc("j_1").get()
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("journal").doc("j_2").set({
      userId: ALICE_UID,
      asset: "GBP/USD",
      platform: "Quotex",
      direction: "PUT",
      outcome: "LOSS",
      strategyName: "RSI 14",
      timeframeSeconds: 60,
      stakeRiskPct: 1.0,
      pnlAmount: -10.0,
      emotion: "INVALID_EMOTION",
      notes: "Bad enum",
      createdAt: ts,
      updatedAt: ts,
    })
  );
});
