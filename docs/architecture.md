# Architecture

    core (commonMain, pure)     app (Android)
    Sorter, AppCatalog   <----  notify: listener, reader
    Redactor             <----  data: card store, user choices
    QuickAction          <----  ai: AI apps, image provider
                                ui: Style, panel, today   tile: Quick Settings

## Sorting layers
1. Generic: category, style and flags of the notification.
2. Catalog: `DefaultApps.kt`, for apps whose notifications say nothing useful.
3. Fallback: social apps by app category, the rest is "other".

## iOS
Only `core` is meant to be shared. No iOS target is declared yet; add it when there is a Mac to build on.
`checkSharedIsPure` rejects `java` and `android` imports meanwhile (it does not prove an iOS build).
iOS gives apps no way to read other apps' notifications, so Today cannot be ported as it is.
The panel maps to a share extension, the tiles to widgets or controls.
