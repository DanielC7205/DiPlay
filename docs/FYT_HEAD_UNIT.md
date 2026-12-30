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

`BluetoothSocket.connect()` from DiPlay fails in about 10 ms on these units. Stock CarLink makes the same call, but its package runs as `android.uid.systemui`.

DiPlay starts a root helper for this. On a wireless attempt it runs, through Magisk `su`, as the system user:

`CLASSPATH=<DiPlay apk> app_process /system/bin com.shilapi.xcertplay.fyt.FytRootBluetoothBridge 15555`

The helper listens on `127.0.0.1:15555`, opens the iPhone iAP2 RFCOMM socket, and copies bytes to DiPlay. DiPlay sends one line first, `DIPLAY-BT1 <iphone-mac> <uuid>`, and continues only after the helper replies `OK`. Its log is `/data/local/tmp/diplay-bt-bridge.log`.

CarLink declares `android:sharedUserId="android.uid.systemui"` (an app UID, 10083 on the tested unit). Running as that UID did not unlock the socket on its own: with DiPlay at UID 10083, `connect()` still fails in ~10 ms and SDP never lists iAP2. CarLink calls `connect()` only after `CarplayServer` relays `AT#SP` from FYT's Bluetooth module (listener code 110, `_btcmd`), then reports `SV` back through `CarplayServer` (command 229) and moves iAP2 bytes through it (listener code 111). DiPlay does not take part in that exchange yet. The `.platform` build (`mobile/src/fytPlatform/AndroidManifest.xml`) joins the same shared user and opens the socket itself, without the helper. `flashing_files/platform.jks` has the same certificate as stock CarLink (SHA-256 `c8a2e9bc…`). Uninstall an older `com.shihab.diplay.platform` first: Android refuses an update that moves a package into a shared UID, and the uninstall clears DiPlay's settings.

The TCP bridge setting still overrides this. A relay on another host is a raw byte pipe, with no handshake. The `com.syu.ms` backend is not implemented; choosing it uses Android Bluetooth instead.

Takes effect at the next wireless connection.

## Wired recovery after a dropped session

After a wired session fails mid-flight, the iPhone stays in USB configuration 6 with a stale NCM link and ignores `carplay-start-session`. `FytUsbConfigBounce` bounces the next attempt through another configuration (or resets the USB connection) once; clean reconnects skip it. The UIS8581A MUSB host shares bulk endpoints, so an NCM bulk OUT that the iPhone NAKs stalled each iAP2 write for 1.3–1.6 s, and the MFi signature sometimes missed its deadline. `FytNcmWrites` caps NCM writes at 200 ms on this board; a refused frame is dropped and TCP resends it. Stock CarLink does not hit this, because the native `CarplayServer` owns the USB device. FYT installs also get a one-time 30 fps default, because `OMX.sprd.h264.decoder` runs out of buffers at 60 fps.

Wireless: stock CarLink uses a plain `createRfcommSocketToServiceRecord(iAP2).connect()` (`l/a`), but only after `getUuids()` lists iAP2 in either byte order (`l/b.b`), and only when `CarplayServer` reports link state 11. DiPlay used to connect with an empty UUID cache and failed in ~20 ms. `FytSdpWarmup` runs `fetchUuidsWithSdp()` and waits up to 8 s for the iAP2 record first. `CarplayServer` is a native service, not part of `com.syu.ms`.

## Wheel voice key

While a session runs, `FytCarPlayPresence` sets `sys.carlink.type=1` as stock CarLink does. With it set, `com.syu.ms` (`f1/a$c.b`) consumes the wheel keys and forwards them as main-module update 133 instead of starting Bluetooth voice dial, which opens `com.syu.bt`. `FytWheelKeys` maps forwarded key `0x240` to Siri, the same mapping as CarLink (`0x240` → `0x1005` "voice/siri").

`com.syu.ms` replays the last value of each code when a callback registers. `FytWheelKeys` ignores that replay only for state codes; the voice key (133) and direction key (60) count from the first update, otherwise the first Siri press after each registration was lost.

During a CarPlay call (iAP2 call state), wheel **next** ends the call and **previous** answers a ringing call, through the telephony HID (Drop and Hook Switch). Outside a call they skip tracks as before.

Turning Personal Hotspot or Wi-Fi on or off on the iPhone makes it re-enumerate over USB, so every host sees an unplug. DiPlay cannot prevent that. A pending reconnect now starts as soon as the iPhone reattaches instead of waiting out its backoff.

## ACC off

FYT sends `com.glsx.boot.ACCOFF` then `com.fyt.boot.ACCOFF` on sleep, and the same pair with `ACCON` on wake. **Disconnect when the car turns off** is on by default. The listener stays registered on the application context, so a short stop still hears the wake. The first off closes CarPlay; the copy does not tear down again. Each on replaces the wake time, and the next connection waits **Wake cooldown** (default 3500 ms) from that time.

## Connection modes on UIS8581A

| Mode | Typical FYT behavior |
| --- | --- |
| Built-in car hotspot | Works when the AP is on `wlan0` (see your diagnostics). Preferred on IDP10. |
| Wi-Fi Direct | Shown when the `WifiP2pManager` service exists; the driver may still reject groups on some firmware. |
| Existing Wi-Fi / LAN | Works when phone and head unit share a routed network; set the optional interface if needed. |

