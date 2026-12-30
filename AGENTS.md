# Dawnly: instructions for coding assistants

Dawnly is an Android app: one calm sheet that sends text, images or voice to any AI app on the phone,
and a Today screen that sorts notifications into groups. Everything stays on the phone.

## Layout
- `core/`: pure Kotlin Multiplatform logic (`commonMain` only). No `java.*` or `android.*` imports, so iOS can reuse it.
- `app/`: the Android app. Packages: `ai`, `data`, `notify`, `tile`, `ui`.
- `scripts/`: runnable tools. `playbooks/`: how to do recurring jobs. `docs/`: design and architecture.

## Done means
`python scripts/check.py` passes: ktlint, shared-module purity, unit tests, Android lint (warnings are errors), build.
Changes to anything visible are also checked on a device (`playbooks/test-on-device.md`).

## Rules
- Code, comments, commit messages and docs are in English. UI text lives in `res/values*/strings.xml`, in all 12 languages.
- UI text reads like a person wrote it: short and plain, no "AI" labels, no headings that repeat what the
  controls already show, natural wording in each language rather than a literal translation.
- Colours, type, shapes and controls come from `ui/Style.kt`. Screens do not style views themselves.
  Pop-ups use `showSheet` in `ui/Sheet.kt`, never `AlertDialog` or other system widgets.
- Sorting rules and data belong in `core/`, with a test. Adding an app is a line in `DefaultApps.kt`.
- Notification content never leaves the phone by itself. Nothing is sent to an AI without the user tapping send.
- No new dependency without saying why the platform cannot do it.
- Commit messages and pull requests carry no assistant attribution: no co-author or "generated with" lines.
- Ask before pushing, publishing, spending money or downloading anything large.

## Playbooks
- `playbooks/build.md`
- `playbooks/test-on-device.md`
- `playbooks/add-app.md`
- `playbooks/add-translation.md`
- `playbooks/release.md`
- `playbooks/agents/reviewer.md`
