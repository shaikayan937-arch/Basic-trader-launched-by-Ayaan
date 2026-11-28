const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_trader_123";
const BOB_UID = "bob_trader_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated user: cannot read or write user accounts, holdings, or trades", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("holdings").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("trades").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .set({
        userId: ALICE_UID,
        displayName: "Rogue",
        cashBalanceUsd: 10000,
        openMarket24x7: true,
        highRiskMode: true,
        xp: 0,
        completedLessonIds: [],
        claimedQuizIds: [],
        createdAt: new Date(Date.now() - 1000),
        updatedAt: new Date(Date.now() - 1000),
      })
  );
});

test("UserAccount: owner create, partial update, and security guards", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .set({
        userId: ALICE_UID,
        displayName: "Ayaan",
        cashBalanceUsd: 10000.0,
        openMarket24x7: true,
        highRiskMode: true,
        xp: 0,
        completedLessonIds: [],
        claimedQuizIds: [],
        createdAt: created,
        updatedAt: created,
      })
  );

  // Partial update on mutable fields succeeds
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .update({
        cashBalanceUsd: 9750.0,
        xp: 15,
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  // Rejects immutable createdAt modification
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .update({
        createdAt: new Date(Date.now() - 500),
        updatedAt: new Date(Date.now() - 500),
      })
  );

  // Rejects ghost field injection (shadow update test)
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .update({
        isAdmin: true,
        updatedAt: new Date(Date.now() - 500),
      })
  );

  // Rejects negative cash balance
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .update({
        cashBalanceUsd: -100.0,
        updatedAt: new Date(Date.now() - 500),
      })
  );

  // Rejects listing /users root collection
  await assertFails(aliceDb.collection("users").get());
});

test("Holdings: owner create, partial update with optional SL/TP, and delete", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Create without optional SL/TP (keys omitted cleanly)
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("holdings")
      .doc("RELIANCE")
      .set({
        userId: ALICE_UID,
        symbol: "RELIANCE",
        shares: 32.89,
        avgCostUsd: 15.2,
        leverage: 2,
        marginUsedUsd: 250.0,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Partial update adding stopLossPct & takeProfitPct
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("holdings")
      .doc("RELIANCE")
      .update({
        shares: 45.0,
        marginUsedUsd: 350.0,
        stopLossPct: 5.0,
        takeProfitPct: 15.0,
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  // Subcollection list query succeeds for owner
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("holdings").get()
  );

  // Rejects invalid leverage > 5
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("holdings")
      .doc("TCS")
      .set({
        userId: ALICE_UID,
        symbol: "TCS",
        shares: 2.0,
        avgCostUsd: 48.5,
        leverage: 10,
        marginUsedUsd: 97.0,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Rejects tampered future timestamp
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("holdings")
      .doc("INFY")
      .set({
        userId: ALICE_UID,
        symbol: "INFY",
        shares: 5.0,
        avgCostUsd: 22.1,
        leverage: 1,
        marginUsedUsd: 110.5,
        createdAt: new Date(Date.now() + 60000),
        updatedAt: new Date(Date.now() + 60000),
      })
  );

  // Owner can delete closed holding
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("holdings")
      .doc("RELIANCE")
      .delete()
  );
});

test("Trades: owner create and list query succeed, updates forbidden, @DocumentId key rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("trades")
      .doc("trade_1")
      .set({
        userId: ALICE_UID,
        symbol: "RELIANCE",
        actionType: "BUY",
        shares: 16.44,
        priceUsd: 15.2,
        totalUsd: 250.0,
        leverage: 1,
        pnlUsd: 0.0,
        note: "1x Margin $250.00",
        createdAt: now,
      })
  );

  // Matches Kotlin ordered query
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("trades")
      .orderBy("createdAt", "desc")
      .limit(100)
      .get()
  );

  // Rejects updating immutable trade ledger
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("trades")
      .doc("trade_1")
      .update({ pnlUsd: 9999.0 })
  );

  // Rejects writing @DocumentId `id` field
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("trades")
      .doc("trade_2")
      .set({
        id: "trade_2",
        userId: ALICE_UID,
        symbol: "TCS",
        actionType: "BUY",
        shares: 2.0,
        priceUsd: 48.5,
        totalUsd: 97.0,
        leverage: 1,
        pnlUsd: 0.0,
        note: "1x Margin",
        createdAt: now,
      })
  );
});

test("Cross-user isolation: Bob cannot read or write Alice's data", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const ts = new Date(Date.now() - 5000);
    await db
      .collection("users")
      .doc(ALICE_UID)
      .set({
        userId: ALICE_UID,
        displayName: "Alice",
        cashBalanceUsd: 10000.0,
        openMarket24x7: true,
        highRiskMode: true,
        xp: 0,
        completedLessonIds: [],
        claimedQuizIds: [],
        createdAt: ts,
        updatedAt: ts,
      });
    await db
      .collection("users")
      .doc(ALICE_UID)
      .collection("holdings")
      .doc("TCS")
      .set({
        userId: ALICE_UID,
        symbol: "TCS",
        shares: 2.0,
        avgCostUsd: 48.5,
        leverage: 1,
        marginUsedUsd: 97.0,
        createdAt: ts,
        updatedAt: ts,
      });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({ cashBalanceUsd: 0 })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("holdings").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("holdings")
      .doc("TCS")
      .delete()
  );
});
