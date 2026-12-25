# ParentHelper — consent-based family assistance POC

One Android APK for a family member who needs help and a trusted helper in another location.

**V5 adds tap help:** in a session the family member approves on their own phone, the helper can see the screen and tap, scroll, type and use Back/Home. There is no unattended access, microphone or camera access, background photo collection, or automatic approval of Android prompts.

Start with [TESTING.md](TESTING.md). V5 has not yet been tested on a physical phone. The V1–V4 sections below are history; where they say touch is not possible, V5 replaces them.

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
- No arbitrary remote app launches, touch events, camera capture, or commands are added to the relay.

## V5 preview — tap help

**How it works.** The parent's phone runs an Android accessibility service, `RemoteControlService`. The person enables it once in Android settings. It uses `dispatchGesture` for touches, `performGlobalAction` for Back/Home/Recents/Notifications, and `ACTION_SET_TEXT` for typing. Screen pictures still come from MediaProjection after Android's own prompt.

**What must be true before a touch happens**

1. The devices are paired, or a one-time code was used.
2. The parent approved this session.
3. The approval screen said that the helper can see and tap, and the parent pressed the green ✓. Since V5.3 this is the same press as step 2.
4. The parent accepted Android's screen-sharing prompt, and sharing is still running.
5. The relay has touch switched on for this session, and the command matches a strict format.
6. The parent's phone rechecks the screen immediately before acting.

**What the helper cannot do**

| On screen | Helper |
| --- | --- |
| Password box focused, known payment/bank app, or lock screen | Sees nothing, cannot touch |
| Permission or install prompt, or ParentHelper itself | Sees it, cannot touch (Home and Recents still work) |
| Everything else, including Android Settings | Sees and touches |

App matching is a best-effort list in `ScreenPolicy.java`; add any bank app your family uses. These protections need tap help to be enabled. Without it, sharing is view-only as in V4 and relies on each app's own secure-window flag.

**Stopping.** A red ✕ floats over every app and ends the whole session. Locking the phone, the notification's Stop button, or the helper's ✕ also stop it. Nothing reconnects on its own.

**Accessibility data.** Outside a session the service asks Android for no events. During one, it looks at which app is open and whether a password box is focused. It reads a text box only to insert or delete what the helper typed. None of this is stored or logged. The relay forwards typed text in memory, over TLS, but is not end-to-end encrypted: do not type passwords.

**Protocol 3.** Clients send `X-ParentHelper-Session: 3`. Both sides must support it; a V4 phone gets the V4 behaviour. New relay with V4 phones works. A V5 phone on the old relay falls back to 20-minute view-only sessions, so deploy the relay first.

| Direction | Messages |
| --- | --- |
| Parent to helper | `control_on`, `control_off`, `guard:open`, `guard:look`, `guard:hidden` |
| Helper to parent | `ack`, `input:open:<app>`, `input:tap`, `input:hold`, `input:swipe`, `input:back`, `input:home`, `input:recents`, `input:notifications`, `input:enter`, `input:delete`, `input:type` |

**Data use.** Render's free Hobby plan includes 5 GB of outbound traffic a month. Without a payment method, going over it stops the service, including pairing and requests, until the next month. V5 therefore sends about 3 pictures a second for four seconds after a touch and about 1 a second otherwise, and only when the screen changes. Watch the usage graph in the Render dashboard.

**Also fixed in V5**

- Turning either phone no longer ends the session.
- The last picture after a change is no longer skipped, which could leave the helper looking at an old screen.
- Android 8–10 capture now includes the navigation bar area, so positions line up.
- On Android 14+, the prompt asks for the whole screen instead of a single app.

### V5.1

- Links to outside support apps are removed. All help happens inside ParentHelper.
- The helper has an **Open an app** button (▦) for WhatsApp, YouTube, Gallery, Camera and Settings. Any other app is opened by tapping its icon. The list is fixed in `RemoteInput.App` and in the relay; payment apps are not on it.
- Install V5.1 on both phones. A V5.0 phone ends the session if it receives the new command.

### V5.2

- **Enable notifications** no longer fails silently. If Android will not ask again, or ParentHelper's alerts are switched off, it opens the right settings page. If registration fails, the reason stays on screen.
- A phone the server has lost track of now registers itself again.

### V5.3

- One green ✓ now covers the session, the screen and tapping, instead of two screens in a row. The answer is used once: sharing again later in the session asks again. Android's own screen-sharing prompt is unchanged and appears every session.
