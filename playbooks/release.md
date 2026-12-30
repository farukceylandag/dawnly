# Release
Publishing needs the owner's yes each time.

1. Raise `versionCode` and `versionName` in `app/build.gradle.kts`.
2. `python scripts/check.py`, then `playbooks/test-on-device.md` on a real phone.
3. Sign with the owner's key. The key and its password never enter the repository.
4. Tag `vX.Y.Z`. The release workflow builds an unsigned APK with its checksum into a draft release.
5. Replace it with the signed APK and its checksum, then publish the draft.
