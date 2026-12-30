# Release
Publishing needs the owner's yes each time.

1. Raise `versionCode` and `versionName` in `app/build.gradle.kts`.
2. `python scripts/check.py`, then `playbooks/test-on-device.md` on a real phone.
3. Sign with the owner's key. The key and its password never enter the repository. The owner makes it once:
   `keytool -genkeypair -keystore %USERPROFILE%\dawnly.jks -alias dawnly -keyalg RSA -keysize 4096 -validity 10000`
   and adds two lines to `~/.gradle/gradle.properties`: `dawnly.keyFile=C:/Users/<name>/dawnly.jks` and
   `dawnly.keyPassword=<password>`. Then `./gradlew assembleRelease` gives a signed APK. Keep a copy of the
   key: without it an installed Dawnly cannot be updated.
4. Tag `vX.Y.Z`. The release workflow builds an unsigned APK with its checksum into a draft release.
5. Replace it with the signed APK and its checksum, then publish the draft.
