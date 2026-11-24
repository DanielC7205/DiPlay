# DiPlay on FYT (SYU) head units

DiPlay can replace laggy stock **Car Link 2.0** (`com.syu.carlink`) on many FYT boards when you have a working **MFi** path (CH341 bridge, I2C, or remote/BAA auth per upstream docs).

## What this fork adds for FYT

| Feature | Module |
|--------|--------|
| Launcher embed (`sys.lsec.pip_rect`) | `FytShellIntegration` |
| Multi-phone / preferred iPhone (no connect until you tap **Connect**) | `PhoneProfileStore` + Connection setup |
| Strict “preferred only” wireless target | Connection setup toggle |

Stock FYT **launcher21** still owns the bottom dock; DiPlay sets the PiP rectangle when CarPlay opens so video can sit above the bar (same idea as the CarLink launcher mod).

## Install strategy

1. **Side-by-side (easiest):** install `com.shihab.diplay` from the `mobile` APK, launch from drawer; disable or hide stock CarLink.
2. **Replace stock package (advanced):** build with `applicationId = com.syu.carlink`, **platform-signed** `platform.jks`, higher `versionCode` than vendor — same rules as [CarLink mod SIGNING_STRATEGY](https://github.com/...) in your carlink workspace.

MFi credentials are **never** committed; use `DIPLAY_AUTH_ASSETS_DIR` locally (see upstream README).

## Wireless CarPlay on UIS8581A (RFCOMM bypass)

On many FYT boards, Android reports Bluetooth as on but `BluetoothSocket.connect()` cannot reach the iPhone because pairing runs on `com.syu.ms` / `com.syu.bt`.

1. Open **Settings → Connection → FYT head unit compatibility**.
2. Turn on **Use external Bluetooth link for wireless CarPlay**.
3. Set the **head unit** and **iPhone** Bluetooth MAC addresses (manual iPhone entry when Android lists no bonded devices).
4. For testing, choose **TCP bridge** and point a relay at `127.0.0.1:15555` (default), or scaffold **FYT MainServer (AIDL)** when firmware exposes FinalBt.

Takes effect at the next wireless connection.

## Build (release)

```bash
export ANDROID_KEYSTORE_PATH=/path/to/platform.jks
export ANDROID_KEYSTORE_PASSWORD=...
export ANDROID_KEY_ALIAS=android
export ANDROID_KEY_PASSWORD=...
export DIPLAY_AUTH_ASSETS_DIR=/path/to/offline-mfi   # if using local MFi

./gradlew :mobile:assembleRelease
# APK: mobile/build/outputs/apk/release/mobile-release.apk
```

Sideload debug (same package when not using debug suffix — use release id `com.shihab.diplay`):

```bash
export DIPLAY_AUTH_ASSETS_DIR=/path/to/offline-mfi
./gradlew :mobile:assembleStandaloneDebug
# mobile/build/outputs/apk/debug/mobile-debug.apk  (hudtest suffix in default debug)
```

## APK Host upload (this repo)

```bash
cp tools/apk-host/.env.example tools/apk-host/.env   # fill APK_HOST_BASE_URL and password
./scripts/build_and_upload_diplay_fyt.sh
```

Defaults: `APK_HOST_APP_ID=10`, slug `diplay-fyt`. Override with env vars; see `scripts/apk_host_upload.sh`.

## Carlink workspace integration

From the **carlink improved** repo (batch upload with other mods):

```bash
export DIPLAY_ROOT=~/Documents/GitHub/DiPlay
./scripts/32_build_diplay_fyt.sh
APK_HOST_APP_ID=10 ./scripts/29_upload_all_apks.sh   # slug: diplay-fyt
```

## Not yet ported from FYT CarLink mod

- `com.syu.ms` / CAN climate IPC (`C_SHOW_AIR_WINDOW`) — use launcher + carui mods alongside DiPlay
- OEM `CarplayService` JNI stack — DiPlay uses its own AirPlay/CarPlay host
- USB vendor ID fast-path in `UsbScanner` — DiPlay has its own USB attach flow

Contributions welcome for MS steering-wheel keys and NAS APK sync parity.
