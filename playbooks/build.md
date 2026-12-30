# Build and check
Needs: Android SDK (platform 37), JDK 17 or newer (the one inside Android Studio works).

1. `python scripts/check.py` runs everything.
2. Style errors: `./gradlew ktlintFormat`, then check again.
3. Do not silence a warning to pass. Fix it, or suppress it on the one line with the reason.
