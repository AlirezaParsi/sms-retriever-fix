# SMS Retriever Fix

Brings back one-tap SMS code autofill on rooted phones where Google Play Services fails to hand the code to the
app (apps that use the SMS Retriever API: banks, wallets, logins).

## How it works

The app starts a small root process that watches the phone's SMS database. When a new SMS carries an installed app's
SMS Retriever code (an 11-character hash made from the app's package name and signing certificate), it sends that
app the same `SMS_RETRIEVED` broadcast Play Services would. The SMS goes to that one app only. Nothing is stored, no
network, the log has package names only.

Nothing is injected into any app or into Play Services.

## Build

`./build.sh` (aapt2, javac, d8, zipalign, apksigner; no Gradle). Output: `build/smsretrieverfix.apk`, and the same
dex in `module/` for the root-module version.

## Install

APK: install, open once, allow root. The watcher starts again by itself after a reboot or an update.

Module (KernelSU, Magisk, APatch): zip the `module/` folder and flash it. Use the APK or the module, not both.

Tested on Lunaris (Android 16) with KernelSU.

## License

GPL-3.0. See [LICENSE](LICENSE).
