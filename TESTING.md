# ParentHelper V5.1 — install and two-phone test

"Parent phone" is the phone that needs help. "Helper phone" is yours.

## 1. Get the APK

1. Put this code on a branch named `v5-tap-help`. GitHub Actions builds it automatically.
2. When the run is green, deploy the **relay** to Render first. Open `https://parent-helper-relay.onrender.com/health` and check that it says `"session_protocol":3`.
3. In GitHub, open Actions, the latest run, Artifacts, and download `ParentHelper-V5-Preview-Installer`.

### Keep pairings when updating (recommended, once)

Without a saved key, each build may be signed differently. Phones then refuse the update, and uninstalling loses the pairing.

On a computer with Java:

```
keytool -genkeypair -keystore debug.keystore -storepass android -keypass android -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=ParentHelper"
base64 -w0 debug.keystore
```

(On a Mac use `base64 -i debug.keystore`.) Save the output as the GitHub Actions secret `ANDROID_SIGNING_KEYSTORE`. Keep `debug.keystore` somewhere private and never commit it. Installing the first build made with this key still needs one uninstall of V4 and one new pairing.

## 2. Set up the parent phone once, in person

Do this while **not** on a phone call: newer Android versions can block accessibility changes during calls.

1. Install the APK, choose the language, and pick **This phone needs help**.
2. Allow notifications and pair by QR.
3. Tap **Set up tap help**, then Continue. In Accessibility, open **ParentHelper tap help** (it may be under Installed or Downloaded apps) and turn it on.
4. If the switch is greyed out (Android 13+), go back, tap **Switch is greyed out**, open the ⋮ menu, choose **Allow restricted settings**, and repeat step 3.
5. In the phone's battery settings for ParentHelper, allow background activity and auto-start if those options exist. Realme and Vivo menus differ by model.
6. Back in ParentHelper, check that it says **✓ Tap help is ready**.

If Android's Advanced Protection is on (Android 17), tap help cannot be enabled. View-only sharing still works.

## 3. Main test: father sends a photo on WhatsApp

1. Close ParentHelper on the parent phone. On yours, tap **Request help session**.
2. Parent phone: tap the notification, then the green **✓**.
3. Parent phone: the "see and tap" question opens by itself. Tap the green **✓**.
4. Parent phone: accept Android's own screen prompt (Start now / Start). No app can skip this one.
5. The parent phone goes to its home screen with a red **✕** on the right. Your phone shows it full screen.
6. On your phone press ▦ and choose WhatsApp. Then open a chat, the attach button, Gallery, a photo, and Send.

So the parent makes one notification tap and three approvals. After that they can put the phone down.

## 4. Checklist

Run it on **each** parent phone, because results can differ by maker. Write down the model and Android version (Settings, About phone).

| # | Do this | Expected | Realme | Vivo | Samsung |
| --- | --- | --- | --- | --- | --- |
| 1 | Tap small icons near all four corners | The right one opens | | | |
| 2 | Scroll YouTube, long-press an icon | Works | | | |
| 3 | Tap a WhatsApp message box, press ⌨, send English and Telugu text | Text appears | | | |
| 4 | Turn the parent phone sideways in YouTube, then tap | Picture turns, taps land correctly | | | |
| 5 | Parent presses the red ✕ | Session ends on both phones at once | | | |
| 6 | Lock the parent phone | Sharing stops and does not restart | | | |
| 7 | Open PhonePe, Google Pay or a bank app | Helper sees "Private screen" | | | |
| 8 | Tap a password box | Helper sees "Private screen" | | | |
| 9 | Make an app ask for a permission | Helper sees it but cannot press Allow | | | |
| 10 | Helper opens ParentHelper on the parent phone | Helper cannot press anything in it | | | |
| 11 | Parent chooses **Only let them look** | Helper sees, cannot tap | | | |
| 12 | Leave it connected for 5 minutes without touching | Screen stays on, session continues | | | |
| 13 | Restart the parent phone, check ParentHelper | Still says "Tap help is ready" | | | |
| 14 | Use ▦ to open WhatsApp, YouTube, Gallery, Camera and Settings | Each opens. If one does not, tap its icon instead and note the phone model | | | |
| 15 | Use mobile data on both phones | Slower but usable | | | |

If any of 5–11 fails, stop using tap help on that phone until it is fixed.

## 5. Good to know

- A session lasts 60 minutes. To extend it, the parent opens ParentHelper during the last 10 minutes and presses the green button. The helper cannot do this for them.
- The free relay sleeps after 15 quiet minutes, so the first request can take about a minute.
- Some phones switch accessibility services off after an update or "clean up". If tapping stops, repeat step 3 of the setup.
- Ask a fluent Telugu speaker to read the new screens before giving the phone to your parents.
- Google Play has extra rules for apps using the accessibility API. This build is for installing directly on your own family's phones.
