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

/** `shelf package` per line, for the app list, where neither the table above nor Android knows. */
internal val DEFAULT_SHELVES =
    """
        |# shelf    package name
        |tools      com.android.chrome
        |food       com.inovel.app.yemeksepeti
        |food       com.trendyol.go
        |food       com.ubercab.eats
        |food       com.starbucks.mobilecard
        |food       com.mcdonalds.mobileapp
        |food       com.dominospizza
        |games      com.google.android.play.games
        |social     com.whatsapp
        |social     com.whatsapp.w4b
        |social     org.telegram.messenger
        |social     org.thoughtcrime.securesms
        |social     com.facebook.orca
        |social     com.discord
        |social     com.snapchat.android
        |work       com.Slack
        |work       us.zoom.videomeetings
        |work       com.microsoft.teams
        |work       com.google.android.apps.docs
        |work       com.google.android.apps.docs.editors.docs
        |work       com.google.android.apps.docs.editors.sheets
        |work       com.google.android.apps.docs.editors.slides
        |work       com.google.android.apps.dynamite
        |work       com.google.android.apps.tachyon
        |work       com.canva.editor
        |work       com.anthropic.claude
        |work       com.openai.chatgpt
        |work       com.google.android.apps.bard
        |travel     com.google.android.apps.maps
        |travel     com.turkishairlines.mobile
        |travel     net.skyscanner.android.main
        |travel     com.booking
        |travel     com.airbnb.android
        |travel     com.ubercab
        |travel     com.belbim.istanbulkart
        |media      com.netflix.mediaclient
        |media      com.google.android.youtube
        |media      com.google.android.apps.youtube.music
        |media      com.spotify.music
        |media      com.amazon.avod.thirdpartyclient
        |media      com.turkcell.ott
        |media      com.dogusdigital.puhutv
        |media      com.miui.gallery
    """.trimMargin()
