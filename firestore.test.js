import { createRequire } from "node:module";
import { test, before, after, beforeEach } from "node:test";
import fs from "node:fs";

const require = createRequire(import.meta.url);
const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";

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

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 1000);

  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("transactions").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx_1")
      .set({
        userId: ALICE_UID,
        merchant: "7-Eleven",
        amountCents: 450,
        category: "CONVENIENCE",
        paymentSource: "GOOGLE_PAY",
        note: "",
        occurredAtMillis: Date.now(),
        needsReview: false,
        createdAt: past,
        updatedAt: past,
      })
  );
});

test("Authenticated owner can create, list, partially update, and delete transactions", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email_verified: true }).firestore();
  const unverifiedAliceDb = testEnv.authenticatedContext(ALICE_UID, { email_verified: false }).firestore();
  const created = new Date(Date.now() - 5000);
  const txRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("transactions")
    .doc("tx_1");

  // Empty list query works without undefined resource.data errors
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("transactions").get()
  );

  // Unverified user cannot write
  await assertFails(
    unverifiedAliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx_unverified")
      .set({
        userId: ALICE_UID,
        merchant: "Shell Station",
        amountCents: 3850,
        category: "TRANSPORT_FUEL",
        paymentSource: "CREDIT_CARD",
        note: "",
        occurredAtMillis: Date.now() - 2000,
        needsReview: false,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Create without rawSnippet or tripId (optional omitted)
  await assertSucceeds(
    txRef.set({
      userId: ALICE_UID,
      merchant: "Shell Station",
      amountCents: 3850,
      category: "TRANSPORT_FUEL",
      paymentSource: "CREDIT_CARD",
      note: "Highway refill",
      occurredAtMillis: Date.now() - 2000,
      needsReview: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update attaching tripId and confirming review
  await assertSucceeds(
    txRef.update({
      category: "TRANSPORT_FUEL",
      tripId: "trip_tokyo_2026",
      needsReview: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Detach tripId using FieldValue.delete()
  const FieldValue = aliceDb.constructor.FieldValue;
  if (FieldValue && typeof FieldValue.delete === "function") {
    await assertSucceeds(
      txRef.update({
        tripId: FieldValue.delete(),
        updatedAt: new Date(Date.now() - 800),
      })
    );
  }

  // Reject ghost field
  await assertFails(
    txRef.update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject mutating createdAt
  await assertFails(
    txRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject @DocumentId "id" key in body
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx_2")
      .set({
        id: "tx_2",
        userId: ALICE_UID,
        merchant: "Jollibee",
        amountCents: 990,
        category: "FOOD",
        paymentSource: "GOOGLE_PAY",
        note: "",
        occurredAtMillis: Date.now(),
        needsReview: false,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Reject future tampered timestamp
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx_future")
      .set({
        userId: ALICE_UID,
        merchant: "Apple Store",
        amountCents: 19900,
        category: "GADGETS",
        paymentSource: "CREDIT_CARD",
        note: "",
        occurredAtMillis: Date.now(),
        needsReview: false,
        createdAt: new Date(Date.now() + 60000),
        updatedAt: new Date(Date.now() + 60000),
      })
  );

  await assertSucceeds(txRef.delete());
});

test("Cross-user isolation blocks Bob from Alice's transactions, trips, budgets, presets, rules, and settings", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email_verified: true }).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("budgets")
      .doc("FOOD")
      .set({
        userId: ALICE_UID,
        category: "FOOD",
        monthlyLimitCents: 50000,
        createdAt: now,
        updatedAt: now,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("trips")
      .doc("trip_boracay")
      .set({
        userId: ALICE_UID,
        name: "Boracay Weekend",
        startDateMillis: Date.now() - 86400000,
        endDateMillis: Date.now() + 86400000,
        budgetCents: 1500000,
        currencyCode: "PHP",
        exchangeRateToHome: 1.0,
        note: "Flights & hotel",
        createdAt: now,
        updatedAt: now,
      })
  );

  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("budgets").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("trips").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("trips")
      .doc("trip_boracay")
      .update({ name: "Hacked", updatedAt: now })
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("budgets")
      .doc("FOOD")
      .update({ monthlyLimitCents: 100, updatedAt: now })
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("settings")
      .doc("preferences")
      .set({
        userId: ALICE_UID,
        monthlyIncomeCents: 400000,
        monthlyBudgetCents: 250000,
        currencyCode: "USD",
        githubRepo: "",
        createdAt: now,
        updatedAt: now,
      })
  );
});

test("Owner can manage trips, budgets, recurringPresets, merchantRules, and settings with activeTripId", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email_verified: true }).firestore();
  const now = new Date(Date.now() - 2000);

  const tripRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("trips")
    .doc("trip_tokyo");

  await assertSucceeds(
    tripRef.set({
      userId: ALICE_UID,
      name: "Tokyo Autumn",
      startDateMillis: Date.now() - 100000,
      endDateMillis: Date.now() + 500000,
      budgetCents: 12000000,
      currencyCode: "JPY",
      exchangeRateToHome: 0.38,
      note: "Food & JR pass",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject invalid trip end date before start date
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("trips")
      .doc("trip_bad_dates")
      .set({
        userId: ALICE_UID,
        name: "Invalid Dates",
        startDateMillis: 200000,
        endDateMillis: 100000,
        budgetCents: 0,
        currencyCode: "PHP",
        exchangeRateToHome: 1.0,
        note: "",
        createdAt: now,
        updatedAt: now,
      })
  );

  // Update trip budget and note
  await assertSucceeds(
    tripRef.update({
      budgetCents: 15000000,
      note: "Updated budget",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("recurringPresets")
      .doc("preset_coffee")
      .set({
        userId: ALICE_UID,
        label: "Morning Coffee",
        merchant: "Blue Bottle",
        amountCents: 550,
        category: "FOOD",
        paymentSource: "GOOGLE_PAY",
        createdAt: now,
        updatedAt: now,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("merchantRules")
      .doc("rule_1")
      .set({
        userId: ALICE_UID,
        merchantKeyword: "7-eleven",
        category: "CONVENIENCE",
        createdAt: now,
        updatedAt: now,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("settings")
      .doc("preferences")
      .set({
        userId: ALICE_UID,
        monthlyIncomeCents: 450000,
        monthlyBudgetCents: 220000,
        currencyCode: "USD",
        githubRepo: "gianrufin/sageledger",
        createdAt: now,
        updatedAt: now,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("settings")
      .doc("preferences")
      .update({
        monthlyBudgetCents: 240000,
        activeTripId: "trip_tokyo",
        updatedAt: new Date(Date.now() - 500),
      })
  );

  // Clear activeTripId
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("settings")
      .doc("preferences")
      .update({
        activeTripId: "",
        updatedAt: new Date(Date.now() - 200),
      })
  );

  await assertSucceeds(tripRef.delete());
});

test("Owner can manage custom categories and use expanded or custom category IDs across collections", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email_verified: true }).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 2000);

  const catRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("categories")
    .doc("cat_pets_vet");

  // Unauthenticated blocked
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("categories").get()
  );

  // Create custom category
  await assertSucceeds(
    catRef.set({
      userId: ALICE_UID,
      name: "Pet Vet & Grooming",
      shortLabel: "Vet Care",
      iconKey: "pets",
      colorHex: "#A855F7",
      defaultBudgetCents: 20000,
      builtInOverride: false,
      sortOrder: 100,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Update mutable fields
  await assertSucceeds(
    catRef.update({
      name: "Pet Care & Vet",
      shortLabel: "Pets Plus",
      iconKey: "pets",
      colorHex: "#EC4899",
      defaultBudgetCents: 25000,
      sortOrder: 101,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject mutating builtInOverride
  await assertFails(
    catRef.update({
      builtInOverride: true,
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Reject invalid colorHex
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("categories")
      .doc("cat_bad_color")
      .set({
        userId: ALICE_UID,
        name: "Bad Color",
        shortLabel: "Bad",
        iconKey: "star",
        colorHex: "purple",
        defaultBudgetCents: 1000,
        builtInOverride: false,
        sortOrder: 102,
        createdAt: now,
        updatedAt: now,
      })
  );

  // Reject ghost field
  await assertFails(
    catRef.update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Cross-user isolation
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("categories").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("categories").doc("cat_pets_vet").delete()
  );

  // Custom & expanded built-in category IDs work across transactions, budgets, presets, and rules
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx_custom_cat")
      .set({
        userId: ALICE_UID,
        merchant: "Happy Paws Clinic",
        amountCents: 4500,
        category: "cat_pets_vet",
        paymentSource: "CREDIT_CARD",
        note: "Annual vaccines",
        occurredAtMillis: Date.now() - 1000,
        needsReview: false,
        createdAt: now,
        updatedAt: now,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx_entertainment")
      .set({
        userId: ALICE_UID,
        merchant: "IMAX Cinema",
        amountCents: 1800,
        category: "ENTERTAINMENT",
        paymentSource: "E_WALLET",
        note: "",
        occurredAtMillis: Date.now() - 900,
        needsReview: false,
        createdAt: now,
        updatedAt: now,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("budgets")
      .doc("cat_pets_vet")
      .set({
        userId: ALICE_UID,
        category: "cat_pets_vet",
        monthlyLimitCents: 25000,
        createdAt: now,
        updatedAt: now,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("merchantRules")
      .doc("rule_vet")
      .set({
        userId: ALICE_UID,
        merchantKeyword: "happy paws",
        category: "cat_pets_vet",
        createdAt: now,
        updatedAt: now,
      })
  );

  await assertSucceeds(catRef.delete());
});

