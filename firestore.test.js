const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_student_123";
const BOB_UID = "bob_merchant_456";
const CHARLIE_UID = "charlie_outsider_789";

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

async function seedVerifiedMerchant(uid, storeName = "Quad Books") {
  const db = testEnv.authenticatedContext(uid).firestore();
  const now = new Date(Date.now() - 2000);
  const batch = db.batch();
  const userRef = db.collection("users").doc(uid);
  const privateRef = userRef.collection("private").doc("info");

  batch.set(privateRef, {
    userId: uid,
    googleEmail: `${uid}@gmail.com`,
    universityEmail: `${uid}@stanford.edu`,
    verifiedAt: now,
    updatedAt: now,
  });
  batch.set(userRef, {
    userId: uid,
    displayName: "Bob Merchant",
    accountType: "MERCHANT",
    storeName,
    campusName: "Stanford University",
    universityDomain: "stanford.edu",
    studentVerified: true,
    bio: "Campus seller",
    pickupSpot: "Main Quad",
    createdAt: now,
    updatedAt: now,
  });
  await batch.commit();
}

test("Unauthenticated users cannot read or write any CampusBuy collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("products").where("listed", "==", true).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("chats").get());
  await assertFails(unauthDb.collection("orders").get());
});

test("Verified student/merchant onboarding succeeds atomically and isolates PII", async () => {
  await assertSucceeds(seedVerifiedMerchant(BOB_UID));

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  // Alice can read Bob's public storefront profile
  await assertSucceeds(aliceDb.collection("users").doc(BOB_UID).get());
  await assertSucceeds(
    aliceDb.collection("users").where("accountType", "==", "MERCHANT").get()
  );

  // Alice CANNOT read Bob's private PII (universityEmail / googleEmail)
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("private").doc("info").get()
  );

  // Spoofing studentVerified=true without a valid university email fails
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 2000);
  await assertFails(
    charlieDb.collection("users").doc(CHARLIE_UID).set({
      userId: CHARLIE_UID,
      displayName: "Charlie Spoof",
      accountType: "STUDENT",
      storeName: "",
      campusName: "State Univ",
      universityDomain: "gmail.com",
      studentVerified: true,
      bio: "",
      pickupSpot: "Quad",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Merchant creates product, updates out-of-stock, and buyer places atomic order", async () => {
  await seedVerifiedMerchant(BOB_UID);
  await seedVerifiedMerchant(ALICE_UID, "");

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  // Merchant creates product (matches Kotlin createProduct payload without @DocumentId)
  await assertSucceeds(
    bobDb.collection("products").doc("prod_1").set({
      sellerId: BOB_UID,
      sellerName: "Bob Merchant",
      sellerStoreName: "Quad Books",
      sellerVerified: true,
      campusName: "Stanford University",
      title: "Linear Algebra Textbook",
      description: "Clean copy, no highlights",
      priceCents: 3500,
      category: "TEXTBOOKS",
      condition: "LIKE_NEW",
      stockCount: 1,
      outOfStock: false,
      listed: true,
      pickupLocation: "Main Library",
      imageUrls: [],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Filtered marketplace query succeeds; unfiltered query fails
  await assertSucceeds(
    aliceDb.collection("products").where("listed", "==", true).get()
  );
  await assertFails(aliceDb.collection("products").get());

  // Buyer Alice places atomic order batch decrementing stockCount 1 -> 0 & outOfStock -> true
  const orderBatch = aliceDb.batch();
  orderBatch.set(aliceDb.collection("orders").doc("order_1"), {
    productId: "prod_1",
    productTitle: "Linear Algebra Textbook",
    buyerId: ALICE_UID,
    buyerName: "Alice Student",
    sellerId: BOB_UID,
    sellerName: "Quad Books",
    quantity: 1,
    totalCents: 3500,
    pickupLocation: "Main Library",
    status: "PENDING",
    participantIds: [ALICE_UID, BOB_UID],
    createdAt: new Date(Date.now() - 1000),
    updatedAt: new Date(Date.now() - 1000),
  });
  orderBatch.update(aliceDb.collection("products").doc("prod_1"), {
    stockCount: 0,
    outOfStock: true,
    updatedAt: new Date(Date.now() - 1000),
  });
  await assertSucceeds(orderBatch.commit());

  // Non-participant Charlie cannot read order
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  await assertFails(charlieDb.collection("orders").doc("order_1").get());

  // Buyer cannot buy out-of-stock product again
  await assertFails(
    charlieDb.collection("products").doc("prod_1").update({
      stockCount: 0,
      outOfStock: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Real-time buyer-seller chat isolates participants and validates denormalized messages", async () => {
  await seedVerifiedMerchant(BOB_UID);
  await seedVerifiedMerchant(ALICE_UID, "");

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await bobDb.collection("products").doc("prod_chat").set({
    sellerId: BOB_UID,
    sellerName: "Bob Merchant",
    sellerStoreName: "Quad Books",
    sellerVerified: true,
    campusName: "Stanford University",
    title: "Desk Lamp",
    description: "Warm LED",
    priceCents: 1500,
    category: "DORM",
    condition: "GOOD",
    stockCount: 2,
    outOfStock: false,
    listed: true,
    pickupLocation: "Dorm Quad",
    imageUrls: [],
    createdAt: now,
    updatedAt: now,
  });

  const chatId = `c_prod_chat_${ALICE_UID}_${BOB_UID}`;
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).set({
      participantIds: [ALICE_UID, BOB_UID],
      buyerId: ALICE_UID,
      buyerName: "Alice",
      sellerId: BOB_UID,
      sellerName: "Quad Books",
      productId: "prod_chat",
      productTitle: "Desk Lamp",
      productPriceCents: 1500,
      lastMessage: "",
      lastSenderId: "",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Alice sends message in batch
  const msgBatch = aliceDb.batch();
  msgBatch.set(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc("msg_1"),
    {
      chatId,
      senderId: ALICE_UID,
      senderName: "Alice",
      participantIds: [ALICE_UID, BOB_UID],
      text: "Is this still available?",
      createdAt: new Date(Date.now() - 1000),
    }
  );
  msgBatch.update(aliceDb.collection("chats").doc(chatId), {
    lastMessage: "Is this still available?",
    lastSenderId: ALICE_UID,
    updatedAt: new Date(Date.now() - 1000),
  });
  await assertSucceeds(msgBatch.commit());

  // Bob reads messages with participantIds filter
  await assertSucceeds(
    bobDb
      .collection("chats")
      .doc(chatId)
      .collection("messages")
      .where("participantIds", "array-contains", BOB_UID)
      .get()
  );

  // Outsider Charlie cannot read or send messages
  await assertFails(charlieDb.collection("chats").doc(chatId).get());
  await assertFails(
    charlieDb
      .collection("chats")
      .doc(chatId)
      .collection("messages")
      .doc("msg_hack")
      .set({
        chatId,
        senderId: CHARLIE_UID,
        senderName: "Charlie",
        participantIds: [ALICE_UID, BOB_UID],
        text: "Spoofed message",
        createdAt: new Date(Date.now() - 500),
      })
  );
});
