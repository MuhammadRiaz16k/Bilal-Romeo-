const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProjectPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    appName: "Shop Portal",
    websiteUrl: "https://example.com",
    packageName: "com.web2apk.example",
    versionName: "1.0.0",
    versionCode: 1,
    themeColorHex: "#06B6D4",
    splashBgColorHex: "#0F172A",
    enableJavaScript: true,
    enableDomStorage: true,
    enablePullToRefresh: true,
    enableZoomControls: false,
    enableFileUpload: true,
    enableExternalLinksInBrowser: true,
    showNavigationBar: true,
    showSplashScreen: true,
    fullscreenMode: false,
    orientationMode: "UNSPECIFIED",
    customUserAgent: "",
    customCss: "",
    customJs: "",
    offlineMessage: "Offline",
    exportCount: 0,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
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

test("Unauthenticated user cannot read or write projects", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("projects").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1")
      .set(validProjectPayload(ALICE_UID))
  );
});

test("Owner can create, list, update, increment exportCount, and delete valid project", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ref = aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1");

  await assertSucceeds(ref.set(validProjectPayload(ALICE_UID)));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("projects").get());

  await assertSucceeds(
    ref.update({
      appName: "Updated Shop",
      customCss: "body { background: #000; }",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(
    ref.update({
      exportCount: 1,
      updatedAt: new Date(Date.now() - 200),
    })
  );

  await assertSucceeds(ref.delete());
});

test("Rejects cross-user access, extra id field, invalid packageName, and immutable field mutation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceRef = aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1");

  await assertSucceeds(aliceRef.set(validProjectPayload(ALICE_UID)));

  // Cross-user read & write denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("projects").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1")
      .update({ appName: "Hijacked", updatedAt: new Date(Date.now() - 500) })
  );

  // Extra @DocumentId `id` field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_2")
      .set(validProjectPayload(ALICE_UID, { id: "proj_2" }))
  );

  // Invalid packageName rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_3")
      .set(validProjectPayload(ALICE_UID, { packageName: "InvalidPkg!" }))
  );

  // Immutable createdAt mutation rejected
  await assertFails(
    aliceRef.update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );
});
