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
      points: 0,
      totalPointsEarned: 0,
      totalPointsSpent: 0,
      lastClaimDayIndex: 0,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("User registration rejects self-assigned OWNER role or initial gems/points, allows valid USER registration", async () => {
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

  // Reject starting with free gems or free points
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
  await assertFails(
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
      points: 50000,
      totalPointsEarned: 0,
      totalPointsSpent: 0,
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
      points: 0,
      totalPointsEarned: 0,
      totalPointsSpent: 0,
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

test("Daily reward enforces 20,000 gems + 20,000 points for user and 100,000 + 100,000 for verified OWNER, once per Baghdad day", async () => {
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
      points: 0,
      totalPointsEarned: 0,
      totalPointsSpent: 0,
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
      points: 100000,
      totalPointsEarned: 100000,
      lastClaimDayIndex: todayIndex,
      lastClaimAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Valid 20,000 gems + 20,000 points daily claim
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      gems: 20000,
      totalGemsEarned: 20000,
      points: 20000,
      totalPointsEarned: 20000,
      lastClaimDayIndex: todayIndex,
      lastClaimAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject duplicate claim on the same Baghdad day
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      gems: 40000,
      totalGemsEarned: 40000,
      points: 40000,
      totalPointsEarned: 40000,
      lastClaimDayIndex: todayIndex,
      lastClaimAt: new Date(Date.now() - 200),
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Verified Owner registration and 100,000 gems + 100,000 points daily claim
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
      points: 0,
      totalPointsEarned: 0,
      totalPointsSpent: 0,
      lastClaimDayIndex: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).update({
      gems: 100000,
      totalGemsEarned: 100000,
      points: 100000,
      totalPointsEarned: 100000,
      lastClaimDayIndex: todayIndex,
      lastClaimAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Referral codes reserve code '1' for OWNER and block hijack during registration completion", async () => {
  const now = new Date(Date.now() - 2000);
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, { email: "sayhgf8@gmail.com", email_verified: true }).firestore();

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
      points: 0,
      totalPointsEarned: 0,
      totalPointsSpent: 0,
      lastClaimDayIndex: 0,
      registrationCompleted: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Regular user cannot reserve referral code '1'
  await assertFails(
    aliceDb.collection("referral_codes").doc("1").set({
      code: "1",
      ownerUid: ALICE_UID,
      displayName: "Alice",
      createdAt: now,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      referralCode: "1",
      registrationCompleted: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Verified OWNER CAN claim referral code '1'
  await assertSucceeds(
    ownerDb.collection("referral_codes").doc("1").set({
      code: "1",
      ownerUid: OWNER_UID,
      displayName: "Viola Owner",
      createdAt: now,
    })
  );

  // Alice CANNOT complete registration without owner referral code '1'
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice Viola",
      username: "alice_viola",
      email: "alice@example.com",
      phoneNumber: "+9647700000001",
      countryCode: "+964",
      referralCode: "0803946",
      referredByCode: "999",
      passwordHash: "salt1234:hash5678",
      registrationCompleted: true,
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Alice CAN complete registration with a unique 7-digit code, owner referral code '1', and salted passwordHash
  await assertSucceeds(
    aliceDb.collection("referral_codes").doc("0803946").set({
      code: "0803946",
      ownerUid: ALICE_UID,
      displayName: "Alice",
      createdAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice Viola",
      username: "alice_viola",
      email: "alice@example.com",
      phoneNumber: "+9647700000001",
      countryCode: "+964",
      referralCode: "0803946",
      referredByCode: "1",
      passwordHash: "salt1234:hash5678",
      registrationCompleted: true,
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Bob cannot overwrite Alice's referral code entry
  await assertFails(
    bobDb.collection("referral_codes").doc("0803946").set({
      code: "0803946",
      ownerUid: BOB_UID,
      displayName: "Bob",
      createdAt: new Date(Date.now() - 100),
    })
  );
});

test("12-day Display Name lock blocks changing displayName twice inside 12 days", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const twoDaysAgo = new Date(Date.now() - 2 * 24 * 60 * 60 * 1000);
  const now = new Date(Date.now() - 1000);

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
      lastNameChangeAt: twoDaysAgo,
      createdAt: twoDaysAgo,
      updatedAt: twoDaysAgo,
    })
  );

  // Changing displayName within 12 days must FAIL
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice New",
      lastNameChangeAt: now,
      updatedAt: now,
    })
  );

  // Updating settings/privacy/bio WITHOUT changing displayName succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      disableFriendRequests: true,
      hideProfileInfo: true,
      vibrationEnabled: false,
      updatedAt: now,
    })
  );
});

