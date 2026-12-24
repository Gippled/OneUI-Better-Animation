# OneUI Better Animation

An LSPosed/Xposed module for One UI 8 (Android 16). It adjusts spring physics used by
launcher/System UI app transitions and overrides transition background blur.

## Build and install

Build the debug APK with:

```sh
./gradlew assembleDebug
```

Install the APK, enable the module in LSPosed, select **One UI Home**
(`com.sec.android.app.launcher`) and **System UI** (`com.android.systemui`) in its
scope, then reboot or restart those processes. The module does not add particle or
glow effects.

The settings app offers stiffness (80–500), damping ratio (0.35–1.0), and blur
(0–40 dp; default 28 dp). Values are applied when a target process loads, so restart
One UI Home/System UI after changing them. The restart button requests root access,
force-stops One UI Home, then launches the home screen again. Spring velocity is not
modified; the platform's current velocity is left intact during interrupted animations.

Enable **Log transition rects and timing** and restart the target process to collect
diagnostics. Xposed logs include `[OneUIAnimHook]` with surface crop/corner-radius
calls, spring durations, and candidate launcher transition fields. This is intended
to identify the device's actual close-transition path before applying launcher-
specific bounds or overlay changes.

## Settings sharing

Settings are stored in the module's `animation_settings` preferences. The app
requests world-readable preferences for XSharedPreferences and falls back to a
read-only exported provider if Android 7+ rejects world-readable mode. The provider
exposes only the animation settings.

## CI

Pushing to `main` runs `assembleDebug` on JDK 17 and uploads the debug APK as a
workflow artifact.
