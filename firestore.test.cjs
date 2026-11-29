const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_minishop_1";
const BOB_UID = "bob_minishop_2";
const ADMIN_UID = "owner_admin_1";
const ADMIN_EMAIL = "phonethipkhommavong@gmail.com";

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

function pastDate(offsetMs = 2000) {
  return new Date(Date.now() - offsetMs);
}

async function seedAliceAccount() {
  const aliceDb = testEnv
    .authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true })
    .firestore();
  const created = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      customerId: "CUS-alice123",
      displayName: "Alice Member",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("private")
      .doc("profile")
      .set({
        ownerUid: ALICE_UID,
        customerId: "CUS-alice123",
        fullName: "Alice Member",
        phone: "0205551234",
        otpVerified: true,
        termsAccepted: true,
        registeredAt: "29/11/2026 10:00",
        addresses: [],
        bankAccounts: [],
        createdAt: created,
        updatedAt: created,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("state")
      .doc("workspace")
      .set({
        ownerUid: ALICE_UID,
        customerId: "CUS-alice123",
        cart: [],
        welcomeCouponClaimed: false,
        language: "lo",
        notifications: [],
        createdAt: created,
        updatedAt: created,
      })
  );

  return { aliceDb, created };
}

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("orders").where("ownerUid", "==", ALICE_UID).get());
  await assertFails(unauthDb.collection("products").get());
  await assertFails(unauthDb.collection("settings").doc("receiving_bank").get());
});

test("User account initialization, partial updates, and cross-user isolation", async () => {
  const { aliceDb } = await seedAliceAccount();
  const bobDb = testEnv
    .authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true })
    .firestore();

  // Alice can update her own private profile (Kotlin ShopRepository.updateProfile parity)
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("private")
      .doc("profile")
      .update({
        fullName: "Alice Updated",
        phone: "0209998888",
        addresses: [
          {
            id: "addr-1",
            label: "Home",
            carrierId: "hal",
            province: "ນະຄອນຫຼວງວຽງຈັນ",
            district: "ເມືອງຈັນທະບູລີ",
            branchName: "HAL Vientiane",
            shippingBranch: "HAL Logistics",
          },
        ],
        bankAccounts: [],
        updatedAt: pastDate(1000),
      })
  );

  // Alice can update her workspace state (Kotlin ShopRepository.saveWorkspaceState parity)
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("state")
      .doc("workspace")
      .update({
        cart: [],
        welcomeCouponClaimed: true,
        language: "en",
        notifications: [],
        updatedAt: pastDate(1000),
      })
  );

  // Bob cannot read or write Alice's PII profile or workspace
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("private").doc("profile").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("state").doc("workspace").get()
  );

  // Tampered future timestamp is rejected
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .update({
        displayName: "Future Alice",
        updatedAt: new Date(Date.now() + 120000),
      })
  );
});

