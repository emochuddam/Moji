# Moji The Debloater

![Moji The Debloater — Less clutter. More space.](docs/images/moji-banner.png)

**[Download the signed Android APK (v0.1.8 preview)](https://github.com/emochuddam/Moji/releases/download/0.1.8/moji-0.1.8-preview.apk)** · [Release notes](https://github.com/emochuddam/Moji/releases/tag/0.1.8) · [SHA-256 checksum](https://github.com/emochuddam/Moji/releases/download/0.1.8/moji-0.1.8-preview.apk.sha256)

A native Kotlin and Jetpack Compose Android app for reviewing optional preinstalled packages and making reversible changes through Android Wireless debugging or Shizuku. Preview 0.1.8 is designed for Android 11 and later.

## Images

<img src="docs/images/moji-dragon.png" alt="Moji the lavender baby dragon" width="200">


## Support development

Loved Moji? Donate to support more development. Open **Settings → Donate via UPI** to choose an amount and review the UPI recipient before opening your payment app.

## Manufacturer support

| Company or brand | Cleanup coverage in 0.1.8 |
| --- | --- |
| iQOO and vivo | Twelve allowlisted package rules based on the iQOO Neo 10R (I2221) reference. Each rule requires the exact package ID and system APK path. On-device compatibility is unverified. |
| Samsung, Xiaomi, Redmi, POCO, OnePlus, OPPO, realme, Google Pixel, Nothing, Motorola, Honor, Huawei | Device dashboard available on compatible Android builds. Cleanup rules and Wireless debugging compatibility are unverified. |

Different firmware, regions and Android users may show different results. The Apps tab offers a searchable, read-only inventory of packages Android reports for the connected user. Shizuku v13 or later can also handle scanning and package changes. Start Shizuku separately, tap **Apps → Connect → Shizuku**, and grant Moji access. The High tab requires Shizuku running as root.

## Install and pair

1. Download the signed APK using the link at the top of this page.
2. Open the APK on Android and approve installation from your download app when prompted.
3. Connect to Wi-Fi. Open **Settings → Developer options → Wireless debugging** and enable it.
4. Choose **Pair device with pairing code**. Using split screen where necessary, open Moji’s ADB setup and enter the displayed pairing port and six-digit code while the Android pairing dialog is active.
5. After pairing, use discovery or enter the different **connection port** on the main Wireless debugging screen.
6. Scan, review a candidate’s impact, and disable it first. Use Restore to re-enable a recorded package. Current-user uninstall can delete app data and is offered for a single low-risk candidate. Restore reinstalls an available system copy.

## Build

With JDK 17, Android SDK 36 and Build Tools 35.0.0 installed, run `./gradlew assembleDebug testDebugUnitTest lintDebug`. The application ID is `io.github.emochuddam.debloater`. See [release signing](RELEASING.md) for the public workflow.

## FAQ

- **Why is the list empty?** The current Android user may have no packages that match all allowlist conditions. Some OEM builds also restrict shell visibility into secondary users.
- **Why are there two ports?** Android uses one short-lived port for pairing and a separate port to connect. The second port can change after a network change or reboot.
- **Does Restore recover app data?** Restore recovers the package’s availability and enabled state. Plan separately for app data lost during uninstall.

[Privacy](PRIVACY.md) · [Changes](CHANGELOG.md) · [Contributing](CONTRIBUTING.md) · [Security](SECURITY.md) · [License](LICENSE)

See [preview scope and limitations](PREVIEW.md).
