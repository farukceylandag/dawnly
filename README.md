# Dawnly

A calm bridge between your phone and the AI apps already on it.

- Select text, share an image, or hold to talk; pick an action and the AI app; send.
- Today: notifications grouped into live, messages, mail, calendar, money, shopping, developer and social.
  Codes are masked, money amounts stay hidden until tapped.
- Quick Settings tiles, saved commands, a basket, second opinion.
- Follows the phone's language (12 languages) and light or dark theme.

No account, no server, no analytics, the only request it makes is for the weather, if you turn that on. See `docs/privacy.md`.

## Build
    python scripts/check.py
    python scripts/device.py install

Before committing: `git config core.hooksPath .githooks`. Android 12 or newer. On Xiaomi HyperOS, turn on Autostart so notification cards arrive.

## More
`docs/architecture.md`, `docs/design.md`, `docs/privacy.md`, and `AGENTS.md` for coding assistants.

Next: home screen widget for Today, per-app switches, parcel and ticket cards, then an iOS share extension.
