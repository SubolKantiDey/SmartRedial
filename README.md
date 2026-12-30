# Smart Redial v1.2.1

**Made by Subol Kanti Dey**

Contact: subolkantidey@gmail.com

A native Android 10+ (API 29+) prototype for retrying confirmed busy phone calls to permitted destinations. All application text is English. The Android application ID is retained for upgrade compatibility. The project has no third-party runtime dependency and uses Android Telecom, not microphone access or accessibility automation.

## Build an APK on GitHub (no Android Studio required)

1. Create a new GitHub repository (private is fine).
2. Extract this ZIP. Upload **all files and folders from inside the extracted folder**, preserving their paths, including the hidden `.github/workflows/build-apk.yml` folder and `.gitignore`. The repository root must contain `settings.gradle`, `app/` and `.github/`. Do not upload just the ZIP itself.
3. If using GitHub web upload, ensure the workflow file is present at the exact path above; alternatively create it through **Add file → Create new file** and paste its content.
4. Open **Actions → Build Android APK → Run workflow**. A push to main/master also triggers the build.
5. After a green run, open its **Artifacts** section, download **SmartRedial-APK**, extract it, and install `app-debug.apk` on your phone. Android may ask permission to install unknown apps.
6. This is a debug-signed APK for personal testing. For public distribution, configure a privately held release signing key and complete Android/Google Play compliance, device testing and default-dialer requirements.

The workflow uses JDK 17, Gradle 8.9, Android Gradle Plugin 8.7.3 and compile/target SDK 35; it installs the SDK, runs the pure Java policy checks, assembles the APK and runs Android lint. A local build requires the same tooling, then run `gradle :app:assembleDebug`. A Gradle wrapper binary is not bundled; CI installs Gradle explicitly.

## How to use

1. Open Smart Redial. Choose **Set as default phone app** and accept the Android role prompt. Grant phone-call and phone-state permissions.
2. Enable call notifications and, on Android 14+, enable full-screen call alerts if prompted. Keep your original phone app installed; restore it in Android Settings → Apps → Default apps → Phone app after use.
3. Enter the phone number, maximum total attempts (1–100; includes the first call), and delay (0–120 seconds). Defaults are 10 attempts and 0 seconds (existing installations retain saved settings).
4. Choose **Start smart redial**, review the confirmation, and keep the app open with the screen on. If dual SIM selection appears, choose the calling SIM or configure a default calling SIM in Android settings.
5. Only a terminated call with Android's explicit BUSY disconnect code is retried. If ringing, IVR, queue, connected or on hold, do not manually end the call unless you intend to stop. **Stop retries** cancels the pending retries without disconnecting the current call. **End call** is a manual hang-up and cancels automatic retry.
6. If the app reports an unknown or non-busy result, use **Call once** or start a new session manually if appropriate.

## Behavior and safeguards

- One outgoing attempt at a time, maximum 100 attempts, configurable 0–120 second gap, 20-minute session deadline for starting new calls. Zero means no intentional delay: Telecom must finish releasing the previous call before the next attempt (up to two seconds of line-release checks, then stop if still busy). No parallel dialing, background retry scheduling, or automatic restart.
- No arbitrary call duration cutoff or tone-based guess; Android's BUSY result means the call has **already disconnected**. If an announcement remains connected or is sent as early media, the app deliberately leaves the call alone.
- ACTIVE or HOLDING permanently stops retries for that session; a later hang-up cannot restart it. Unknown/remote/error causes, permission errors, another call, leaving the foreground and manual stop also prevent retries.
- Uses Android's default dialer role; basic incoming/outgoing call UI, answer/decline, manual call, mute, speaker, hold where supported, DTMF keypad and SIM picker. Not a full replacement for a manufacturer phone app: no contacts import, comprehensive call logs, conference management, Wi-Fi calling settings or carrier-specific features. Revert to your original phone app after use.
- Stores last entered number and settings locally in Android preferences, and session activity in memory. No network permission, analytics, recordings or upload of phone numbers. No SMS or contacts permissions.
- Use only for legitimate calls; respect recipients, calling limits and applicable rules. Carrier charges may apply. Auto-redial cannot guarantee a connection or priority and should not be used against services that prohibit automation.

## Research and API references

- Android default dialer and InCallService: https://developer.android.com/reference/android/telecom/InCallService
- DisconnectCause (BUSY): https://developer.android.com/reference/android/telecom/DisconnectCause
- Call states: https://developer.android.com/reference/android/telecom/Call
- TelecomManager.placeCall and permission requirements: https://developer.android.com/reference/android/telecom/TelecomManager
- Call direction and details: https://developer.android.com/reference/android/telecom/Call.Details
- Android role: https://developer.android.com/reference/android/app/role/RoleManager

## Validation

Pure retry policy: `bash tests/run.sh` with JDK 17. The included 21 checks cover allowed busy retries, connection preservation, stop/foreground gating, attempt limits, duration, zero delay, negative and oversized delay. XML was parsed locally. The complete Android APK has not been compiled or installed in the creation environment (Android SDK and Gradle unavailable); use the GitHub workflow and review its logs. Device/carrier validation is essential before relying on the app.

### Device acceptance checklist (test with a consenting second phone / test number first)
- With a controlled busy result and the default dialer role, ensure a single retry occurs after the selected delay. Some carriers supply a recording or REMOTE/ERROR instead, which must stop rather than retry.
- Leave an outgoing ringing call and a connected call in IVR/queue for longer than the retry delay; verify neither is cut and no second call is placed.
- Answer a call, then hang up; ensure the counter does not advance.
- Press Stop during the countdown, lock/switch away, or press End during a call; confirm no second attempt. An already placed call is not canceled by Stop retries.
- Verify attempt limit and deadline, invalid number, denied permissions, missing SIM, airplane mode, incoming calls, dual SIM, mute, speaker, DTMF and restoring your previous dialer.
- Test incoming calls while locked; if notifications/full-screen intents are blocked, enable the permissions or restore the original phone app.

Android and carrier variations are expected. A voice announcement such as “the line is busy” is not equivalent to the Android BUSY disconnect code. The app cannot reliably identify those recordings or guarantee detection of remote ringback with public APIs.

### v1.2.1 call placement diagnostics
The call account is chosen before placing a call. A single available voice account is used directly; on multiple accounts the user selects a SIM. The selected handle is passed to Android Telecom for the session. The UI reports missing phone accounts, the Android exception type if an API throws, the disconnect cause, and a timeout if Android fails to report the placed call. A timeout never schedules an additional call. This update targets a possible SIM selection issue and does not prove the cause of a particular handset's call failure. Re-test Call once first.
