const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_upi_123";
const BOB_UID = "bob_upi_456";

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

test("Unauthenticated user cannot read or write bank accounts or transactions", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("accounts").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("transactions").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("accounts").doc("hdfc_primary").set({
      userId: ALICE_UID,
      bankName: "HDFC Bank",
      maskedAccount: "•••• 4821",
      upiId: "alice@okhdfcbank",
      holderName: "Alice",
      balancePaise: 10000000,
      upiPin: "1234",
      primary: true,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Authenticated owner can initialize accounts, update balance/PIN, and create immutable transactions", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  // Mirror FirestorePaymentRepository.initializeAccountsIfNeeded
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("accounts").doc("hdfc_primary").set({
      userId: ALICE_UID,
      bankName: "HDFC Bank",
      maskedAccount: "•••• 4821",
      upiId: "alice@okhdfcbank",
      holderName: "Alice Sharma",
      phoneNumber: "9876543210",
      balancePaise: 10000000,
      upiPin: "1234",
      primary: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Mirror partial balance update from runTransaction
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("accounts").doc("hdfc_primary").update({
      balancePaise: 9500000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Mirror partial PIN update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("accounts").doc("hdfc_primary").update({
      upiPin: "5678",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Mirror immutable transaction creation (no note when blank)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_001").set({
      userId: ALICE_UID,
      recipientName: "Chai Point",
      recipientBankingName: "CHAI POINT",
      recipientUpiId: "chaipoint@okicici",
      recipientBankName: "ICICI Bank",
      senderName: "Alice Sharma",
      senderBankName: "HDFC Bank",
      senderMaskedAccount: "•••• 4821",
      amountPaise: 500000,
      utrNumber: "433819204851",
      txType: "PAYMENT",
      status: "SUCCESS",
      direction: "DEBIT",
      createdAt: new Date(Date.now() - 1000),
    })
  );

  // Mirror list queries
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("accounts").get()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("transactions").orderBy("createdAt", "desc").get()
  );
});

test("Rejects cross-user access, ghost fields, immutable tampering, and transaction mutations", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("accounts").doc("hdfc_primary").set({
      userId: ALICE_UID,
      bankName: "HDFC Bank",
      maskedAccount: "•••• 4821",
      upiId: "alice@okhdfcbank",
      holderName: "Alice",
      balancePaise: 10000000,
      upiPin: "1234",
      primary: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cross-user denial
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("accounts").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("accounts").doc("hdfc_primary").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("accounts").doc("hdfc_primary").update({
      balancePaise: 0,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Ghost field & @DocumentId `id` rejection
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("accounts").doc("hdfc_bad").set({
      id: "hdfc_bad",
      userId: ALICE_UID,
      bankName: "HDFC Bank",
      maskedAccount: "•••• 4821",
      upiId: "alice@okhdfcbank",
      holderName: "Alice",
      balancePaise: 10000000,
      upiPin: "1234",
      primary: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Immutable createdAt rejection on update
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("accounts").doc("hdfc_primary").update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Immutable transaction update/delete rejection
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_002").set({
      userId: ALICE_UID,
      recipientName: "Zomato",
      recipientBankingName: "ZOMATO LTD",
      recipientUpiId: "zomato@okaxis",
      recipientBankName: "Axis Bank",
      senderName: "Alice",
      senderBankName: "HDFC Bank",
      senderMaskedAccount: "•••• 4821",
      amountPaise: 25000,
      note: "Lunch",
      utrNumber: "519203847561",
      txType: "PAYMENT",
      status: "SUCCESS",
      direction: "DEBIT",
      createdAt: ts,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_002").update({
      amountPaise: 100,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_002").delete()
  );
});
