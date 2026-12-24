# ParentHelper V2 — deployment checklist

This branch is a **preview** until the Firebase and Android notification path is
configured and verified on two devices. The already-deployed V1 remains usable.
Do not distribute a preview APK as a notification-enabled build.

## One-time cloud setup (administrator, not family members)

1. Create a dedicated Firebase project on the Spark plan if available. Enable
   Cloud Messaging and Firestore (Native mode, production/locked rules). Keep the
   project separate from unrelated applications. Register Android app package
   `com.parent.helper.app`. Firebase's Android client config is called
   `google-services.json`. The app contains no Firebase Admin secret.
2. In Firestore, deny direct client reads and writes. The relay exclusively uses
   authenticated Admin SDK operations; clients call the HTTPS API. Example rules:

   ```
   rules_version = '2';
   service cloud.firestore {
     match /databases/{database}/documents {
       match /{document=**} {
         allow read, write: if false;
       }
     }
   }
   ```

3. Add the Android client JSON to the GitHub Actions repository secret
   `FIREBASE_ANDROID_CONFIG`, or place it locally at
   `android/app/google-services.json` (gitignored). No service-account private
   key belongs in the APK, GitHub source, or a chat transcript.
4. Set the dedicated Firebase service account credential JSON via Render's
   **secret environment variable** `PARENTHELPER_FIREBASE_SERVICE_ACCOUNT`.
   Use only an account with the required Firestore data and FCM send permissions
   for this dedicated project. Never log, commit, or upload that credential to
   the client. Enable the Cloud Messaging API and Firestore in the project.
5. After the branch tests pass, merge V2 and deploy the relay on the existing
   service. Verify `GET /health` reports `family_requests: true`. Build an APK
   from Actions with the Android config present and confirm a signed APK.
6. On two physical Android devices with Google Play services, test enrollment,
   pairing, notification permission, an incoming notification with the app
   backgrounded, denial, approval, end-session, revocation, and re-request
   without a code. Test after locking and unlocking, and after a relay restart.
   Android does not deliver FCM to an app that has been force-stopped until
   it is reopened. Notifications may be delayed by the OS/network/provider.

## Family setup (once per phone)

- Set up the family member's phone with their name and grant notification
  permission. Tap Add trusted helper to generate a private 5-minute code.
- Set up the helper's phone using their own name. Enter that private code once,
  then confirm the named helper on the family member's phone.
- The helper's saved devices appear by name. Tap Request help session.
  The family member receives a notification, taps it to review, and taps the
  large green **Allow help** or Decline. No code is needed again.
- Approval permits a limited 20-minute view-only/selected-photo session.
  It never remotely starts screen capture, retrieves photos, sends messages,
  takes over controls, or bypasses Android permissions. The family member must
  explicitly select photos or approve the Android screen-sharing prompt.
- Either party can remove a trusted device. Removing a link prevents future
  requests. Either party can end a session.

## POC limitations

- The relay holds pending requests and live session state in memory; a restart
  cancels them. Mutually approved links persist in Firestore. A free Render
  service can take time to wake. FCM is a request notification, not guaranteed
  real-time delivery or an unattended connection.
- The server-only Firestore registry is one bounded document (64 installations,
  eight links per device); this is a family POC, not a public multi-tenant app.
  Before broader deployment add account recovery, robust registration and
  abuse protection, admin provisioning, data deletion, separate per-family
  records, and production load/security tests.
- Per-install secrets are stored in Android private app preferences (backup
  disabled); the server stores credential hashes. Reinstalling requires
  pairing again. Never share an installation credential.
- Only the relay is authorized to write registry data; push tokens remain on
  the server. Media handling is unchanged from V1: no stored screen recording,
  chosen photos only, TLS transport but not end-to-end encryption.
- A debug APK from a different signing key may require uninstalling V1 first.
- CI/mocked notification tests do not verify live FCM delivery.

## Free-plan alternative: existing Realtime Database

If the Spark project already has a named Firestore database and lacks a default
database, do not upgrade or reuse an unrelated Firestore database. V2 can use an
existing, dedicated Realtime Database instead.

- Confirm the selected RTDB is unused by unrelated apps. Keep all existing
  unrelated databases and rules. If the RTDB is shared, review its rules first;
  a broader parent allow cannot be revoked by child rules.
- For a dedicated empty RTDB, publish the following rules. All ordinary
  clients are denied. The Admin SDK uses a restricted auth override UID and
  writes only the family directory path:

  ```json
  {
    "rules": {
      ".read": false,
      ".write": false,
      "parenthelper_private": {
        "family_v2": {
          ".read": "auth != null && auth.uid === 'parenthelper-relay'",
          ".write": "auth != null && auth.uid === 'parenthelper-relay'"
        }
      }
    }
  }
  ```

- Set the Render environment value `PARENTHELPER_FIREBASE_DATABASE_URL` to the
  exact HTTPS base URL shown on the Realtime Database Data tab. Do not add
  `.json` or a path. Keep the Firebase service account and GitHub Android
  configuration secrets from the earlier setup.
- Requests, screen frames and photos are still never stored in the database.
  Only paired device identities, credential hashes, FCM tokens, invites and
  approved links are stored in the server-only directory. The server uses ETag
  conditional updates so concurrent enrollment operations do not lose data.
- Leave the database URL unset for the original Firestore default-store
  option. Changing stores later requires new device enrollment and pairing.
- Local tests simulate RTDB responses; real credentials, permissions, push
  delivery and physical-device behavior still require live verification.

V2 uses the Firebase-registered application ID `com.parent.helper.app`. It
is a separate Android installation from V1 (`com.parenthelper.poc`); pair
V2 devices fresh. The Java source namespace is unchanged.

The backend performs one FCM dry-run at startup (no notification is sent).
Render logs report only whether validation passed. The self-authenticated
`POST /family/forget` endpoint removes the caller's own enrollment after all
its paired links have been revoked, which also enables clean synthetic smoke
tests. It cannot remove a different device.
