# Put an app in a group
1. Find the package name (`adb shell pm list packages`).
2. Add a line `group package` in `core/src/commonMain/kotlin/app/dawnly/core/DefaultApps.kt`.
3. Only needed when the notification's own category or style does not already sort it right.
4. Add a case to `SorterTest.kt` if the rule is new, then `python scripts/check.py`.
