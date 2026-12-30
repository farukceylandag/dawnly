package app.dawnly.ui

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Build
import android.text.InputType
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.text.style.ImageSpan
import android.text.style.RelativeSizeSpan
import android.view.Gravity
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.view.animation.OvershootInterpolator
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextClock
import android.widget.TextView
import app.dawnly.R
import app.dawnly.core.paleEnough
import app.dawnly.data.UserStore
import kotlin.math.roundToInt

/** The swatch that stands for the clear glass ground. */
val CLEAR_SAMPLE = intArrayOf(0xF2FFFFFF.toInt(), 0x80D9D2FF.toInt())

/** The one place for colours, type, shapes and controls. Screens do not style views themselves. */
class Style(
    private val context: Context,
) {
    /** True on a wallpaper or a photo, where panes are frosted instead of bending the glass ground. */
    private val onPicture = UserStore(context).background != Background.SUNRISE
    val ink = color(R.color.ink)
    val muted = color(R.color.muted)
    val surface = color(R.color.surface)
    val accent = ACCENTS.getOrElse(UserStore(context).accent) { wallpaperAccent() ?: ACCENTS[0] }
    val onAccent = color(R.color.on_accent)
    private val solid = color(R.color.solid)
    private val onSolid = color(R.color.on_solid)

    private val font = UserStore(context).font
    private val regular = face(R.font.geist_regular, REGULAR_WEIGHT)
    private val medium = face(R.font.geist_medium, MEDIUM_WEIGHT)
    private val semiBold = face(R.font.geist_semibold, STRONG_WEIGHT)

    enum class Font(
        val label: Int,
    ) {
        GEIST(R.string.font_geist),
        PHONE(R.string.font_phone),
        SERIF(R.string.font_serif),
        MONO(R.string.font_mono),
    }

    private fun face(
        own: Int,
        weight: Int,
    ): Typeface =
        when (font) {
            Font.GEIST -> context.resources.getFont(own)
            Font.PHONE -> Typeface.create(Typeface.DEFAULT, weight, false)
            Font.SERIF -> Typeface.create(Typeface.SERIF, weight, false)
            Font.MONO -> Typeface.create(Typeface.MONOSPACE, weight, false)
        }

    enum class Text(
        val size: Float,
    ) {
        DISPLAY(28f),
        HEADLINE(24f),
        TITLE(20f),
        BODY(15f),
        SMALL(13f),
        CAPTION(11f),
    }

    enum class Weight { REGULAR, MEDIUM, STRONG }

    fun dp(value: Int): Int = (value * context.resources.displayMetrics.density).roundToInt()

    fun rounded(
        fill: Int,
        radius: Int,
    ) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(radius).toFloat()
    }

    /** A pane of glass. Older phones get a flat frosted fill. */
    fun glass(radius: Int): Drawable =
        if (onPicture) {
            frost(radius, FROST_TOP, FROST_LOW, FROST)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Glass(context, dp(radius).toFloat(), Glass.Kind.PANE)
        } else {
            rounded(surface, radius).apply { setStroke(dp(1), color(R.color.edge)) }
        }

    /** Glass over a picture: lit from above and rimmed, with no colour of its own. */
    private fun frost(
        radius: Int,
        vararg lights: Int,
    ) = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, lights).apply {
        cornerRadius = dp(radius).toFloat()
        setStroke(dp(1), color(R.color.edge))
    }

    /** The wallpaper's own colour, made pale enough for dark words; null when the phone does not say. */
    fun wallpaperAccent(): Int? =
        WallpaperManager
            .getInstance(context)
            .getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
            ?.primaryColor
            ?.let { paleEnough(it.toArgb()) }

    private fun picture(): Drawable {
        val chosen = UserStore(context).background
        val photo = if (chosen == Background.PHOTO) PhotoDrawable.kept(context) else null
        return photo ?: ColorDrawable(if (chosen == Background.GLASS) CLEAR else WASH)
    }

    /** The sunrise behind a screen, or with a [radius] the thicker glass of a sheet. */
    fun backdrop(
        radius: Int = 0,
        opaque: Boolean = false,
    ): Drawable {
        // A screen laid over another needs a ground of its own, whatever was chosen.
        if (onPicture && radius == 0 && !opaque) return picture()
        if (onPicture && radius > 0) {
            return frost(radius, Color.WHITE, SHEET_FROST, SHEET_FROST)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val kind = if (radius == 0) Glass.Kind.SKY else Glass.Kind.SHEET
            return Glass(context, dp(radius).toFloat(), kind)
        }
        val tone = UserStore(context).tone
        val colours = intArrayOf(color(tone.top), color(tone.middle), color(tone.bottom))
        return GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, colours).apply {
            cornerRadius = dp(radius).toFloat()
        }
    }

    /** One of our glyphs on a rounded square of [fill]. */
    fun tile(
        drawable: Int,
        fill: Int,
        size: Int = TILE_DP,
    ): Drawable {
        val glyph = icon(drawable, onAccent, size)
        val inset = dp(size) / TILE_PADDING
        return LayerDrawable(arrayOf(rounded(color(fill), size / 3), glyph)).apply {
            setLayerInset(1, inset, inset, inset, inset)
            setBounds(0, 0, dp(size), dp(size))
        }
    }

    /** Rows slide up into place one after another. The system's animation setting still applies. */
    fun arrive(
        view: View,
        place: Int,
    ) {
        view.alpha = 0f
        view.translationY = dp(14).toFloat()
        view
            .animate()
            .alpha(1f)
            .translationY(0f)
            .setStartDelay(minOf(place, LAST_DELAYED) * STEP_MILLIS)
            .setDuration(ARRIVE_MILLIS)
            .start()
    }

    /** [page] drops out of sight, then what [filled] puts in it comes down from above, one by one. */
    fun refill(
        page: View,
        filled: () -> List<View>,
    ) {
        page
            .animate()
            .translationY(dp(FALL_DP).toFloat())
            .alpha(0f)
            .setStartDelay(0)
            .setDuration(FALL_MILLIS)
            .withEndAction {
                page.translationY = 0f
                page.alpha = 1f
                filled().forEachIndexed { place, view ->
                    view.alpha = 0f
                    view.translationY = -dp(DROP_DP).toFloat()
                    view
                        .animate()
                        .alpha(1f)
                        .translationY(0f)
                        .setStartDelay(minOf(place, LAST_DELAYED) * STEP_MILLIS)
                        .setDuration(DROP_MILLIS)
                        .setInterpolator(OvershootInterpolator())
                        .start()
                }
            }.start()
    }

    fun text(
        value: CharSequence,
        size: Text,
        weight: Weight = Weight.REGULAR,
        tint: Int = ink,
        maxLines: Int = Int.MAX_VALUE,
    ) = TextView(context).apply {
        text = value
        textSize = size.size
        typeface =
            when (weight) {
                Weight.REGULAR -> regular
                Weight.MEDIUM -> medium
                Weight.STRONG -> semiBold
            }
        setTextColor(tint)
        // Follow the screen's side even when a notification is written in the other direction.
        textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        this.maxLines = maxLines
        if (maxLines != Int.MAX_VALUE) ellipsize = TextUtils.TruncateAt.END
        isAccessibilityHeading = size == Text.DISPLAY || size == Text.TITLE
    }

    fun label(
        value: CharSequence,
        drawable: Int = 0,
        fill: Int = R.color.accent,
    ) = text(value, Text.SMALL, Weight.STRONG, muted).apply {
        isAccessibilityHeading = true
        if (drawable == 0) return@apply
        setTextColor(ink)
        setCompoundDrawablesRelative(tile(drawable, fill, LABEL_TILE_DP), null, null, null)
        compoundDrawablePadding = dp(9)
        gravity = Gravity.CENTER_VERTICAL
    }

    /** A round accent mark above a page's words. */
    fun badge(drawable: Int) =
        ImageView(context).apply {
            setImageDrawable(icon(drawable, onAccent, 34))
            scaleType = ImageView.ScaleType.CENTER
            background = rounded(accent, 24)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }

    /** Several apps' icons in one small overlapping row. */
    fun stack(icons: List<Drawable>): Drawable? {
        if (icons.isEmpty()) return null
        val size = dp(TILE_DP)
        val step = size * 2 / STACK_SHOWN
        val all = LayerDrawable(icons.toTypedArray())
        icons.indices.forEach { at -> all.setLayerInset(at, at * step, 0, (icons.lastIndex - at) * step, 0) }
        all.setBounds(0, 0, size + step * icons.lastIndex, size)
        return all
    }

    /** An app's own icon, or one of ours, at the size the rows use. */
    private fun sized(picture: Drawable?) = picture?.apply { if (bounds.isEmpty) setBounds(0, 0, dp(28), dp(28)) }

    fun icon(
        drawable: Int,
        tint: Int,
        size: Int,
    ) = checkNotNull(context.getDrawable(drawable)).mutate().apply {
        setTint(tint)
        setBounds(0, 0, dp(size), dp(size))
        // A mark set inside text is not told which way the language reads.
        layoutDirection = context.resources.configuration.layoutDirection
    }

    /** A button with a word, an icon (0 for none), or both. */
    fun chip(
        value: CharSequence,
        drawable: Int,
        selected: Boolean = false,
        picture: Drawable? = null,
        onClick: (View) -> Unit,
    ): TextView {
        val tint = if (selected) onAccent else ink
        return text(value, Text.SMALL, if (selected) Weight.STRONG else Weight.MEDIUM, tint).apply {
            // An app's own icon keeps its colours; ours take the text colour.
            val mark =
                picture?.apply { setBounds(0, 0, dp(22), dp(22)) }
                    ?: if (drawable == 0) null else icon(drawable, tint, 17)
            setCompoundDrawablesRelative(mark, null, null, null)
            compoundDrawablePadding = if (value.isEmpty() || mark == null) 0 else dp(7)
            gravity = Gravity.CENTER_VERTICAL
            minHeight = dp(48)
            setPaddingRelative(dp(13), dp(8), dp(14), dp(8))
            background = if (selected) rounded(accent, PILL) else glass(PILL)
            setOnClickListener(onClick)
            isSelected = selected
            asButton()
        }
    }

    /** The time or date, kept current by the system. */
    fun clock(
        pattern: CharSequence?,
        size: Float,
        thin: Boolean = false,
    ) = TextClock(context).apply {
        pattern?.let {
            format12Hour = it
            format24Hour = it
        }
        textSize = size
        typeface = if (thin) Typeface.create(Typeface.SANS_SERIF, THIN, false) else medium
        gravity = Gravity.START
        textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        setTextColor(ink)
    }

    /** An app as an icon with its name under it. */
    private val appPx get() = (dp(APP_DP) * SCALES[UserStore(context).iconSize]).toInt()

    fun appCell(
        name: CharSequence,
        picture: Drawable?,
        onClick: (View) -> Unit,
    ) = text(name, Text.CAPTION, maxLines = 1).apply {
        textSize = Text.CAPTION.size * SCALES[UserStore(context).nameSize]
        picture(this, picture)
        compoundDrawablePadding = dp(5)
        ellipsize = TextUtils.TruncateAt.END
        setPadding(dp(2), 0, dp(2), 0)
        gravity = Gravity.CENTER_HORIZONTAL
        textAlignment = View.TEXT_ALIGNMENT_GRAVITY
        minHeight = dp(72)
        setOnClickListener(onClick)
    }

    /** Puts the icon on an [appCell], also on one already on screen. */
    fun picture(
        cell: TextView,
        picture: Drawable?,
    ) {
        picture?.setBounds(0, 0, appPx, appPx)
        cell.setCompoundDrawables(null, picture, null, null)
    }

    /** A group as a box of glass holding its apps, with [count] things waiting there in its corner. */
    fun group(
        apps: List<Drawable>,
        count: Int,
    ): Drawable {
        val mosaic =
            Mosaic(
                apps,
                (dp(GROUP_HEAD_DP) * context.resources.configuration.fontScale).toInt(),
                dp(GROUP_SIDE_DP),
                dp(FOLDER_GAP_DP),
                dp(APP_DP * 3 / 4),
                dp(GROUP_ICON_DP),
            )
        val layers = listOfNotNull(glass(GROUP_RADIUS), mosaic, count.takeIf { it > 0 }?.let(::countBadge))
        return LayerDrawable(layers.toTypedArray()).apply {
            if (count > 0) {
                setLayerSize(2, dp(DOT_DP), dp(DOT_DP))
                setLayerGravity(2, Gravity.TOP or Gravity.END)
                setLayerInsetTop(2, dp(GROUP_SIDE_DP))
                setLayerInsetEnd(2, dp(GROUP_SIDE_DP))
            }
        }
    }

    private fun countBadge(count: Int) =
        Badge(
            if (count >
                MOST_SHOWN
            ) {
                "$MOST_SHOWN+"
            } else {
                "$count"
            },
            accent,
            solid,
            medium,
        )

    /** Another app's glyph may be white, so it gets a dark round to stand on. */
    fun onInk(picture: Drawable): Drawable = LayerDrawable(arrayOf(rounded(solid, PILL), picture))

    /** An app's icon with the number of things waiting there in its corner. */
    fun dotted(
        picture: Drawable,
        count: Int,
    ): Drawable {
        val dot = countBadge(count)
        return LayerDrawable(arrayOf(picture, dot)).apply {
            setLayerSize(1, dp(DOT_DP), dp(DOT_DP))
            setLayerGravity(1, Gravity.TOP or Gravity.END)
        }
    }

    /** A person as a round picture, or as their first letter on a colour that stays theirs. */
    fun person(
        name: String,
        photo: Bitmap?,
    ): Drawable {
        val size = dp(PERSON_DP)
        val face = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(face)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val middle = size / 2f
        if (photo != null) {
            paint.shader =
                BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                    setLocalMatrix(
                        Matrix().apply { setScale(size / photo.width.toFloat(), size / photo.height.toFloat()) },
                    )
                }
            canvas.drawCircle(middle, middle, middle, paint)
        } else {
            paint.color = ACCENTS[Math.floorMod(name.hashCode(), ACCENTS.size)]
            canvas.drawCircle(middle, middle, middle, paint)
            paint.color = ink
            paint.typeface = semiBold
            paint.textSize = size * LETTER
            paint.textAlign = Paint.Align.CENTER
            val letter = String(Character.toChars(name.trim().codePointAt(0))).uppercase()
            canvas.drawText(letter, middle, middle - (paint.ascent() + paint.descent()) / 2, paint)
        }
        return BitmapDrawable(context.resources, face)
    }

    /** A folder's face: its first four apps on a pane. The icons passed in are resized, so pass fresh ones. */
    fun folderPicture(apps: List<Drawable>): Drawable {
        val size = appPx
        val picture = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(picture)
        val pane = rounded(surface, FOLDER_RADIUS)
        pane.setBounds(0, 0, size, size)
        pane.draw(canvas)
        val gap = dp(FOLDER_GAP_DP)
        val small = (size - 3 * gap) / 2
        apps.take(4).forEachIndexed { place, app ->
            val left = gap + (place % 2) * (small + gap)
            val top = gap + (place / 2) * (small + gap)
            app.setBounds(left, top, left + small, top + small)
            app.draw(canvas)
        }
        return BitmapDrawable(context.resources, picture)
    }

    /** A round sample of a colour to pick; the picked one wears a ring. */
    fun swatch(
        color: Int,
        picked: Boolean,
        description: CharSequence,
        onClick: () -> Unit,
    ) = ImageView(context).apply {
        val dot = rounded(color, PILL)
        if (picked) dot.setStroke(dp(3), ink)
        setImageDrawable(dot.apply { setSize(dp(SWATCH_DP), dp(SWATCH_DP)) })
        scaleType = ImageView.ScaleType.CENTER
        contentDescription = description
        isSelected = picked
        setOnClickListener { onClick() }
    }

    /** A few short choices in one track, every one as wide as the next. */
    fun segments(
        names: List<CharSequence>,
        chosen: Int,
        perRow: Int = names.size,
        onChoose: (Int) -> Unit,
    ) = column().apply {
        background = rounded(TRACK, TRACK_RADIUS)
        val around = dp(THUMB_GAP_DP)
        setPadding(around, around, around, around)
        names.indices.chunked(perRow).forEach { places ->
            val line = row()
            places.forEach { at -> line.addView(segment(names[at], at == chosen) { onChoose(at) }, filling(MATCH)) }
            // A short last row keeps the width of the ones above.
            repeat(perRow - places.size) { line.addView(View(context), filling()) }
            addView(line)
        }
    }

    private fun segment(
        name: CharSequence,
        picked: Boolean,
        onClick: () -> Unit,
    ) = text(name, Text.SMALL, if (picked) Weight.STRONG else Weight.MEDIUM, if (picked) onAccent else ink, 2).apply {
        gravity = Gravity.CENTER
        textAlignment = View.TEXT_ALIGNMENT_CENTER
        minHeight = dp(48)
        setPadding(dp(4), dp(4), dp(4), dp(4))
        if (picked) background = rounded(accent, TRACK_RADIUS - THUMB_GAP_DP)
        isSelected = picked
        setOnClickListener { onClick() }
        asButton()
    }

    /** A small picture of a ground to choose, with its name under it; the chosen one wears a ring. */
    fun sample(
        name: CharSequence,
        colours: IntArray,
        glyph: Int,
        picked: Boolean,
        onClick: () -> Unit,
    ) = text(name, Text.CAPTION, if (picked) Weight.STRONG else Weight.REGULAR, maxLines = 2).apply {
        val face = GradientDrawable(GradientDrawable.Orientation.TL_BR, colours)
        face.cornerRadius = dp(SAMPLE_RADIUS).toFloat()
        face.setStroke(dp(if (picked) 3 else 1), if (picked) ink else color(R.color.edge))
        val layers = if (glyph == 0) arrayOf<Drawable>(face) else arrayOf(face, icon(glyph, ink, 22))
        val picture = LayerDrawable(layers)
        if (glyph != 0) {
            picture.setLayerGravity(1, Gravity.CENTER)
            picture.setLayerSize(1, dp(22), dp(22))
        }
        picture.setBounds(0, 0, dp(SAMPLE_WIDTH_DP), dp(SAMPLE_HEIGHT_DP))
        setCompoundDrawables(null, picture, null, null)
        compoundDrawablePadding = dp(6)
        gravity = Gravity.CENTER_HORIZONTAL
        textAlignment = View.TEXT_ALIGNMENT_CENTER
        isSelected = picked
        setOnClickListener { onClick() }
        asButton()
    }

    /** One part of a [pane] that is not a row of its own: a small name, if any, over its control. */
    fun block(
        view: View,
        name: CharSequence? = null,
    ) = column().apply {
        setPadding(dp(16), dp(10), dp(16), dp(10))
        name?.let { addView(caption(it), LinearLayout.LayoutParams(WRAP, WRAP).apply { bottomMargin = dp(8) }) }
        addView(view, LinearLayout.LayoutParams(MATCH, WRAP))
    }

    /** A small heading over a part of a sheet. */
    fun caption(value: CharSequence) =
        text(value, Text.CAPTION, Weight.STRONG, muted).apply { setPaddingRelative(dp(6), 0, 0, 0) }

    /** The bar at the top of a sheet that shows it can be pushed away. */
    fun handle() =
        View(context).apply {
            background = rounded(muted, 2)
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(4)).apply { gravity = Gravity.CENTER_HORIZONTAL }
        }

    /** Words followed by the arrow that says they go somewhere. */
    fun onward(value: CharSequence) =
        SpannableStringBuilder(value).append("  ").apply {
            val arrow = icon(R.drawable.ic_next, accent, 18)
            setSpan(ImageSpan(arrow, ImageSpan.ALIGN_CENTER), length - 1, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }

    /** A large figure in thin strokes. */
    fun figure(value: CharSequence) =
        text(value, Text.DISPLAY, maxLines = 1).apply {
            textSize = FIGURE_SP
            typeface = Typeface.create(Typeface.SANS_SERIF, THIN, false)
        }

    /** A square of glass with one glyph, for the phone's everyday apps. */
    fun square(
        drawable: Int,
        description: CharSequence,
        onClick: () -> Unit,
    ) = ImageView(context).apply {
        setImageDrawable(icon(drawable, ink, 22))
        scaleType = ImageView.ScaleType.CENTER
        contentDescription = description
        setOnClickListener { onClick() }
    }

    /** A round icon-only button. [description] is what a screen reader says. */
    fun iconButton(
        drawable: Int,
        description: CharSequence,
        fill: Int = surface,
        tint: Int = ink,
    ) = ImageView(context).apply {
        setImageDrawable(icon(drawable, tint, 24))
        scaleType = ImageView.ScaleType.CENTER
        background = rounded(fill, 28)
        contentDescription = description
        minimumWidth = dp(56)
        minimumHeight = dp(56)
    }

    /** A wide button. The primary one is filled, the other is just words. */
    fun button(
        value: CharSequence,
        primary: Boolean = true,
        drawable: Int = 0,
        onClick: (View) -> Unit,
    ) = text(value, Text.BODY, Weight.STRONG, if (primary) onSolid else ink).apply {
        if (drawable != 0) text = withIcon(value, icon(drawable, if (primary) accent else ink, 18))
        gravity = Gravity.CENTER
        textAlignment = View.TEXT_ALIGNMENT_GRAVITY
        if (primary) background = rounded(solid, BUTTON_RADIUS)
        minHeight = dp(56)
        setOnClickListener(onClick)
        asButton()
    }

    private fun withIcon(
        value: CharSequence,
        mark: Drawable,
    ) = SpannableStringBuilder("  ").append(value).apply {
        setSpan(ImageSpan(mark, ImageSpan.ALIGN_CENTER), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    fun field(
        hint: CharSequence,
        value: String = "",
        minLines: Int = 1,
        maxLines: Int = FIELD_LINES,
    ) = EditText(context).apply {
        setText(value)
        this.hint = hint
        setTextColor(ink)
        setHintTextColor(muted)
        typeface = regular
        textSize = Text.BODY.size
        this.minLines = minLines
        this.maxLines = maxLines
        gravity = Gravity.TOP
        inputType =
            InputType.TYPE_CLASS_TEXT or
            InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or
            if (maxLines > 1) InputType.TYPE_TEXT_FLAG_MULTI_LINE else 0
        importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
        background = glass(24)
        setPadding(dp(20), dp(14), dp(20), dp(14))
    }

    /** A frosted row that holds other views. */
    fun panelRow() =
        row().apply {
            background = glass(24)
            minimumHeight = dp(56)
            setPaddingRelative(dp(20), dp(4), dp(6), dp(4))
        }

    /** A row the user ticks on and off. */
    fun choice(
        value: CharSequence,
        picture: Drawable?,
        selected: Boolean,
        onClick: (View) -> Unit,
    ) = text(value, Text.BODY, if (selected) Weight.STRONG else Weight.REGULAR).apply {
        picture?.setBounds(0, 0, dp(32), dp(32))
        val mark = if (selected) icon(R.drawable.ic_check, ink, 22) else null
        setCompoundDrawablesRelative(picture, null, mark, null)
        compoundDrawablePadding = dp(12)
        gravity = Gravity.CENTER_VERTICAL
        minHeight = dp(56)
        setPaddingRelative(dp(12), dp(8), dp(16), dp(8))
        background = if (selected) rounded(surface, 24).apply { setStroke(dp(2), accent) } else glass(24)
        this.isSelected = selected
        setOnClickListener(onClick)
    }

    /** A setting that is on or off. The whole row is the target. */
    fun toggle(
        title: CharSequence,
        note: CharSequence = "",
        checked: Boolean,
        picture: Drawable? = null,
        onChange: (Boolean) -> Unit,
    ) = Switch(context).apply {
        text = titled(title, note)
        setCompoundDrawablesRelative(sized(picture), null, null, null)
        compoundDrawablePadding = dp(12)
        isChecked = checked
        setTextColor(ink)
        typeface = regular
        textSize = Text.BODY.size
        textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        minHeight = dp(56)
        switchPadding = dp(12)
        // The system's track is see-through and all but vanishes on a pale pane: ours is solid.
        thumbDrawable =
            LayerDrawable(arrayOf(switchShape(Color.WHITE, accent, SWITCH_DP, SWITCH_DP))).apply {
                val around = dp(THUMB_GAP_DP)
                setLayerInset(0, around, around, around, around)
            }
        trackDrawable = switchShape(muted, solid, SWITCH_DP * 2, SWITCH_DP)
        setPaddingRelative(dp(20), dp(8), dp(16), dp(8))
        background = glass(24)
        setOnCheckedChangeListener { _, value -> onChange(value) }
    }

    private fun switchShape(
        off: Int,
        on: Int,
        width: Int,
        height: Int,
    ) = StateListDrawable().apply {
        listOf(intArrayOf(android.R.attr.state_checked) to on, intArrayOf() to off).forEach { (state, fill) ->
            addState(state, rounded(fill, PILL).apply { setSize(dp(width), dp(height)) })
        }
    }

    /** Rows that belong together share one pane, with a hairline between them. */
    fun pane(): LinearLayout =
        column().apply {
            background = glass(PANE_RADIUS)
            setPadding(0, dp(4), 0, dp(4))
            val line = rounded(muted and HAIRLINE_ALPHA, 0).apply { setSize(0, dp(1)) }
            dividerDrawable = InsetDrawable(line, dp(20), 0, dp(20), 0)
            showDividers = LinearLayout.SHOW_DIVIDER_MIDDLE
        }

    /** Adds a row to a [pane]: the pane is its background. */
    fun LinearLayout.row(view: View) {
        view.background = null
        addView(view, LinearLayout.LayoutParams(MATCH, WRAP))
    }

    /** A setting that opens something. */
    fun link(
        title: CharSequence,
        note: CharSequence = "",
        picture: Drawable? = null,
        onClick: (View) -> Unit,
    ) = text(titled(title, note), Text.BODY).apply {
        setCompoundDrawablesRelative(sized(picture), null, icon(R.drawable.ic_next, muted, 20), null)
        compoundDrawablePadding = dp(12)
        gravity = Gravity.CENTER_VERTICAL
        minHeight = dp(56)
        setPaddingRelative(dp(20), dp(8), dp(16), dp(8))
        background = glass(24)
        setOnClickListener(onClick)
        asButton()
    }

    /** A screen reader should call what can be pressed a button. */
    private fun View.asButton() {
        accessibilityDelegate =
            object : View.AccessibilityDelegate() {
                override fun onInitializeAccessibilityNodeInfo(
                    host: View,
                    info: AccessibilityNodeInfo,
                ) {
                    super.onInitializeAccessibilityNodeInfo(host, info)
                    info.className = Button::class.java.name
                }
            }
    }

    private fun titled(
        title: CharSequence,
        note: CharSequence,
    ) = SpannableStringBuilder(title).apply {
        if (note.isEmpty()) return@apply
        append("\n")
        val from = length
        append(note)
        setSpan(RelativeSizeSpan(Text.SMALL.size / Text.BODY.size), from, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        setSpan(ForegroundColorSpan(muted), from, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    fun flow() = FlowLayout(context)

    fun row() = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }

    fun column() = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

    /** Full width, with a gap above. */
    fun below(
        gap: Int,
        height: Int = WRAP,
    ) = LinearLayout.LayoutParams(MATCH, height).apply { topMargin = dp(gap) }

    /** Own size, with a gap before. */
    fun after(gap: Int) = LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = dp(gap) }

    /** Takes the width that is left. */
    fun filling(
        height: Int = WRAP,
        gap: Int = 0,
    ) = LinearLayout.LayoutParams(0, height, 1f).apply { marginStart = dp(gap) }

    fun color(resource: Int) = context.getColor(resource)

    companion object {
        const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
        const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT
        private const val BUTTON_RADIUS = 28
        private const val PILL = 28
        private const val THIN = 300
        private const val FIGURE_SP = 32f
        private const val TILE_DP = 36
        private const val STACK_SHOWN = 3
        private val SCALES = floatArrayOf(0.85f, 1f, 1.15f)
        private const val APP_DP = 64
        private const val SWATCH_DP = 36
        private const val DOT_DP = 22
        private const val SWITCH_DP = 28
        private const val THUMB_GAP_DP = 3
        private const val TRACK = 0x14000000
        private const val TRACK_RADIUS = 18
        private const val SAMPLE_RADIUS = 18
        private const val SAMPLE_WIDTH_DP = 62
        private const val SAMPLE_HEIGHT_DP = 80
        private const val PANE_RADIUS = 28
        private const val HAIRLINE_ALPHA = 0x33FFFFFF
        private const val MOST_SHOWN = 99
        private const val REGULAR_WEIGHT = 400
        private const val MEDIUM_WEIGHT = 500
        private const val STRONG_WEIGHT = 600
        private const val PERSON_DP = 40
        private const val LETTER = 0.45f
        private const val FROST = 0xB3FFFFFF.toInt()
        private const val FROST_TOP = 0xE6FFFFFF.toInt()
        private const val FROST_LOW = 0x99FFFFFF.toInt()

        /** A pop-up over a picture: white enough to read on, with the wallpaper's colour left to show. */
        private const val SHEET_FROST = 0xE6FFFFFF.toInt()

        /** Lime, amber, sky, rose, violet: all light enough for dark words on them. */
        val ACCENTS =
            intArrayOf(
                0xFFDCFF4F.toInt(),
                0xFFFFC163.toInt(),
                0xFF8BE3FF.toInt(),
                0xFFFF9FCF.toInt(),
                0xFFC3B2FF.toInt(),
            )
        private const val FOLDER_RADIUS = 18
        private const val FOLDER_GAP_DP = 8
        private const val GROUP_RADIUS = 28
        private const val GROUP_HEAD_DP = 40
        private const val GROUP_SIDE_DP = 12
        private const val GROUP_ICON_DP = 68
        private const val LABEL_TILE_DP = 24
        private const val TILE_PADDING = 5
        private const val LAST_DELAYED = 8
        private const val STEP_MILLIS = 35L
        private const val FALL_DP = 90
        private const val FALL_MILLIS = 180L
        private const val DROP_DP = 48
        private const val DROP_MILLIS = 340L
        private const val ARRIVE_MILLIS = 260L
        private const val FIELD_LINES = 6
    }
}
