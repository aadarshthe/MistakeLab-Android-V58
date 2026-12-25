# MistakeLab 59 Compatibility

This signed maintenance version preserves the existing WebView-based MistakeLab user interface
and data storage. It is not the Kotlin/Compose-native edition.

Included: existing study workspace and all original functional screens, newest green mascot,
account and light/pitch-black themes, offline local storage, checkpoint save guard and rollback,
manual sync request queue, missing row conflict protection, file export off the UI thread,
native Android back handling (including API 33+ callback), existing reminder/file picker support.

Build: Android SDK 35, minimum API 24. AAPT2 resource packaging, ECJ Java 8 compilation, D8 dex
compilation, zipalign and APK signing were performed. APK certificate compared against V56;
same package and signing identity, version code 59. The signing key is never part of source.
Physical-phone install and live authenticated sync were not tested. Two Java deprecated-API warnings
remain (Notification.Builder pre-26 compatibility and legacy soft-input adjustment).
The bundled JS native projection tests do not imply that the APK contains native Compose screens.
Export a backup before installing; do not uninstall an old app if Android reports signature mismatch.
