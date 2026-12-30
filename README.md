<p align="center"><img src="docs/logo.svg" width="96" alt=""></p>
<h1 align="center">Dawnly</h1>
<p align="center">A calm home screen for Android that hands text, images and voice to the AI apps you already have.</p>
<p align="center">
  <a href="https://github.com/farukceylandag/dawnly/actions/workflows/ci.yml"><img src="https://github.com/farukceylandag/dawnly/actions/workflows/ci.yml/badge.svg" alt="check"></a>
  <img src="https://img.shields.io/badge/Android-12%2B-24161A" alt="Android 12 or newer">
  <img src="https://img.shields.io/badge/languages-12-24161A" alt="12 languages">
  <img src="https://img.shields.io/badge/licence-MIT-24161A" alt="MIT licence">
</p>

<p align="center">
  <img src="docs/images/home.png" width="240" alt="Home screen with clock, weather, next event, alarm, AI apps and the ask bar">
  <img src="docs/images/panel.png" width="240" alt="Share panel with actions and a choice of AI apps">
  <img src="docs/images/news.png" width="240" alt="News page with stories from the added feeds">
</p>

## What it does
- **Ask.** Select text, share an image or hold the mic. Pick an action, pick the app, send.
- **Today.** Notifications sorted into live, messages, mail, calendar, money, shopping, developer and social.
  One-time codes are masked, amounts stay hidden until tapped.
- **Chats.** A page of cards for each AI app: what you sent from Dawnly, its notifications and the shared
  chat links you saved. You choose what goes on a card. It cannot read the other app's own chat list.
- **Home screen.** Every app on the page to the right, on tabs by kind, with search. Pages of your own for
  shortcuts and other apps' widgets, a count of new
  notifications on each icon, icon shapes and packs, moving weather behind the glass, four tones of glass or
  your wallpaper or photo on every screen.
- **Make it yours.** Saved looks, one-colour icons, fonts, home gestures, picture, countdown and to-do widgets.
- **News.** Swipe past the first page for the feeds you add (RSS or Atom) and your news apps' headlines.
- **Widgets and tiles.** Ask bar, clock, Today, next event, battery, weather, now playing, and Quick Settings tiles.
- **Saved commands** and a basket for collecting several things before asking.

<p align="center">
  <img src="docs/images/apps.png" width="200" alt="App list with a tab for each group">
  <img src="docs/images/chats.png" width="200" alt="Chats page with a tab for each AI app">
  <img src="docs/images/settings.png" width="200" alt="Settings with a switch for each group">
  <img src="docs/images/look.png" width="200" alt="Colour, background and first page choices">
</p>

<p align="center">
  <img src="docs/images/pages.gif" width="220" alt="Swiping between news, home and the app list">
  <img src="docs/images/folder.gif" width="220" alt="A folder in the app list opening over the page">
  <img src="docs/images/pull.gif" width="220" alt="Pulling the home screen down to refresh it">
</p>

## Install
Take the APK from the [releases page](https://github.com/farukceylandag/dawnly/releases), or build it yourself:

    python scripts/check.py
    python scripts/device.py install

You need a JDK 17 or newer and the Android SDK. See `playbooks/build.md`.

## First run
1. Choose which AI apps you ask.
2. Allow notification access if you want Today. You can skip it.
3. On Xiaomi HyperOS, turn on Autostart for Dawnly, or notification cards stop arriving.
4. To use it as your home screen, pick Dawnly as the default home app. You can switch back at any time.

## What to know first
- Notification access lets an app read every notification. Dawnly keeps cards on the phone and sends none of them.
- Text and images reach an AI app only when you tap send. That app's terms then apply.
- Dawnly itself fetches only the weather, if you allow your rough location, and the news feeds you add.

The details are in [docs/privacy.md](docs/privacy.md).

## Docs
[Architecture](docs/architecture.md), [design](docs/design.md), [checked on a device](docs/verified-on-device.md),
[what is left](docs/backlog.md), [contributing](CONTRIBUTING.md), [security](SECURITY.md), [changes](CHANGELOG.md).
Coding assistants start at [AGENTS.md](AGENTS.md).

MIT licence. The Geist font is under the [OFL](licenses/Geist-OFL.txt).
