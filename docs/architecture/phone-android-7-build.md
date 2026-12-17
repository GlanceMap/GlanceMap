# Phone app on Android 7

The phone app has two builds from the same code:

| Build | Android | Version code | Command |
|---|---|---|---|
| Normal | 8.0 and newer (`minSdk` 26) | `glanceMapPhoneVersionCode` | the usual tasks |
| Android 7 | 7.0 and 7.1 only (`minSdk` 24, `maxSdk` 25) | `glanceMapPhoneVersionCode` - 500 | the same tasks with `-PcompanionAndroid7=true` |

They are separate because lowering `minSdk` in one shared build would make every phone use bundled copies of
`java.time` and `java.nio.file` instead of Android's own. The normal build keeps Android's.

Google Play serves the highest version code a phone can run, so the Android 7 code must stay below the normal one.
A phone updated from Android 7 to 8 then moves to the normal build. Upload both bundles in the same release.

## What differs on Android 7

- **GPS accuracy estimates** (`LocationAccuracyEstimates.kt`): Android 7 has no speed, bearing or vertical
  accuracy, so fixes are used without them, as on any phone that does not report them.
- **Vibration** (`PhoneVibration.kt`): the plain vibrate calls replace `VibrationEffect`.
- **Live tracking network state** (`LiveTrackingNetworkMonitor`): Android 7 does not promise a capabilities callback
  after a network becomes available, so the monitor reads them itself.
- **Online map** (`OnlineMapAvailability.kt`): MapLibre needs Vulkan. A phone without it sees a message instead of
  the online map. Android 8 and newer are not checked, so their behaviour is unchanged.
- **Moving files** (`FileMoveCheck.kt`): the bundled `Files.move` ignores a refused rename. Call `requireMoved(source)`
  after it wherever a failed move must be reported.
- **Certificates** (`src/android7`): Android 7.0 does not trust ISRG Root X1 (Let's Encrypt), so this build bundles it.

Text sent between phone and watch uses Kotlin's Base64 (`ContractTextBase64.kt`) on every version, because
`java.util.Base64` is missing on Android 7 and desugaring does not add it. The text is identical.

## Checking a change

Lint in the normal build does not report calls missing on Android 7. Before releasing the Android 7 build, run:

```bash
./gradlew -PcompanionAndroid7=true :glancemapcompanionapp:lintDebug
```

Lint does not see inside libraries or the plain Kotlin modules (`trailcore`, `transfercontract`), so recording,
guidance, transfers, offline map import and live tracking still need a check on an Android 7 phone.
