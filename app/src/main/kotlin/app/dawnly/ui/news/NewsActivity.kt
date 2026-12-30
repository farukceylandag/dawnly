package app.dawnly.ui.news

import android.app.Activity
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.os.Bundle
import android.os.Process
import android.view.WindowInsets
import android.widget.LinearLayout
import android.widget.ScrollView
import app.dawnly.R
import app.dawnly.data.CardStore
import app.dawnly.data.UserStore
import app.dawnly.notify.DawnlyListener
import app.dawnly.ui.CardViews
import app.dawnly.ui.Style
import app.dawnly.ui.redraw
import app.dawnly.ui.setPullableContent
import app.dawnly.ui.showSheet
import app.dawnly.ui.showWallpaperIfChosen

/**
 * The page left of the home screen: what the owner's news apps have sent. An app shares nothing with
 * others but its notifications, so those headlines are the news there is.
 */
class NewsActivity : Activity() {
    private val style by lazy { Style(this) }
    private val user by lazy { UserStore(this) }
    private val cards by lazy { CardViews(this, style, ::show) }

    override fun onResume() {
        super.onResume()
        DawnlyListener.onChange = ::show
        show()
    }

    override fun onPause() {
        DawnlyListener.onChange = null
        cards.hideAgain()
        super.onPause()
    }

    private fun show() {
        val top = style.row()
        val title = style.text(getString(R.string.news), Style.Text.DISPLAY, Style.Weight.STRONG)
        top.addView(title, style.filling())
        val choose = style.iconButton(R.drawable.ic_settings, getString(R.string.news_choose))
        choose.setOnClickListener { chooseApps() }
        top.addView(choose, LinearLayout.LayoutParams(style.dp(48), style.dp(48)))

        val list = style.column()
        list.setPadding(style.dp(16), style.dp(12), style.dp(16), style.dp(24))
        list.addView(top)
        val chosen = user.newsApps
        val headlines = CardStore(this).load().filter { it.packageName in chosen }.sortedByDescending { it.time }
        if (chosen.isEmpty()) {
            val add = style.button(getString(R.string.news_choose), drawable = R.drawable.ic_add) { chooseApps() }
            list.addView(add, style.below(24))
        }
        if (headlines.isEmpty()) {
            val none = style.text(getString(R.string.news_empty), Style.Text.BODY, tint = style.muted)
            list.addView(none, style.below(16))
        }
        headlines.forEach { list.addView(cards.view(it), style.below(8)) }

        val screen =
            ScrollView(this).apply {
                addView(list)
                background = style.backdrop()
                setOnScrollChangeListener { _, _, _, _, _ -> list.redraw() }
                setOnApplyWindowInsetsListener { view, insets ->
                    val bars = insets.getInsets(WindowInsets.Type.systemBars())
                    view.setPadding(0, bars.top, 0, bars.bottom)
                    insets
                }
            }
        setPullableContent(screen)
        showWallpaperIfChosen()
    }

    /** Every app on the phone, those that call themselves news apps first. */
    private fun chooseApps() =
        showSheet(style, getString(R.string.news_choose)) { body, _ ->
            val pane = style.pane()
            getSystemService(LauncherApps::class.java)
                .getActivityList(null, Process.myUserHandle())
                .distinctBy { it.applicationInfo.packageName }
                .filter { it.applicationInfo.packageName != packageName }
                .map { it to it.label.toString() }
                .sortedWith(
                    compareBy(
                        { it.first.applicationInfo.category != ApplicationInfo.CATEGORY_NEWS },
                        { it.second.lowercase() },
                    ),
                ).forEach { (app, name) ->
                    val id = app.applicationInfo.packageName
                    val row =
                        style.toggle(name, checked = id in user.newsApps, picture = app.getIcon(0)) { on ->
                            user.newsApps = if (on) user.newsApps + id else user.newsApps - id
                            show()
                        }
                    with(style) { pane.row(row) }
                }
            body.addView(pane, style.below(12))
        }
}