test("Order lifecycle: create, filtered query, attach slip, admin approval, delivery confirmation, review", async () => {
  const { aliceDb } = await seedAliceAccount();
  const bobDb = testEnv
    .authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true })
    .firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true })
    .firestore();
  const spoofedAdminDb = testEnv
    .authenticatedContext("spoof_1", { email: ADMIN_EMAIL, email_verified: false })
    .firestore();

  const orderId = "MS-261129100000";
  const created = pastDate(4000);

  // Mirror Kotlin ShopRepository.createOrder payload
  await assertSucceeds(
    aliceDb.collection("orders").doc(orderId).set({
      orderId,
      ownerUid: ALICE_UID,
      customerId: "CUS-alice123",
      customerName: "Alice Member",
      customerPhone: "0205551234",
      orderDate: "29/11/2026 10:05",
      orderTimestamp: Date.now(),
      carrierId: "hal",
      province: "ນະຄອນຫຼວງວຽງຈັນ",
      district: "ເມືອງຈັນທະບູລີ",
      branchName: "HAL Main",
      shippingBranch: "ຂົນສົ່ງ HAL Logistics (ຮຸ່ງອາລຸນ)",
      itemsSummary: "Cloud Soft Tee x1",
      items: [{ productId: "ms-clt-001", sku: "MS-CLT-001", name: "Cloud Soft Tee", variant: "Sky · M", quantity: 1, unitPrice: 185000 }],
      subtotal: 185000,
      systemFee: 1000,
      shippingFee: 10000,
      total: 196000,
      paymentMethod: "bcel_one",
      paymentMethodLabel: "BCEL One",
      paymentAccountUsed: "BCEL One · Mini Shop",
      paymentStatus: "ລໍຖ້າຊຳລະ",
      paymentApprovalState: "waiting",
      fulfillmentStage: "pending_payment",
      trackingStatus: "ຮ້ານຄ້າຮັບອໍເດີ້ແລ້ວ",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Filtered query succeeds for owner; unfiltered list fails for non-admin
  await assertSucceeds(
    aliceDb.collection("orders").where("ownerUid", "==", ALICE_UID).get()
  );
  await assertFails(aliceDb.collection("orders").get());
  await assertFails(bobDb.collection("orders").doc(orderId).get());

  // Owner cannot self-approve payment
  await assertFails(
    aliceDb.collection("orders").doc(orderId).update({
      paymentStatus: "ຈ່າຍແລ້ວ",
      paymentApprovalState: "approved",
      fulfillmentStage: "packing",
      updatedAt: pastDate(1000),
    })
  );

  // Unverified spoofed admin cannot approve payment
  await assertFails(
    spoofedAdminDb.collection("orders").doc(orderId).update({
      paymentStatus: "ຈ່າຍແລ້ວ",
      paymentApprovalState: "approved",
      fulfillmentStage: "packing",
      trackingStatus: "ກຳລັງກຽມອໍເດີ້",
      updatedAt: pastDate(1000),
    })
  );

  // Action A: Owner attaches slip while pending_payment
  await assertSucceeds(
    aliceDb.collection("orders").doc(orderId).update({
      paymentSlipUrl: "data:image/jpeg;base64,abc123",
      paymentSlipNote: "Transferred via BCEL One",
      paymentApprovalState: "waiting",
      updatedAt: pastDate(1500),
    })
  );

  // Verified bootstrapped admin approves and moves to shipping
  await assertSucceeds(
    adminDb.collection("orders").doc(orderId).update({
      paymentStatus: "ຈ່າຍແລ້ວ",
      paymentApprovalState: "approved",
      fulfillmentStage: "shipping",
      trackingStatus: "ກຳລັງຢູ່ໃນການຈັດສົ່ງ",
      paidAt: "29/11/2026 10:15",
      updatedAt: pastDate(1200),
    })
  );

  // Action B: Owner confirms delivery received
  await assertSucceeds(
    aliceDb.collection("orders").doc(orderId).update({
      fulfillmentStage: "delivered",
      trackingStatus: "ອໍເດີ້ເຖິງປາຍທາງແລ້ວ",
      deliveredAt: "29/11/2026 12:00",
      updatedAt: pastDate(900),
    })
  );

  // Action C: Owner submits review once
  await assertSucceeds(
    aliceDb.collection("orders").doc(orderId).update({
      review: {
        rating: 5,
        comment: "Great product!",
        reviewedAt: "29/11/2026 12:05",
        reviewerName: "Alice Member",
      },
      updatedAt: pastDate(500),
    })
  );

  // Second review update on terminal delivered state is rejected for owner
  await assertFails(
    aliceDb.collection("orders").doc(orderId).update({
      review: {
        rating: 1,
        comment: "Tampered",
        reviewedAt: "29/11/2026 12:10",
        reviewerName: "Alice Member",
      },
      updatedAt: pastDate(200),
    })
  );
});

test("Receiving bank settings writable only by verified admin", async () => {
  const { aliceDb } = await seedAliceAccount();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true })
    .firestore();
  const now = pastDate(1000);

  await assertFails(
    aliceDb.collection("settings").doc("receiving_bank").set({
      bankId: "bcel_one",
      bankName: "BCEL One",
      accountName: "Hacker",
      accountNumber: "1234567890",
      qrCodeImageUrl: "local://img_default_qr",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    adminDb.collection("settings").doc("receiving_bank").set({
      bankId: "bcel_one",
      bankName: "BCEL One",
      accountName: "Mini Shop Laos",
      accountNumber: "010120001234567",
      qrCodeImageUrl: "local://img_default_qr",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(aliceDb.collection("settings").doc("receiving_bank").get());
});
