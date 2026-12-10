# Testing Direct Sync on older Philips Android TVs

[Download 1.15-legacy5](https://raw.githubusercontent.com/johnfromul/Philips-TPM231WW-Ambilight-HUE-Android-TV/legacy-support/release/Ambilight-Hue-1.15-legacy5.apk) · [SHA-256](../release/SHA256SUMS-1.15-legacy5.txt)

## Testing the update from legacy4 to legacy5

1. Keep legacy4 installed and stop sync. Back up your settings.
2. Open **Advanced settings → Check for updates**, enable **Include beta versions** and check again. Select **1.15-legacy5** and confirm installation. If Android requests permission, allow this source and repeat the check.
3. Reopen the app manually. Check the version, language, pairings and saved light settings.
4. Change a light selection, go back and discard. Reopen to verify the saved selection. Repeat with Save and try syncing a subset. Check the omitted lights on the physical Bridge.
5. Compare measured and processed on the same scene. Try zero smoothing for response time and adjust brightness separately (50–200%, default 100%). Check unavailable positions on three-sided TVs. Verify remote navigation skips disabled controls. Stop sync before changing the source or opening backup and restore.

**Returning to stable.** Turning off beta keeps the installed app. Wait for a compatible stable update with a higher Android version code to keep your local data. If an older stable Legacy release is available, the updater explains the manual option. First export a backup, copy it off the TV and check whether the older version supports it. Uninstalling the beta removes local settings and pairing data. Install the compatible stable APK manually and restore a supported backup or pair and configure again. No stable Legacy release is currently listed.

This experimental branch starts from the standard 1.15-test26a app. The first hardware target is the 2016 Philips 55POS901F/12 running Android TV 8.0 and QM161E.0.26.70.1. The firmware contains JointSpace handlers for PIN pairing, topology and colours. In legacy1, a tester paired by PIN and confirmed both colour sources with a V2 Bridge on this TV. Other generations still need individual tests. Zone counts are read from each TV and can vary by model and screen size. The 55POS901F/12 reported 14 zones and the 65OLED909/12 reported 23.

## What this build does

On a TV with the Philips Air wizard, Air remains the default. Without that wizard, the app checks the TV's own JointSpace API on loopback. No root, Accessibility helper, VPN, proxy or computer is needed to run synchronization. ADB is optional for installation and collecting logs.

The app connects to the Hue Bridge over HTTPS for setup and sends colours through the encrypted Hue Entertainment stream (DTLS). The original Philips service is unchanged. This build cannot make that service speak HTTPS.

On Android 8 and 9, or where neither the QR activity nor Air wizard is accessible, Native mode opens the original Philips wizard. This avoids sending newer Binder commands to an incompatible Philips service. Use the wizard or TV settings to switch native sync off. The app will not start Direct Sync unless it can confirm that native Hue is off and Ambilight is on.

## Legacy updates and diagnostics from legacy3

Open **Advanced settings → Check for updates**. The app remembers **Include beta versions**, initially off. Checks are manual. Only builds listed in this branch's [update index](../release/updates.properties) are eligible. No stable Legacy build is listed yet. Turning beta off stops future beta offers and leaves the installed app unchanged.

The app checks the APK checksum, Android package, signing identity, exact advertised version and increasing version code. Android asks you to confirm installation. If prompted, allow installation from Ambilight + Hue, return and check again. Stop sync before testing. Keep your app installed so its settings survive.

For maintainers, publish the signed APK and update index together. Use the next unique Android version code. Each channel (`stable` or `beta`) has `.version`, `.code` and `.sha256`, or just `.version=none`. Names must match the Legacy scheme, for example `1.15-legacy4`. The highest eligible code wins. Keep published APKs immutable.

The newest diagnostic file is `ambilight-hue-diagnostics.jsonl`. Archives run from `-01.jsonl` (most recent) to `-09.jsonl` (oldest). Each holds up to 1 MiB. The oldest expires on the next rotation. The private history and its Downloads mirror together can use around 20 MiB. Allow a few seconds for export. Collect the whole folder after a failure.

## Changes in legacy2

* On QM161E the first launch hides the optional Air Accessibility helper if the Philips Air package is absent. If the package appears later, opening the app restores the helper listing. The app never grants Accessibility access.
* In Light settings, briefly press OK on **Load areas** to refresh. Hold OK on the ⓘ button for the Philips Hue mobile instructions. The main screen no longer repeats this hint.
* Separate messages identify a Bridge verification failure and an Entertainment area loading failure. An empty list has its own message.
* Before streaming, the app checks each light's initial brightness using both Hue API versions. Missing V1 brightness or a disagreement above 0.8 percentage points triggers fresh reads after 350, 700 and 1200 ms. If the readings still disagree, startup fails safely. See `direct.light.snapshot.brightness` for the light ID, attempt and readings. V1 and V2 here are API versions on one Bridge.
* For an upgrade test, keep your existing pairing. Select Automatic, run **Test TV colours**, try several stop/start cycles and verify standby and a full reboot separately. Test backup and restore by changing one harmless setting after backing up.

## First setup on the POS901F

1. Install over the previous Legacy build, test26 or test26a. There is no need to reset the TV, app or Bridge. The package and signing certificate are unchanged. Android may refuse a downgrade to an earlier version code. Keep a backup before testing.
   ```powershell
   adb devices
   adb install -r ".\Ambilight-Hue-1.15-legacy4.apk"
   ```
2. On Android 8 or 9, allow storage access if you want logs in the public Download folder. Check the firmware and model in the bottom right corner.
3. Turn on Ambilight in Follow Video mode. Turn off the original Philips Ambilight + Hue sync. Start with the V2 Bridge. Create an Entertainment area in the Philips Hue mobile app with at least one compatible colour light.
4. Select **Pair the app with the TV**. If there is no accessible Philips QR activity, enter the four-digit PIN displayed by the TV. Keep any leading zero. This PIN is unrelated to the physical button on the Hue Bridge. If the TV overlay covers the entry field, note the PIN and dismiss the overlay if possible. Report what happens if this cancels pairing.
5. The app checks the zones automatically after pairing. **Test TV colours** repeats this check. A check mark means that at least one endpoint returned readable RGB frames. A static menu can produce identical samples. The check does not prove that the colours follow video.
6. Use **Find and pair Bridge** if the V2 is not already paired. In **Light settings**, select the Entertainment area, choose the lamps, set positions and brightness, then save. On a three-sided TV, avoid the bottom position.
7. Start Direct Sync. Play a full-screen changing colour video for at least a minute, then try live TV. Check colour, brightness, position, delay and stability. Stop sync and check the final light state.
8. With sync stopped, open **Advanced settings → Direct sync colour source**. Compare **measured** and **processed** using the same video. Confirm the selection, check the source on the main screen and restart sync. Return to automatic selection afterwards. If both probes fail, the app offers the original wizard and keeps Direct Sync disabled. Retry after checking TV pairing and Ambilight.
9. Once V2 works, repeat with the Pro if available. Record which Bridge and source were used. Please also test standby and a full reboot separately.

When both sources look equally usable, Automatic prefers processed on QM161E and measured elsewhere. It can choose processed if measured fails or only returns static or black samples while processed shows activity. Short sequential samples cannot establish visual accuracy. You can force either source for comparison.

## Logs to send privately

Please include the time, TV model, firmware, selected source, Bridge model and the exact step that failed. The diagnostic file rotates, so copy it soon after the test.

With storage permission on Android 8/9, or on Android 10 and later:

```powershell
adb pull "/sdcard/Download/Ambilight+HUE/Diag" ".\Ambilight-Diag"
```

Without storage permission on Android 8/9:

```powershell
adb pull "/sdcard/Android/data/local.tv.hue/files/Download/Ambilight+HUE/Diag" ".\Ambilight-Diag"
```

If the file is missing, run this before reproducing the issue and stop with Ctrl+C afterwards:

```powershell
adb logcat -v threadtime -T 1 HueDiagnostics:I RootSync:V AndroidRuntime:E "*:S" > legacy-logcat.txt
```

Useful events include `pin.request.ok`, `pin.verified`, `probe.native_power`, `probe.ambilight_power`, `probe.topology`, `probe.measured`, `probe.processed`, `probe.selected`, `direct.source.selected` and `direct.source.window`. Do not share PINs, backups or credentials.

## Backup and reset

Where the app delegates native setup to the Philips wizard, backup, restore and wipe cover app settings only. Philips settings and Bridge-side authorizations remain separate. App-only backups have a separate format and cannot be exchanged with full native backups. Keep backups private. They contain credentials and the built-in encryption key is shared by installations.

On Android 8/9 with storage permission the app uses `Download/Ambilight+HUE/Backup/`. Without it, backup and restore require a working Android document picker.

## Hardware evidence and remaining tests

Legacy1 on the POS901F reported 3 left, 8 top, 3 right and no bottom zones. Both sources delivered about 20 samples per second in short observation windows. The tester found processed more intense. Two sessions streamed and were stopped manually. One subsequent attempt failed the pre-stream brightness check. The older log cannot distinguish missing brightness from conflicting readings.

Legacy2 needs confirmation on the physical TV, including repeated starts, helper visibility, standby, reboot, backup restore and Bridge Pro. A successful Direct Sync test does not establish native Philips service compatibility.
