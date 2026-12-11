const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const OWNER_UID = "owner_ashraf";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function baghdadDayNow() {
  return Math.floor((Date.now() + 10800000) / 86400000);
}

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

test("Unauthenticated user cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("rooms").where("active", "==", true).get());
  await assertFails(unauthDb.collection("public_profiles").where("discoverable", "==", true).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      username: "alice",
      role: "USER",
      banned: false,
      online: true,
      gems: 0,
      totalGemsEarned: 0,
      totalGemsSpent: 0,
      lastClaimDayIndex: 0,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("User registration rejects self-assigned OWNER role or initial gems, allows valid USER registration", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const now = new Date(Date.now() - 1000);

  // Reject self-assigned OWNER role
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      username: "alice",
      role: "OWNER",
      banned: false,
      online: true,
      gems: 0,
      totalGemsEarned: 0,
      totalGemsSpent: 0,
      lastClaimDayIndex: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject starting with free gems
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      username: "alice",
      role: "USER",
      banned: false,
      online: true,
      gems: 999999,
      totalGemsEarned: 0,
      totalGemsSpent: 0,
      lastClaimDayIndex: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid USER creation
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      username: "alice_chat",
      role: "USER",
      banned: false,
      online: true,
      gems: 0,
      totalGemsEarned: 0,
      totalGemsSpent: 0,
      lastClaimDayIndex: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob cannot read Alice's private user document (PII isolation)
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").get());
});

test("Email spoofing with email_verified=false cannot impersonate OWNER", async () => {
  const spoofDb = testEnv.authenticatedContext("spoof_1", { email: "sayhgf8@gmail.com", email_verified: false }).firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(
    spoofDb.collection("users").doc("spoof_1").set({
      userId: "spoof_1",
      email: "sayhgf8@gmail.com",
      displayName: "Spoof",
      username: "spoof",
      role: "OWNER",
      banned: false,
      online: true,
      gems: 0,
      totalGemsEarned: 0,
      totalGemsSpent: 0,
      lastClaimDayIndex: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Daily reward enforces 300 gems for user and 100,000 for verified OWNER, once per Baghdad day", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, { email: "sayhgf8@gmail.com", email_verified: true }).firestore();
  const now = new Date(Date.now() - 2000);
  const todayIndex = baghdadDayNow();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      username: "alice",
      role: "USER",
      banned: false,
      online: true,
      gems: 0,
      totalGemsEarned: 0,
      totalGemsSpent: 0,
      lastClaimDayIndex: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject tampered reward amount (e.g., 100000 for regular user)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      gems: 100000,
      totalGemsEarned: 100000,
      lastClaimDayIndex: todayIndex,
      lastClaimAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Valid 300 gem daily claim
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      gems: 300,
      totalGemsEarned: 300,
      lastClaimDayIndex: todayIndex,
      lastClaimAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject duplicate claim on the same Baghdad day
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      gems: 600,
      totalGemsEarned: 600,
      lastClaimDayIndex: todayIndex,
      lastClaimAt: new Date(Date.now() - 200),
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Verified Owner registration and 100,000 daily claim
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).set({
      userId: OWNER_UID,
      email: "sayhgf8@gmail.com",
      displayName: "Ashraf",
      username: "ashraf_owner",
      role: "OWNER",
      banned: false,
      online: true,
      gems: 0,
      totalGemsEarned: 0,
      totalGemsSpent: 0,
      lastClaimDayIndex: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).update({
      gems: 100000,
      totalGemsEarned: 100000,
      lastClaimDayIndex: todayIndex,
      lastClaimAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Room creation requires 50,000 gems atomic deduction for regular users and protects OWNER from room mods", async () => {
  const now = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("app_config").doc("settings").set({
      ownerUid: OWNER_UID,
      roomCreationCost: 50000,
      ownerDailyReward: 100000,
      userDailyReward: 300,
      maintenanceMode: false,
      publicConfig: true,
      updatedAt: now,
    });
    await db.collection("users").doc(OWNER_UID).set({
      userId: OWNER_UID,
      email: "sayhgf8@gmail.com",
      displayName: "Ashraf",
      username: "ashraf_owner",
      role: "OWNER",
      banned: false,
      online: true,
      gems: 100000,
      totalGemsEarned: 100000,
      totalGemsSpent: 0,
      lastClaimDayIndex: 1,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      username: "alice",
      role: "USER",
      banned: false,
      online: true,
      gems: 55000,
      totalGemsEarned: 55000,
      totalGemsSpent: 0,
      lastClaimDayIndex: 1,
      createdAt: now,
      updatedAt: now,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();

  // Reject creating room without paying 50,000 gems
  await assertFails(
    aliceDb.collection("rooms").doc("room_free").set({
      name: "Free Room",
      description: "Attempt",
      coverKey: "navy_gold",
      creatorId: ALICE_UID,
      creatorName: "Alice",
      active: true,
      locked: false,
      micsLocked: false,
      memberCount: 1,
      moderatorIds: [ALICE_UID],
      bannedUserIds: [],
      mutedUserIds: [],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Succeed with atomic batch deducting 50,000 gems
  const batch = aliceDb.batch();
  batch.update(aliceDb.collection("users").doc(ALICE_UID), {
    gems: 5000,
    totalGemsSpent: 50000,
    updatedAt: new Date(Date.now() - 500),
  });
  batch.set(aliceDb.collection("rooms").doc("room_paid"), {
    name: "مجلس النخبة",
    description: "غرفة دردشة صوتية",
    coverKey: "navy_gold",
    creatorId: ALICE_UID,
    creatorName: "Alice",
    active: true,
    locked: false,
    micsLocked: false,
    memberCount: 1,
    moderatorIds: [ALICE_UID],
    bannedUserIds: [],
    mutedUserIds: [],
    createdAt: new Date(Date.now() - 500),
    updatedAt: new Date(Date.now() - 500),
  });
  await assertSucceeds(batch.commit());

  // Room creator cannot ban or mute the OWNER
  await assertFails(
    aliceDb.collection("rooms").doc("room_paid").update({
      bannedUserIds: [OWNER_UID],
      updatedAt: new Date(Date.now() - 200),
    })
  );
  await assertFails(
    aliceDb.collection("rooms").doc("room_paid").update({
      mutedUserIds: [OWNER_UID],
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Regular user cannot mute another user's mic seat; owner/mod cannot mute owner's seat
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  await assertSucceeds(
    bobDb.collection("rooms").doc("room_paid").collection("mic_seats").doc("0").set({
      roomId: "room_paid",
      seatIndex: 0,
      occupantUid: BOB_UID,
      occupantName: "Bob",
      micMuted: false,
      adminMuted: false,
      speaking: false,
      locked: false,
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Another regular user (say Charlie) cannot kick Bob off seat 0
  const charlieDb = testEnv.authenticatedContext("charlie_789").firestore();
  await assertFails(
    charlieDb.collection("rooms").doc("room_paid").collection("mic_seats").doc("0").update({
      occupantUid: "",
      occupantName: "",
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Alice (room creator) CAN mute Bob's seat
  await assertSucceeds(
    aliceDb.collection("rooms").doc("room_paid").collection("mic_seats").doc("0").update({
      adminMuted: true,
      micMuted: true,
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Alice locks seat 2; Charlie cannot hijack or unlock locked seat 2
  await assertSucceeds(
    aliceDb.collection("rooms").doc("room_paid").collection("mic_seats").doc("2").set({
      roomId: "room_paid",
      seatIndex: 2,
      occupantUid: "",
      occupantName: "",
      micMuted: false,
      adminMuted: false,
      speaking: false,
      locked: true,
      updatedAt: new Date(Date.now() - 100),
    })
  );
  await assertFails(
    charlieDb.collection("rooms").doc("room_paid").collection("mic_seats").doc("2").set({
      roomId: "room_paid",
      seatIndex: 2,
      occupantUid: "charlie_789",
      occupantName: "Charlie",
      micMuted: false,
      adminMuted: false,
      speaking: true,
      locked: false,
      updatedAt: new Date(Date.now() - 50),
    })
  );

  // Alice (room creator) CAN publish room announcement and room music state
  await assertSucceeds(
    aliceDb.collection("rooms").doc("room_paid").update({
      roomAnnouncement: "أهلاً بالجميع في الغرفة، يرجى الالتزام بالهدوء.",
      roomAnnouncementAuthor: "Alice",
      musicTitle: "أوتار بغداد الهادئة",
      musicPlaying: true,
      musicStarterName: "Alice",
      updatedAt: new Date(Date.now() - 40),
    })
  );

  // Regular member (Charlie) CANNOT overwrite room announcement or room music state
  await assertFails(
    charlieDb.collection("rooms").doc("room_paid").update({
      roomAnnouncement: "إعلان مخترق",
      updatedAt: new Date(Date.now() - 30),
    })
  );
  await assertFails(
    charlieDb.collection("rooms").doc("room_paid").update({
      musicTitle: "مسار مزيف",
      musicPlaying: true,
      updatedAt: new Date(Date.now() - 20),
    })
  );
});

test("Atomic gift transfer validates exact catalog prices and prevents unauthorized balance changes", async () => {
  const now = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      username: "alice",
      role: "USER",
      banned: false,
      online: true,
      gems: 1000,
      totalGemsEarned: 1000,
      totalGemsSpent: 0,
      lastClaimDayIndex: 1,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("public_profiles").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      username: "bob",
      role: "USER",
      online: true,
      banned: false,
      discoverable: true,
      giftsReceivedCount: 0,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("rooms").doc("room_gift").set({
      name: "غرفة الهدايا",
      description: "ترحيب",
      coverKey: "navy_gold",
      creatorId: BOB_UID,
      creatorName: "Bob",
      active: true,
      locked: false,
      micsLocked: false,
      memberCount: 2,
      moderatorIds: [BOB_UID],
      bannedUserIds: [],
      mutedUserIds: [],
      createdAt: now,
      updatedAt: now,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const txTime = new Date(Date.now() - 300);

  // Reject non-catalog gift price (77 gems)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      gems: 923,
      totalGemsSpent: 77,
      updatedAt: txTime,
    })
  );

  // Valid 6-write atomic gift batch (Crown = 500 gems)
  const batch = aliceDb.batch();
  batch.update(aliceDb.collection("users").doc(ALICE_UID), {
    gems: 500,
    totalGemsSpent: 500,
    updatedAt: txTime,
  });
  batch.set(aliceDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_gift_1"), {
    userId: ALICE_UID,
    txType: "GIFT_SENT",
    amount: -500,
    title: "إرسال 👑 التاج إلى Bob",
    relatedUserId: BOB_UID,
    relatedRoomId: "room_gift",
    createdAt: txTime,
  });
  batch.set(aliceDb.collection("users").doc(BOB_UID).collection("received_gifts").doc("gift_1"), {
    recipientId: BOB_UID,
    senderId: ALICE_UID,
    senderName: "Alice",
    roomId: "room_gift",
    roomName: "غرفة الهدايا",
    giftKey: "CROWN",
    giftName: "التاج",
    cost: 500,
    createdAt: txTime,
  });
  batch.update(aliceDb.collection("public_profiles").doc(BOB_UID), {
    giftsReceivedCount: 1,
    updatedAt: txTime,
  });
  batch.set(aliceDb.collection("rooms").doc("room_gift").collection("messages").doc("msg_gift_1"), {
    roomId: "room_gift",
    senderId: ALICE_UID,
    senderName: "Alice",
    senderAvatarKey: "crown_gold",
    senderRole: "USER",
    msgType: "GIFT",
    text: "أرسل 👑 التاج (500 جوهرة) إلى Bob",
    giftKey: "CROWN",
    recipientName: "Bob",
    createdAt: txTime,
  });
  batch.set(aliceDb.collection("users").doc(BOB_UID).collection("notifications").doc("notif_gift_1"), {
    userId: BOB_UID,
    notifType: "GIFT",
    title: "وصلتك هدية 👑 التاج",
    body: "أرسلها لك Alice في غرفة غرفة الهدايا",
    read: false,
    createdAt: txTime,
  });
  await assertSucceeds(batch.commit());
});

test("Support tickets enforce private access and allow OWNER replies + notifications", async () => {
  const now = new Date(Date.now() - 2000);
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, { email: "sayhgf8@gmail.com", email_verified: true }).firestore();

  await assertSucceeds(
    aliceDb.collection("support_tickets").doc("ticket_1").set({
      userId: ALICE_UID,
      userName: "Alice",
      subject: "مشكلة في الصوت",
      description: "أحتاج مساعدة في إعدادات المايك",
      status: "OPEN",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob cannot read Alice's private support ticket
  await assertFails(bobDb.collection("support_tickets").doc("ticket_1").get());

  // Owner replies & sends SUPPORT notification atomically
  const replyTime = new Date(Date.now() - 500);
  const batch = ownerDb.batch();
  batch.set(ownerDb.collection("support_tickets").doc("ticket_1").collection("replies").doc("rep_1"), {
    ticketId: "ticket_1",
    senderId: OWNER_UID,
    senderName: "Ashraf",
    fromAdmin: true,
    message: "تم التحقق من حسابك، جرب الدخول للغرفة الآن.",
    createdAt: replyTime,
  });
  batch.update(ownerDb.collection("support_tickets").doc("ticket_1"), {
    status: "REPLIED",
    lastReplyText: "تم التحقق من حسابك، جرب الدخول للغرفة الآن.",
    updatedAt: replyTime,
  });
  batch.set(ownerDb.collection("users").doc(ALICE_UID).collection("notifications").doc("notif_sup_1"), {
    userId: ALICE_UID,
    notifType: "SUPPORT",
    title: "رد جديد من الدعم الفني",
    body: "تم التحقق من حسابك",
    read: false,
    createdAt: replyTime,
  });
  await assertSucceeds(batch.commit());
});

test("Profile customization (bio, navy/gold backdrop), FCM token, and notification preferences enforce owner-only self-updates", async () => {
  const now = new Date(Date.now() - 3000);
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      username: "alice",
      bio: "مرحباً",
      avatarKey: "crown_gold",
      profileBgKey: "royal_navy_gold",
      profileBgUrl: "",
      fcmToken: "",
      role: "USER",
      banned: false,
      online: true,
      gems: 0,
      totalGemsEarned: 0,
      totalGemsSpent: 0,
      lastClaimDayIndex: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("public_profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      username: "alice",
      bio: "مرحباً",
      avatarKey: "crown_gold",
      profileBgKey: "royal_navy_gold",
      profileBgUrl: "",
      role: "USER",
      online: true,
      banned: false,
      discoverable: true,
      giftsReceivedCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Alice can update her bio, profileBgKey, FCM token, and notification preferences
  const updTime = new Date(Date.now() - 500);
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      bio: "نبذة محدثة في أشرف شات",
      profileBgKey: "navy_geometric",
      fcmToken: "sample_fcm_token_xyz_123",
      notifyMessages: false,
      notifyGifts: true,
      notifyRewards: true,
      updatedAt: updTime,
    })
  );
  await assertSucceeds(
    aliceDb.collection("public_profiles").doc(ALICE_UID).update({
      bio: "نبذة محدثة في أشرف شات",
      profileBgKey: "navy_geometric",
      updatedAt: updTime,
    })
  );

  // Bob cannot tamper with Alice's FCM token or profile backdrop
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      fcmToken: "hijacked_token",
      updatedAt: new Date(Date.now() - 100),
    })
  );
  await assertFails(
    bobDb.collection("public_profiles").doc(ALICE_UID).update({
      profileBgKey: "vip_palace",
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("Client query alignment: filtered queries succeed, unfiltered scraping queries fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(aliceDb.collection("rooms").where("active", "==", true).get());
  await assertFails(aliceDb.collection("rooms").get());
  await assertSucceeds(aliceDb.collection("public_profiles").where("discoverable", "==", true).get());
  await assertFails(aliceDb.collection("public_profiles").get());
  await assertSucceeds(aliceDb.collection("support_tickets").where("userId", "==", ALICE_UID).get());
  await assertFails(aliceDb.collection("support_tickets").get());
});

test("Persistent Base64 profile avatar/background URLs within size caps succeed and oversized payloads fail", async () => {
  const now = new Date(Date.now() - 2000);
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      username: "alice",
      role: "USER",
      banned: false,
      online: true,
      gems: 0,
      totalGemsEarned: 0,
      totalGemsSpent: 0,
      lastClaimDayIndex: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("public_profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      username: "alice",
      role: "USER",
      online: true,
      banned: false,
      discoverable: true,
      giftsReceivedCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  const validAvatarDataUri = "data:image/jpeg;base64," + "A".repeat(40000);
  const validBgDataUri = "data:image/jpeg;base64," + "B".repeat(90000);
  const updTime = new Date(Date.now() - 500);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      avatarUrl: validAvatarDataUri,
      profileBgUrl: validBgDataUri,
      updatedAt: updTime,
    })
  );
  await assertSucceeds(
    aliceDb.collection("public_profiles").doc(ALICE_UID).update({
      avatarUrl: validAvatarDataUri,
      profileBgUrl: validBgDataUri,
      updatedAt: updTime,
    })
  );

  // Oversized avatarUrl (> 120000) must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      avatarUrl: "data:image/jpeg;base64," + "A".repeat(130000),
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

