# Checked on a device
POCO X6 Pro, Android 16, HyperOS 3.0, debug build, 2026-12-30. Measurements are in `notes/metrics.md`.

## Seen working
- Text shared into the panel arrives in Claude, Gemini and ChatGPT. An image with a note arrives in Claude.
- Home screen: pages, dragging a folder, long press menus, app shortcuts, notification dot.
- App list, widget list, Today, settings, look, welcome.
- Wallpaper and photo backgrounds. Accent change.

## 2026-12-30, same phone
- Home, settings and the panel in Arabic with text at 1.5: right to left, nothing cut off.
- A picture picked from the gallery becomes the ground; "Use on lock screen" set the lock wallpaper.
- Chats: a shared chat link shows as a card with the app's mark.
- Widget placed on the home screen, the Quick Settings tile and dictation by voice, tried by the owner.
- After a restart the notification listener bound by itself once the phone was unlocked.

## The app list as a page
- Reached by swiping left, swiping up and the search button, which also opens the keyboard. Typing narrows
  the list; Back clears it, then goes home.
- News page with real feeds, the share panel, Chats, Settings and the home screen's cards with test data.
- With the keyboard up the list scrolls above it. A slow swipe home with text typed goes home.
- A swiped card stays away after the app is stopped. Large text (1.3) on the home screen.

## Also seen on 2026-12-30
- On the app list: dragging one app onto another makes a folder; "Add to home"; hiding an app and finding it
  again by search; contacts in search.
- Backup to a file and restore from it: the home pages and folders came back.
- News: feeds, swiping a story away, pull to refresh. A screen closes when pulled down.
- Tone (lilac), icon shape (circle) and five columns.
- With Dawnly as the home app, "add to home screen" for the Today widget: added, bound and drawn.
- Locked hidden apps: the owner's fingerprint opens the list, and leaving the app closes it.
- With TalkBack on, every control on home, app list, news, panel, chats and settings has a label.
- The thin step in the moving cloud is gone with the new noise (six captures over fifty seconds).
- A minified release build installed beside the debug one: welcome from start to end, home.

## Known
- HyperOS turns gesture navigation off while another home app is the default, and may leave it off after
  switching back.

## Not checked yet
If you try one of these, an issue or a pull request with what you saw is welcome.

- Icon packs (none installed), clear glass ground, five columns with widgets.
- Listening through the screens with TalkBack; only the labels were checked.
- "Add to home screen" again, since the last change to how it asks for permission.
- The notification listener after many hours.
