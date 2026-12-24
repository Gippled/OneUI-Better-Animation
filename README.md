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

The settings activity uses a scrollable One UI-style menu modeled on the referenced
video, with French labels, a blue root-restart action, a curve preview card, animation
and blur sliders, diagnostic options, and restart controls. System UI also has an
optional Quick Settings expansion effect: tile rows fade in with a short stagger,
spring-soft scale, and upward settle, and reverse smoothly as the panel collapses.
Restart System UI after enabling or changing the setting.

**Centered-card app opening** is enabled by default. On Launcher3 builds that expose
`AnimOpenProperties`, it expands the opening app surface from a centered, square crop
(16% of the shorter screen dimension), caps its corner radius at 24 dp, and suppresses
the full-size icon overlay. The launcher's native close-to-icon animation is left
unchanged. If One UI renames or removes the Launcher3 class/fields, this optional
adjustment is skipped rather than changing unrelated surfaces.

Enable **Log transition rects and timing** and restart the target process to collect
diagnostics. Xposed logs include `[OneUIAnimHook]` with surface crop/corner-radius
calls, spring durations, and candidate launcher transition fields. This is intended
to verify the resolved card bounds and observe animation timing on the device.

## Settings sharing

Settings are stored in the module's `animation_settings` preferences. The app
requests world-readable preferences for XSharedPreferences and falls back to a
read-only exported provider if Android 7+ rejects world-readable mode. The provider
exposes only the animation settings.

## CI

Pushing to `main` runs `assembleDebug` on JDK 17 and uploads the debug APK as a
workflow artifact.
