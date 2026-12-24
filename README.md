# ParentHelper — consent-based family assistance POC

One Android APK for a family member who needs help and a trusted helper in another location. The first version implements selected photo sharing and live, view-only screen assistance. It does not implement remote touches, control of other apps, remote microphone, unattended access, background photo collection or private chat access.

## Two-phone test

1. Install the APK on both Android phones (Android 8+).
2. On the parent phone select **I need help** and tap **Get help code**. Privately give the 12-character code to the helper. It expires after five minutes.
3. On the helper phone select **I'm helping someone**, enter the code, and tap **Join help session**.
4. Parent confirms the person is the one they intended, then taps **Allow assistance for 20 minutes** and confirms. Nothing is shared before approval.
5. Parent taps **Choose and send photos** to select up to eight images in Android's system picker and explicitly confirms Send. The helper can navigate received photos, save them to a chosen device location, or use the system share sheet to send them from the helper's own WhatsApp account or another installed app.
6. Parent may tap **Share my screen**, grant notification permission, and approve Android's system screen sharing dialog. The helper sees view-only screen snapshots at about 1.4 fps, not touch control. The parent can open other apps while sharing, and has a persistent Stop control. Secure windows may appear blank. Avoid private apps.
7. Either device can end the session. Screen sharing also stops on screen lock, notification disabling, disconnect, projection stop, or app termination. No reconnect or remote start.

## Implementation

- Java Android app. OkHttp for HTTPS/WSS. Android document picker restricts photos to explicit selections; downloaded photos are JPEG-reencoded (up to 1800px long edge, metadata removed), not raw originals. Helper can retain up to eight photos in memory per session, save explicitly using the document picker, or share explicitly via Android FileProvider (temporary cache, cleaned on future app launches after 24h). No cloud file storage, no screen recordings. Received photos remain available in memory until cleared, another session starts, or the app exits.
- Android MediaProjection foreground service captures only after local user approval; screen stream is view only. Device and OS limitations may affect display orientation, capture and reliability. Native permission dialogs cannot be bypassed.
- FastAPI single-worker relay on Render, with an expiring single-use invite, independent per-role random bearer credentials sent over TLS, explicit parent approval before data flow, and 20-minute session limit. No permanent account system or device-wide access. The relay can view plaintext media in memory; this is TLS transport encryption, not end-to-end encryption. No saved session/media history. Public POC relay has bounded room capacity and is not suitable for public production use. Free hosting may sleep, have quotas, or restart.
- Each session needs a new code; the code is not a permanent private token. No credentials in Git or APK. The relay only accepts parent-to-helper JPEG screen/selected-photo frames and stop/approval signals. Helper remote commands are rejected.
- GitHub Actions compiles and lints a signed debug APK and provides a ZIP artifact. Debug signing keys may change between runs.

## Backend

`cd relay && pip install -r requirements.txt`

`uvicorn main:app --host 0.0.0.0 --port 8000 --workers 1 --ws-max-size 2000001 --ws-max-queue 2 --ws-ping-interval 10 --ws-ping-timeout 10 --no-access-log`

Tests: `pip install -r requirements-test.txt && python -m unittest -v` in the relay folder.

Deployed service: https://parent-helper-relay.onrender.com/health

## Android

Open the android directory in Android Studio, install SDK 35/build-tools 35.0.0, JDK 17, Gradle 8.9 and run `gradle assembleDebug lintDebug`. The public relay URL is preconfigured in SessionClient.java. Test the real screen-sharing and picker behavior on both physical phones; no device-specific test has been performed in CI.

## V2 preview — saved family devices

The `family-v2-preview` branch adds a one-time trusted-device directory,
notification-only help requests, and a large local Allow/Decline review.
See [FIREBASE_SETUP.md](FIREBASE_SETUP.md) for the required cloud setup and test
checklist. Without Firebase configuration the preview falls back to the V1
one-time-code workflow. No media is automatically shared by accepting a request.

If no default Firestore database is available, the V2 preview also supports
an existing dedicated Realtime Database. Use the RTDB-specific locked rules
and `PARENTHELPER_FIREBASE_DATABASE_URL` in FIREBASE_SETUP.md.

## V3 preview — simpler family assistance

- First-launch language selection (English or Telugu) is remembered independently on each phone.
- During one-time setup, select the parent role on the family member's device and enable notifications. Tap **Pair a family helper** to show an expiring QR invite. On the helper's phone select **Scan pairing QR** and point the camera at the parent's QR. Manual code entry is still available on the helper phone. The helper must know the parent personally and set up the invite privately. A QR code alone never authorizes a link.
- The parent sees a pairing review notification when delivery succeeds, and a big green Confirm or red Decline screen. If FCM is unavailable, open the parent's app to review. The helper never receives a persistent link before the parent confirms. Declining invalidates the invite.
- After pairing, choose the named device and request help. The parent receives a review notification and can allow or decline a bounded 20-minute session. Actual screen sharing remains view-only and requires a separate Android system consent; photos must be explicitly chosen locally. No remote touch control, PIN collection, unattended access, or other automatic data access.
- Camera use is only for the helper's explicit QR scan; no scans are saved. Initial setup is easiest with both phones present. Physical-phone verification remains necessary.

## V4 preview — longer consent-based sessions and attended support launch

- Both phones must use V4 to negotiate a 60-minute ParentHelper session. Earlier APKs retain the 20-minute limit. During the final 10 minutes, the family member can explicitly approve another 60 minutes; the helper cannot renew. Both can stop immediately. Disconnect, screen lock and Android permission requirements remain unchanged.
- The family home has an explicit button to open the official TeamViewer QuickSupport app (family member) or TeamViewer Remote Control app (helper). This is a separate attended workflow, not an automatic connection or remote-control implementation in ParentHelper. Install and operate the third-party apps according to the vendor's own terms and consent prompts; their availability and device support may differ by phone. Ending ParentHelper does not end a separate TeamViewer session; close it within TeamViewer.
- No arbitrary remote app launches, touch events, camera capture, or commands are added to the relay.
