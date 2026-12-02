const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_shop_123";
const BOB_UID = "bob_shop_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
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

test("Unauthenticated user: denied all reads and writes", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("products").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("bills").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("products").doc("prod_1").set({
      userId: ALICE_UID,
      name: "Toor Dal",
      category: "Grains",
      barcode: "KF-1001",
      unitType: "LOOSE",
      sellingPrice: 140.0,
      costPrice: 110.0,
      stockQty: 25.0,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("ShopProfile: owner create, partial update, cross-user denial, and ghost-field rejection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      shopName: "Sharma Kirana Store",
      ownerName: "Rajesh Sharma",
      upiId: "sharmakirana@upi",
      phone: "9876543210",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      shopName: "Sharma Supermart",
      upiId: "sharmamart@okicici",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      shopName: "Future Shop",
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Cross-user isolation
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ shopName: "Hijacked" }));
});

test("Products: Kotlin create, update, stock decrement, and invalid payloads", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  // Valid create (no @DocumentId `id` key)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("products").doc("prod_dal").set({
      userId: ALICE_UID,
      name: "Toor Dal Premium",
      category: "Pulses & Dal",
      barcode: "KF-DAL-01",
      unitType: "LOOSE",
      sellingPrice: 150.0,
      costPrice: 120.0,
      stockQty: 50.0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // List own products (even empty/unfiltered subcollection query succeeds for owner)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("products").get()
  );

  // Partial stock update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("products").doc("prod_dal").update({
      stockQty: 48.8,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject @DocumentId `id` field in payload
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("products").doc("prod_2").set({
      id: "prod_2",
      userId: ALICE_UID,
      name: "Parle-G",
      category: "Snacks",
      barcode: "8901719110016",
      unitType: "PACK",
      sellingPrice: 10.0,
      costPrice: 8.5,
      stockQty: 100.0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject invalid unitType
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("products").doc("prod_3").set({
      userId: ALICE_UID,
      name: "Bad Unit",
      category: "Snacks",
      barcode: "123456",
      unitType: "LITER",
      sellingPrice: 10.0,
      costPrice: 8.0,
      stockQty: 10.0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Cross-user denial
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("products").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("products").doc("prod_dal").delete());
});

test("Bills: Kotlin create, list, immutability, and cross-user denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("bills").doc("bill_101").set({
      userId: ALICE_UID,
      billNumber: "KF-1001",
      customerName: "Walk-in Customer",
      paymentMethod: "UPI",
      subtotal: 180.0,
      discountAmount: 10.0,
      finalTotal: 170.0,
      totalCost: 138.0,
      netProfit: 32.0,
      itemCount: 2,
      items: [
        {
          productId: "prod_1",
          name: "Amul Butter",
          unitType: "PACK",
          quantityLabel: "1 pack",
          quantityUnits: 1.0,
          unitPrice: 56.0,
          costPrice: 48.0,
          originalLineTotal: 56.0,
          discountedLineTotal: 52.89,
          lineProfit: 4.89,
        },
        {
          productId: "prod_dal",
          name: "Toor Dal",
          unitType: "LOOSE",
          quantityLabel: "1.20 kg",
          quantityUnits: 1.2,
          unitPrice: 103.33,
          costPrice: 75.0,
          originalLineTotal: 124.0,
          discountedLineTotal: 117.11,
          lineProfit: 27.11,
        },
      ],
      createdAt: created,
    })
  );

  // List own bills
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("bills").get()
  );

  // Finalized bills are immutable
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("bills").doc("bill_101").update({
      finalTotal: 100.0,
    })
  );

  // Cross-user isolation
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("bills").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("bills").doc("bill_101").get());
});

test("AuditLogs: owner create/list succeed; immutable update/delete and cross-user fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("logs").doc("log_1").set({
      userId: ALICE_UID,
      eventType: "BILL_CREATED",
      title: "Bill #KF-1001 finalized",
      details: "2 items • UPI • Profit ₹32",
      amount: 170.0,
      refId: "bill_101",
      createdAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("logs").get()
  );

  // Immutable audit logs cannot be updated or deleted
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("logs").doc("log_1").update({
      title: "Tampered log",
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("logs").doc("log_1").delete()
  );

  // Cross-user isolation
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("logs").get());
});