Connection setup shows FYT-specific notes on UIS8581A boards.

On the tested unit every mode still fails before Wi-Fi matters: the iAP2 Bluetooth step (`bt socket connect failed`) comes first. See "How wireless iAP2 really travels on this unit" below.

## Pause CarLink (`com.syu.carlink`)

Mod builds such as `carlink-mod-*.apk` use package **`com.syu.carlink`** (same as stock Car Link 2.0). In **FYT head unit compatibility**, turn on **Pause CarLink while DiPlay runs** to `am force-stop` and `pm disable-user` that package before each connect (USB or wireless). Turning the toggle off runs `pm enable` so CarLink can start again.

Force-stopping CarLink during a session makes the native `cps` / `CarplayService` daemons tear down their iAP2 stack (`binderDied` → `StopCarPlay`); afterwards CarLink logs `CarplayServer Start!! null` until a reboot. Turning the toggle off therefore also restarts their init services (`FytNativeCarPlay`, root only).

## Wireless through CarLink (hybrid, experimental)

**Wireless through CarLink** in FYT head unit compatibility splits the work: DiPlay runs wired CarPlay and stock CarLink keeps wireless CarPlay through the native `CarplayServer`. The native daemons own the iPhone's USB device whenever they run, so `FytHybridWireless`:

- skips Pause CarLink and turns DiPlay's own wireless off;
- stops the native daemons (`ctl.stop`, names saved in `debug.diplay.fyt_native_stopped`) when a wired DiPlay session starts or an iPhone attaches;
- starts them again when the CarPlay screen closes, or when the iPhone has been missing from USB for 20 s, so CarLink can take wireless;
- starts them on the next DiPlay launch if DiPlay was killed during a wired session.

Needs root. Untested on hardware: check that CarLink does not open its own wired session when the iPhone reattaches during DiPlay's 20 s wait.

### How wireless iAP2 really travels on this unit

Android's `BluetoothSocket` is not on the path. FYT's Bluetooth daemon `blink` owns the iPhone link and exposes it on `/dev/socket/goc_rfcom`. `cps` reads `IB`, `JH<mac>`, `SA<name>`, `US`/`UU<uuid>`/`UE` (the iPhone's services, including iAP2 `00000000DECAFADE…`), `SI<hex>` (iAP2 bytes in) and `SS` (iAP2 closed). It writes `AT#SG<hex>` (iAP2 bytes out, `BLINK_SPP_SEND_DATA`) and `AT#SH` (close). The line framing still needs a capture from the device. A DiPlay wireless link has to use this socket, with `cps` stopped so the two do not both answer the iPhone.

Requires **Magisk `su`** or **local ADB** (127.0.0.1:5555, key approved). Without root/adb, only a weak `killBackgroundProcesses` attempt runs.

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

## One-shot FYT build + APK Host publish

Local-only files (gitignored): `scripts/fyt-local.env`, `tools/apk-host/.env`.

```bash
cp scripts/fyt-local.env.example scripts/fyt-local.env   # MFi path + release keystore
cp tools/apk-host/.env.example tools/apk-host/.env       # host URL + admin password
# Edit both files on your machine only — do not commit them.

./scripts/fyt_build_publish.sh
```

Produces **`com.shihab.diplay`** (`work/output/diplay-fyt-signed.apk`, APK Host app **10**, slug `diplay-fyt`) and **`com.shihab.diplay.platform`** (`work/output/diplay-fyt-platform-signed.apk`, slug `diplay-fyt-platform`, created on the host if it is not there yet). The script refuses to run if staged git files look like keys, `.env`, or `diplay-report.txt`.

Each publish run **auto-bumps** `versionCode` and sets `versionName` to `0.2.22-fyt.N` (state in gitignored `work/fyt-version.properties`). Disable with `FYT_AUTO_BUMP_VERSION=0`.

Build only: `SKIP_UPLOAD=1 ./scripts/fyt_build_publish.sh`

Lower-level: `scripts/build_and_upload_diplay_fyt.sh` and `scripts/apk_host_upload.sh`.

## Updates

The `mobile` app sets `diplay_update_checks` to false (`mobile/src/main/res/values/fyt_updates.xml`), so DiPlay never asks upstream GitHub for releases. About hides the update rows, no background check runs, and a check queued by an older build is cancelled. Updates come from APK Host on the head unit. `common` keeps the upstream default, so upstream's update tests still run.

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

## Dashboard map in a web browser

Settings → Advanced → CarPlay map on instrument cluster → **Dashboard map in a web browser (experimental)**.
With the dashboard map on, DiPlay serves CarPlay's cluster stream at `http://<head unit IP>:8890/c/<token>/`
(the address is shown under the toggle). Any browser on the same network can open it.
A mirror decoder runs only while a browser has the page open.

Code: `common/.../clusterweb/ClusterWebViewer.kt`. Upstream hooks: one `ensure()` call in
`DiPlayActivity` and `CarPlayHostActivity`, the toggle in the dashboard map card, and the web
mirror key excluded in `MapMirrors.launcherShowsMap`.
