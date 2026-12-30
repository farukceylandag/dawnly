package app.dawnly.core

/** `group package` per line. Adding an app is a data change, not a code change. */
internal val DEFAULT_APPS =
    """
        |# group   package name
        |# Add a line to teach Dawnly about an app. Only for groups Android cannot detect.
        |money      com.akbank.android.apps.akbank_direkt
        |money      com.akbank.android.apps.axess
        |money      com.garanti.cepsubesi
        |money      com.garanti.bonusapp
        |money      com.pozitron.iscep
        |money      com.ziraat.ziraatmobil
        |money      com.finansbank.mobile.cepsube
        |money      com.denizbank.mobildeniz
        |money      com.enparabank.retail
        |money      com.fibabanka.Fibabanka.mobile
        |money      com.ingbanktr.ingmobil
        |money      com.teb
        |money      com.ahlatci.ahlpay
        |money      com.tmob.vodafonewallet.prod
        |money      com.google.android.apps.walletnfcrel
        |shopping   trendyol.com
        |shopping   com.trendyol.go
        |shopping   com.pozitron.hepsiburada
        |shopping   com.amazon.mShop.android.shopping
        |shopping   com.einnovation.temu
        |shopping   com.ciceksepeti.ciceksepeti
        |shopping   com.dmall.mfandroid
        |shopping   com.sahibinden
        |shopping   com.getir
        |shopping   com.inovel.app.yemeksepeti
        |shopping   com.magaza.paytr
        |developer  com.github.android
        |developer  com.atlassian.android.jira.core
        |developer  com.atlassian.confluence.server
        |developer  com.termux
        |mail       com.google.android.gm
        |mail       com.microsoft.office.outlook
        |social     com.instagram.android
        |social     com.facebook.katana
        |social     com.twitter.android
        |social     com.linkedin.android
        |social     com.pinterest
        |social     com.zhiliaoapp.musically
        |social     com.google.android.youtube
        |social     com.reddit.frontpage
    """.trimMargin()
