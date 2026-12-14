# Smart Launcher 6.6 build 031 UI crash fix

This standalone bundle targets the universal Smart Launcher 6.6 build 031 APK, version code 660310. Import the `.mpp` as a local patch source in Morphe Manager.

- **True app hiding** repairs the older menu hook that could crash the Home screen and keeps the hooks from stacking when the APK is patched again.
- **Auto-lock home screen editing** recognizes an existing settings row and updates its patch-time defaults without adding another initializer.
- **Fix Galaxy Buds3 Pro widget** retains the check for widget hooks that are already present.

Morphe Manager 2.11.0 completed the re-patch of an older APK with all three patches enabled. Android 15 verified the repaired menu classes and their helper. App launching and Settings on Android 17 still need a live check.

## Build

Use JDK 21 and Android SDK 35. Set up Morphe's GitHub Packages credentials for dependency access, then run:

```sh
./gradlew :extensions:smartlauncher:widgetTest :patches:buildAndroid
```

The bundle is built in `patches/build/libs`.

## Attribution

GPL-3.0. See `LICENSE` and `NOTICE`. The patch project is based on MorpheApp's patches template. The Buds widget configuration helper retains its Hoo-dles attribution in source.
