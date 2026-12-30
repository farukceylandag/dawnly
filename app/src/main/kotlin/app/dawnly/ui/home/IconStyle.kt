package app.dawnly.ui.home

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import app.dawnly.R
import app.dawnly.data.UserStore
import app.dawnly.ui.Style
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import org.xmlpull.v1.XmlPullParserFactory
import java.io.IOException

/** How app icons look on the home screen: from an icon pack, in a chosen shape, or as the phone has them. */
class IconStyle(
    private val context: Context,
) {
    enum class Shape(
        val label: Int,
    ) {
        PHONE(R.string.automatic),
        CIRCLE(R.string.shape_circle),
        ROUNDED(R.string.shape_rounded),
        SQUARE(R.string.shape_square),
    }

    private val user = UserStore(context)
    private val shape = user.iconShape
    private val oneColour = user.oneColour
    private val tint = Style(context).accent
    private val pack = user.iconPack.takeIf { it.isNotEmpty() }?.let(::load)

    fun apply(
        app: ComponentName,
        icon: Drawable,
    ): Drawable = pack?.icon(app) ?: mark(icon) ?: shaped(icon)

    /** The app's own one-colour mark on the accent, in the chosen shape; null when it ships none. */
    private fun mark(icon: Drawable): Drawable? {
        if (!oneColour || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        val glyph = (icon as? AdaptiveIconDrawable)?.monochrome?.mutate() ?: return null
        glyph.setTint(context.getColor(R.color.on_accent))
        return draw(if (shape == Shape.PHONE) Shape.CIRCLE else shape, listOf(ColorDrawable(tint), glyph))
    }

    /** Some phones hand out finished pictures in place of layers, HyperOS among them: those are cut as they are. */
    private fun shaped(icon: Drawable): Drawable {
        if (shape == Shape.PHONE) return icon
        if (icon !is AdaptiveIconDrawable) return draw(shape, listOf(icon), margin = 0)
        return draw(shape, listOfNotNull(icon.background, icon.foreground))
    }

    private fun draw(
        shape: Shape,
        layers: List<Drawable>,
        // Layers are larger than what shows, by the margin the shape is cut from.
        margin: Int = (SIZE * AdaptiveIconDrawable.getExtraInsetFraction()).toInt(),
    ): Drawable {
        val bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val path = Path()
        val side = SIZE.toFloat()
        when (shape) {
            Shape.CIRCLE -> path.addCircle(side / 2, side / 2, side / 2, Path.Direction.CW)
            Shape.ROUNDED -> path.addRoundRect(0f, 0f, side, side, side * ROUND, side * ROUND, Path.Direction.CW)
            else -> path.addRoundRect(0f, 0f, side, side, side * SHARP, side * SHARP, Path.Direction.CW)
        }
        canvas.clipPath(path)
        layers.forEach {
            it.setBounds(-margin, -margin, SIZE + margin, SIZE + margin)
            it.draw(canvas)
        }
        return BitmapDrawable(context.resources, bitmap)
    }

    private class Pack(
        private val resources: Resources,
        private val name: String,
        private val drawables: Map<ComponentName, String>,
    ) {
        // The pack names its drawables in a file of its own, so they can only be looked up by name.
        @SuppressLint("DiscouragedApi")
        fun icon(app: ComponentName): Drawable? {
            val drawable = drawables[app] ?: return null
            val id = resources.getIdentifier(drawable, "drawable", name)
            // A broken pack must not take the home screen with it.
            return if (id == 0) null else runCatching { resources.getDrawable(id, null) }.getOrNull()
        }
    }

    private fun load(name: String): Pack? {
        val resources =
            try {
                context.packageManager.getResourcesForApplication(name)
            } catch (_: PackageManager.NameNotFoundException) {
                return null
            }
        return try {
            resources.assets.open("appfilter.xml").use { stream ->
                val parser = XmlPullParserFactory.newInstance().newPullParser()
                parser.setInput(stream, null)
                Pack(resources, name, items(parser))
            }
        } catch (_: IOException) {
            null
        } catch (_: XmlPullParserException) {
            null
        }
    }

    /** `<item component="ComponentInfo{package/class}" drawable="name"/>`, the form every pack uses. */
    private fun items(parser: XmlPullParser): Map<ComponentName, String> {
        val found = HashMap<ComponentName, String>()
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType != XmlPullParser.START_TAG || parser.name != "item") continue
            val app = parser.getAttributeValue(null, "component") ?: continue
            val drawable = parser.getAttributeValue(null, "drawable") ?: continue
            val component = ComponentName.unflattenFromString(app.substringAfter('{').substringBefore('}'))
            if (component != null) found[component] = drawable
        }
        return found
    }

    companion object {
        private const val SIZE = 192
        private const val ROUND = 0.3f
        private const val SHARP = 0.12f
        private const val THEMES = "org.adw.launcher.THEMES"

        /** Icon packs on the phone, by package name, with the names they go by. */
        fun packs(context: Context): List<Pair<String, String>> =
            context.packageManager
                .queryIntentActivities(Intent(THEMES), 0)
                .map { it.activityInfo.packageName to it.loadLabel(context.packageManager).toString() }
                .distinctBy { it.first }
                .sortedBy { it.second.lowercase() }
    }
}
