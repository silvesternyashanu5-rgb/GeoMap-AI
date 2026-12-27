const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_geomap_123";
const BOB_UID = "bob_geomap_456";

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

test("Unauthenticated user: cannot read or write landmarks or custom paths", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("landmarks").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("landmarks")
      .doc("lm_1")
      .set({
        userId: ALICE_UID,
        name: "Golden Gate Overlook",
        category: "VIEWPOINT",
        latitude: 37.808,
        longitude: -122.476,
        address: "San Francisco, CA",
        notes: "Sunset view",
        offlineCached: true,
        createdAt: now,
        updatedAt: now,
      })
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("custom_paths").get()
  );
});

test("Authenticated owner: valid SavedLandmark create, list, partial update, and delete succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Empty collection list query must succeed (no existing() inspection in allow list)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("landmarks").get()
  );

  // Mirror Kotlin LandmarkRepository create payload (no "id" field, optional AI fields omitted if null)
  const lmRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("landmarks")
    .doc("lm_1");

  await assertSucceeds(
    lmRef.set({
      userId: ALICE_UID,
      name: "Battery Spencer",
      category: "VIEWPOINT",
      latitude: 37.8278,
      longitude: -122.4816,
      address: "Sausalito, CA",
      notes: "Golden Gate vista point",
      offlineCached: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Populated list & get
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("landmarks").get()
  );
  await assertSucceeds(lmRef.get());

  // Partial update adding AI analysis fields (createdAt preserved)
  await assertSucceeds(
    lmRef.update({
      aiSummary: "Historic concrete coastal defense battery with sweeping bridge views.",
      aiHighlights: ["19th-century artillery casemates", "Panoramic Golden Gate framing"],
      aiBestTime: "Late afternoon golden hour",
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Partial offline toggle update
  await assertSucceeds(
    lmRef.update({
      offlineCached: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(lmRef.delete());
});

test("Authenticated owner: valid CustomPath create, partial update, and list succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const pathRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("custom_paths")
    .doc("path_1");

  await assertSucceeds(
    pathRef.set({
      userId: ALICE_UID,
      name: "Headlands Ridge Loop",
      activityType: "HIKE",
      distanceMeters: 4250.5,
      estimatedMinutes: 54,
      colorHex: "#10B981",
      waypointCoords: ["37.8278,-122.4816", "37.8321,-122.4852", "37.8350,-122.4901"],
      aiBriefing: "Moderate coastal ridge walk with steady sea breeze.",
      offlineCached: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    pathRef.update({
      name: "Headlands Sunset Loop",
      offlineCached: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("custom_paths").get()
  );
});

test("Cross-user isolation: Alice cannot read, list, update, or delete Bob's records", async () => {
  const created = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("landmarks")
      .doc("bob_lm")
      .set({
        userId: BOB_UID,
        name: "Bob Secret Spot",
        category: "CUSTOM",
        latitude: 48.8566,
        longitude: 2.3522,
        address: "Paris",
        notes: "Private note",
        offlineCached: false,
        createdAt: created,
        updatedAt: created,
      });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("landmarks").get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("landmarks")
      .doc("bob_lm")
      .get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("landmarks")
      .doc("bob_lm")
      .update({ name: "Hijacked", updatedAt: new Date(Date.now() - 500) })
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("landmarks")
      .doc("bob_lm")
      .delete()
  );
});

test("Security bounds: reject ghost fields, extra id field, immutable createdAt mutation, future timestamps, and invalid enums", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Extra @DocumentId "id" key must fail
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("landmarks")
      .doc("bad_id_field")
      .set({
        id: "bad_id_field",
        userId: ALICE_UID,
        name: "Invalid",
        category: "LANDMARK",
        latitude: 10.0,
        longitude: 20.0,
        address: "",
        notes: "",
        offlineCached: false,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Ghost field must fail
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("landmarks")
      .doc("ghost_field")
      .set({
        userId: ALICE_UID,
        name: "Valid Name",
        category: "LANDMARK",
        latitude: 10.0,
        longitude: 20.0,
        address: "",
        notes: "",
        offlineCached: false,
        isAdmin: true,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Future timestamp must fail
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("landmarks")
      .doc("future_ts")
      .set({
        userId: ALICE_UID,
        name: "Future",
        category: "LANDMARK",
        latitude: 10.0,
        longitude: 20.0,
        address: "",
        notes: "",
        offlineCached: false,
        createdAt: new Date(Date.now() + 60000),
        updatedAt: new Date(Date.now() + 60000),
      })
  );

  // Invalid enum must fail
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("landmarks")
      .doc("bad_enum")
      .set({
        userId: ALICE_UID,
        name: "Bad Cat",
        category: "HACKED",
        latitude: 10.0,
        longitude: 20.0,
        address: "",
        notes: "",
        offlineCached: false,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Create valid doc then attempt createdAt mutation
  const validRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("landmarks")
    .doc("lm_immutable");
  await assertSucceeds(
    validRef.set({
      userId: ALICE_UID,
      name: "Immutable Check",
      category: "LANDMARK",
      latitude: 40.0,
      longitude: -74.0,
      address: "NYC",
      notes: "",
      offlineCached: false,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    validRef.update({
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});