test("Friend requests respect disableFriendRequests privacy and allow deleting after contact, while DMs support gallery photos", async () => {
  const now = new Date(Date.now() - 4000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("public_profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      username: "alice",
      referralCode: "1112223",
      role: "USER",
      online: true,
      banned: false,
      discoverable: true,
      disableFriendRequests: false,
      hideProfileInfo: false,
      giftsReceivedCount: 0,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("public_profiles").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      username: "bob",
      referralCode: "4445556",
      role: "USER",
      online: true,
      banned: false,
      discoverable: true,
      disableFriendRequests: true,
      hideProfileInfo: true,
      giftsReceivedCount: 0,
      createdAt: now,
      updatedAt: now,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext("charlie_789").firestore();

  // Alice cannot send friend request to Bob because Bob has disableFriendRequests = true
  await assertFails(
    aliceDb.collection("friend_requests").doc("req_to_bob").set({
      fromUid: ALICE_UID,
      toUid: BOB_UID,
      fromName: "Alice",
      fromUsername: "alice",
      fromReferralCode: "1112223",
      status: "PENDING",
      createdAt: new Date(Date.now() - 500),
    })
  );

  // Bob CAN send friend request to Alice (Alice has disableFriendRequests = false)
  await assertSucceeds(
    bobDb.collection("friend_requests").doc("req_to_alice").set({
      fromUid: BOB_UID,
      toUid: ALICE_UID,
      fromName: "Bob",
      fromUsername: "bob",
      fromReferralCode: "4445556",
      status: "PENDING",
      createdAt: new Date(Date.now() - 500),
    })
  );

  // Alice marks request as CONTACTED and deletes it after contacting
  await assertSucceeds(
    aliceDb.collection("friend_requests").doc("req_to_alice").update({
      status: "CONTACTED",
    })
  );
  await assertSucceeds(aliceDb.collection("friend_requests").doc("req_to_alice").delete());

  // Direct chat thread + gallery Base64 image message
  const threadId = `${ALICE_UID}_${BOB_UID}`;
  const msgTime = new Date(Date.now() - 200);
  await assertSucceeds(
    aliceDb.collection("dm_threads").doc(threadId).set({
      participantIds: [ALICE_UID, BOB_UID],
      lastMessage: "صورة جديدة",
      updatedAt: msgTime,
    })
  );
  await assertSucceeds(
    aliceDb.collection("dm_threads").doc(threadId).collection("messages").doc("dm_1").set({
      threadId,
      senderId: ALICE_UID,
      senderName: "Alice",
      recipientId: BOB_UID,
      text: "",
      imageUrl: "data:image/jpeg;base64," + "A".repeat(25000),
      createdAt: msgTime,
    })
  );

  // Charlie (3rd party) cannot read Alice & Bob's DM thread or message
  await assertFails(charlieDb.collection("dm_threads").doc(threadId).get());
  await assertFails(charlieDb.collection("dm_threads").doc(threadId).collection("messages").doc("dm_1").get());
});

test("Room creation requires 50,000 gems atomic deduction for regular users and protects OWNER from room mods", async () => {
  const now = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("app_config").doc("settings").set({
      ownerUid: OWNER_UID,
      roomCreationCost: 50000,
      ownerDailyReward: 100000,
      userDailyReward: 20000,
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
      points: 100000,
      totalPointsEarned: 100000,
      totalPointsSpent: 0,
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
      points: 20000,
      totalPointsEarned: 20000,
      totalPointsSpent: 0,
      lastClaimDayIndex: 1,
      createdAt: now,
      updatedAt: now,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();

  // Reject creating room without paying 50,000 gems
  await assertFails(
    aliceDb.collection("rooms").doc("room_free").set({
      roomCode: "4599",
      name: "Free Room",
      description: "Attempt",
      coverKey: "roses_glam",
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
    roomCode: "4599",
    name: "مجلس النخبة",
    description: "غرفة دردشة صوتية",
    coverKey: "roses_glam",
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

  // Regular user cannot mute another user's mic seat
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

test("Room Roulette and Points-based Global Gift broadcast validate atomically", async () => {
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
      points: 20000,
      totalPointsEarned: 20000,
      totalPointsSpent: 0,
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
    await db.collection("rooms").doc("room_roulette").set({
      roomCode: "4599",
      name: "غرفة الروليت",
      description: "تحدي فيولا",
      coverKey: "violet_beauty",
      creatorId: BOB_UID,
      creatorName: "Bob",
      active: true,
      locked: false,
      micsLocked: false,
      memberCount: 4,
      moderatorIds: [BOB_UID],
      bannedUserIds: [],
      mutedUserIds: [],
      roomOwnerEarnings: 0,
      appOwnerProfit: 0,
      createdAt: now,
      updatedAt: now,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const txTime = new Date(Date.now() - 300);

  // Alice joins 4-player room roulette with 1000 points and finishes 4th slot with 10% room / 40% owner cuts
  const rBatch = aliceDb.batch();
  rBatch.update(aliceDb.collection("users").doc(ALICE_UID), {
    points: 19000,
    totalPointsSpent: 1000,
    updatedAt: txTime,
  });
  rBatch.set(aliceDb.collection("rooms").doc("room_roulette").collection("roulette").doc("current"), {
    roomId: "room_roulette",
    roundId: 1,
    status: "FINISHED",
    entryPoints: 1000,
    winnerPrizePoints: 3600,
    participants: ["u1:A", "u2:B", "u3:C", `${ALICE_UID}:Alice`],
    winnerUid: ALICE_UID,
    winnerName: "Alice",
    winnerPrizeClaimed: false,
    updatedByUid: ALICE_UID,
    updatedAt: txTime,
  });
  rBatch.update(aliceDb.collection("rooms").doc("room_roulette"), {
    roomOwnerEarnings: 100,
    appOwnerProfit: 400,
    updatedAt: txTime,
  });
  await assertSucceeds(rBatch.commit());

  // Alice sends FALCON gift for 5000 POINTS + broadcasts global_gift_events
  const gBatch = aliceDb.batch();
  gBatch.update(aliceDb.collection("users").doc(ALICE_UID), {
    points: 14000,
    totalPointsSpent: 6000,
    updatedAt: new Date(Date.now() - 100),
  });
  gBatch.set(aliceDb.collection("users").doc(BOB_UID).collection("received_gifts").doc("gift_falcon_1"), {
    recipientId: BOB_UID,
    senderId: ALICE_UID,
    senderName: "Alice",
    roomId: "room_roulette",
    roomName: "غرفة الروليت",
    giftKey: "FALCON",
    giftName: "الصقر الملكي",
    cost: 5000,
    currency: "POINTS",
    createdAt: new Date(Date.now() - 100),
  });
  gBatch.set(aliceDb.collection("global_gift_events").doc("global_1"), {
    senderId: ALICE_UID,
    senderName: "Alice",
    recipientName: "Bob",
    roomId: "room_roulette",
    roomName: "غرفة الروليت",
    giftKey: "FALCON",
    giftName: "الصقر الملكي",
    cost: 5000,
    currency: "POINTS",
    createdAt: new Date(Date.now() - 100),
  });
  await assertSucceeds(gBatch.commit());
});

test("Atomic Gem gift transfer validates exact catalog prices and prevents unauthorized balance changes", async () => {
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
    currency: "GEMS",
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
    currency: "GEMS",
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

test("Profile customization (bio, rose frames, name color, FCM token) enforces owner-only self-updates", async () => {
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
      avatarFrameKey: "rose_pink",
      nameColorKey: "pink",
      profileBgKey: "roses_glam",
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
      avatarFrameKey: "rose_pink",
      nameColorKey: "pink",
      profileBgKey: "roses_glam",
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

  // Alice can update her bio, frame, nameColorKey, profileBgKey, FCM token, and preferences
  const updTime = new Date(Date.now() - 500);
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      bio: "نبذة محدثة في فيولا لايف",
      avatarFrameKey: "purple_flower",
      nameColorKey: "violet",
      profileBgKey: "violet_beauty",
      fcmToken: "sample_fcm_token_xyz_123",
      notifyMessages: false,
      notifyGifts: true,
      notifyRewards: true,
      updatedAt: updTime,
    })
  );
  await assertSucceeds(
    aliceDb.collection("public_profiles").doc(ALICE_UID).update({
      bio: "نبذة محدثة في فيولا لايف",
      avatarFrameKey: "purple_flower",
      nameColorKey: "violet",
      profileBgKey: "violet_beauty",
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
