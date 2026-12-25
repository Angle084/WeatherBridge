# WeatherBridge

**English** · [简体中文](README.zh-CN.md) · [Download the APK](https://github.com/Angle084/WeatherBridge/releases/latest) · [Report an issue](https://github.com/Angle084/WeatherBridge/issues)

On Xiaomi’s **China ROM**, switching the system language away from Simplified Chinese can make the precipitation forecast stop opening rain radar. The air quality page may still open, but without its map. WeatherBridge is an LSPosed module that restores both maps while leaving your phone and the Weather app in your preferred language.

**Check your ROM and app versions first.** Using English or another language on a China ROM is not the same as running a Global ROM. WeatherBridge keeps Xiaomi’s ROM checks, regional coverage and data availability rules intact. It does not supply new weather data, translate the maps or unlock Global ROM support.

## Compatibility

The first public release, **0.3.1**, targets the following combination:

| Component | Verified setup |
| --- | --- |
| Phone and OS | REDMI K90 Pro Max, HyperOS 4 China `OS4.0.8.0.XPMCNXM`, Android 17, ARM64 |
| Weather | `com.miui.weather2` · `18.0.1.4-R` (`180001040`) |
| System SDK (XmsCore) | `com.miui.core` · `1.20.2.6-18` (`1202618`) |
| Framework | LSPosed `2.2.3 (7982)` · libxposed API 102 · Zygisk Next `1.5.3` |

The module APK requires Android 13 or later and ARM64. **That is an installation requirement, not a compatibility guarantee.** The adapters check the target builds and skip unknown code. Rain radar also needs a framework setup that can load native modules in HyperOS Runtime apps. Other devices and builds are unverified.

The map logic has no language allowlist. Both maps were verified with Traditional Chinese; English was also tested for air quality. The settings app itself includes English, Simplified Chinese and Traditional Chinese.

## Install

1. Install the signed APK from [Releases](https://github.com/Angle084/WeatherBridge/releases/latest). You need a working LSPosed installation with API 102.
2. Enable **WeatherBridge** in LSPosed. Check the two declared scopes: **System SDK** (`com.miui.core`) and **Weather** (`com.miui.weather2`). Do not add Android System or System UI.
3. Open WeatherBridge and enable **Air quality map**, **Rain radar**, or both. The switches are independent and off by default.
4. Restart **System SDK** first, then **Weather**. The top-right button offers shortcuts. Only those shortcuts ask for root in the settings app; you can restart the targets manually instead. Restarting System SDK can briefly interrupt other Xiaomi services.
5. Open Weather. Tap **Precipitation forecast** for rain radar, or open **Air quality** and check for the map. Use a city and time for which Xiaomi provides the relevant data.

To undo the changes, turn off the switches or disable the module in LSPosed, then restart both targets. WeatherBridge does not modify the installed Xiaomi APKs or system partitions.

## Troubleshooting

- **A map is still missing:** compare both build numbers above, check the scopes, and restart the targets. A loaded module does not guarantee that a city has radar coverage or fresh precipitation data.
- **After updating:** LSPosed can attempt to reload the Java module in System SDK. Restart Weather to load native changes. If a reload fails, restart both targets.
- **A rain bubble shows `%d` instead of a distance:** the map displays the description it receives. WeatherBridge does not estimate or substitute a distance.
- **Android reports a signature conflict:** internal test builds use a different key. Save your preferences before uninstalling an internal build. Install the public APK, then recheck LSPosed scopes and switches. Do not uninstall Xiaomi Weather or System SDK.

For a [bug report](https://github.com/Angle084/WeatherBridge/issues), include the phone model, ROM build, system language, both target versions, LSPosed version, and which map failed. Remove locations, account details and unrelated logs from screenshots and diagnostics.

## Verify the download

Each release includes an APK and its `.sha256` file. To check the signing identity with Android SDK Build Tools, run `apksigner verify --print-certs WeatherBridge-0.3.1.apk`. The release certificate SHA-256 fingerprint is:

```text
FB:D2:FF:18:31:C8:E5:A8:15:8A:6A:51:F4:07:87:34:EE:99:E6:47:AC:62:68:C3:F4:4F:CF:5C:BA:32:25:35
```

## Build from source

Use JDK 21, Android SDK platform `37.2`, NDK `28.2.13676358` and CMake `3.22.1`. Set `ANDROID_HOME` or configure `sdk.dir` in an untracked `local.properties`. No Xiaomi APK or signing key is needed to compile.

```sh
./gradlew :app:test :app:lintRelease :app:assembleDebug :app:assembleRelease
```

On Windows, use `gradlew.bat`. The release build is unsigned by default. To run the optional ARM64 checks after both builds, run `uv run --with unicorn==2.1.4 --with pyelftools==0.32 python app/src/test/rain_gate_test.py`. The tests use synthetic frames, not a copy of the Weather app.

## Credits and license

Built with [libxposed](https://github.com/libxposed/api) and [Miuix](https://github.com/compose-miuix-ui/miuix). [HyperLight](https://github.com/KiminonawaResa/HyperLight) and [KeiHome](https://github.com/hosizoraru/KeiHome) were design and implementation references.

WeatherBridge is an independent project by [Angle084](https://github.com/Angle084), not affiliated with Xiaomi. Original source code is licensed under [Apache-2.0](LICENSE). See [NOTICE](NOTICE) for attribution. Xiaomi apps, weather data and map assets are not included.
