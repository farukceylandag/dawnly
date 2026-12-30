package app.dawnly.ui.panel

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.graphics.Insets
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import app.dawnly.R
import app.dawnly.ai.AiApps
import app.dawnly.ai.ImageStore
import app.dawnly.core.QuickAction
import app.dawnly.data.BasketItem
import app.dawnly.data.Command
import app.dawnly.data.UserStore
import app.dawnly.notify.DawnlyListener
import app.dawnly.ui.FlowLayout
import app.dawnly.ui.Style
import app.dawnly.ui.icon
import app.dawnly.ui.label
import app.dawnly.ui.today.TodayActivity
import java.util.Locale

/** The bottom sheet every entry point opens: pick what to do, pick an AI, send. */
class PanelActivity :
    Activity(),
    VoiceInput.Listener {
    private val style by lazy { Style(this) }
    private val user by lazy { UserStore(this) }
    private val images by lazy { ImageStore(this) }
    private val apps by lazy { AiApps(this, images) }
    private val dialogs by lazy { PanelDialogs(this, style, apps) }
    private val voice by lazy { VoiceInput(this, this) }

    private val attached = ArrayList<String>()
    private var shared = ""
    private var target = ""

    /** The selected action: its title, and the prompt it puts before the text. */
    private var actionName = ""
    private var prompt = ""
    private var textBeforeSpeaking = ""

    private lateinit var input: EditText
    private lateinit var chips: FlowLayout
    private lateinit var appRow: LinearLayout
    private lateinit var send: TextView
    private lateinit var basket: TextView

    private val language: String
        get() =
            resources.configuration.locales[0]
                .getDisplayLanguage(Locale.ENGLISH)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DawnlyListener.reconnect(this)
        images.prune(user.basket.map { it.image }.toSet())
        receive(intent)
        build()
        if (intent.getBooleanExtra(EXTRA_TALK, false)) input.post(::listen)
        if (intent.getBooleanExtra(EXTRA_TODAY, false)) openToday()
    }

    override fun onDestroy() {
        voice.release()
        super.onDestroy()
    }

    private fun receive(intent: Intent) {
        val request = Request.from(intent)
        shared = request.text
        val copies = request.images.mapNotNull(images::copy)
        attached.addAll(copies)
        if (copies.size < request.images.size) toast(R.string.image_unreadable)
    }

    // region Layout

    private fun build() {
        val sheet =
            style.column().apply {
                setPadding(style.dp(16), style.dp(10), style.dp(16), style.dp(18))
                background = style.glow(SHEET_RADIUS)
                isClickable = true
            }
        sheet.addView(header())
        if (attached.isNotEmpty()) sheet.addView(thumbnails(), style.below(12))
        input = textField()
        sheet.addView(input, style.below(12))
        chips = FlowLayout(this)
        sheet.addView(chips, style.below(14))
        appRow = style.row()
        sheet.addView(sideways(appRow), style.below(14))
        sheet.addView(footer(), style.below(14))

        showChips()
        showApps()
        showBasketCount()
        present(sheet)
    }

    private fun present(sheet: View) {
        val scroll =
            ScrollView(this).apply {
                clipToOutline = true
                addView(sheet)
            }
        val root =
            FrameLayout(this).apply {
                setOnClickListener { finish() }
                addView(scroll, FrameLayout.LayoutParams(Style.MATCH, Style.WRAP, Gravity.BOTTOM))
                setOnApplyWindowInsetsListener { view, insets ->
                    val bars: Insets = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
                    view.setPadding(style.dp(8), bars.top + style.dp(8), style.dp(8), bars.bottom + style.dp(8))
                    insets
                }
            }
        if (windowManager.isCrossWindowBlurEnabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.attributes = window.attributes.apply { blurBehindRadius = style.dp(18) }
        }
        setContentView(root)
        sheet.translationY = style.dp(220).toFloat()
        sheet
            .animate()
            .translationY(0f)
            .setDuration(SLIDE_MILLIS)
            .start()
    }

    private fun header() =
        style.row().apply {
            val name = style.text(getString(R.string.brand), Style.Text.TITLE, Style.Weight.MEDIUM)
            addView(name, style.filling())
            addView(style.chip(getString(R.string.today), R.drawable.ic_summary) { openToday() })
            basket = style.chip("", R.drawable.ic_basket) { showBasket() }
            addView(basket, style.after(8))
        }

    private fun textField() =
        EditText(this).apply {
            setText(shared)
            setHint(if (attached.isEmpty()) R.string.ask_hint else R.string.note_hint)
            setTextColor(style.ink)
            setHintTextColor(style.muted)
            textSize = Style.Text.BODY.size
            maxLines = MAX_INPUT_LINES
            inputType =
                InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
            background = style.rounded(style.surface, 20)
            setPadding(style.dp(16), style.dp(12), style.dp(16), style.dp(12))
        }

    private fun thumbnails(): View {
        val row = style.row()
        val options = BitmapFactory.Options().apply { inSampleSize = THUMBNAIL_SAMPLE }
        attached.forEach { name ->
            val view =
                ImageView(this).apply {
                    setImageBitmap(BitmapFactory.decodeFile(images.file(name).path, options))
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    contentDescription = getString(R.string.attached_image)
                    background = style.rounded(style.surface, 18)
                    clipToOutline = true
                }
            row.addView(view, LinearLayout.LayoutParams(style.dp(96), style.dp(96)).apply { marginEnd = style.dp(8) })
        }
        return sideways(row)
    }

    private fun sideways(content: View) =
        HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(content)
        }

    @SuppressLint("ClickableViewAccessibility") // press-and-hold; a screen reader click starts listening
    private fun footer() =
        style.row().apply {
            send = style.text("", Style.Text.BODY, Style.Weight.STRONG, style.onPrimary)
            send.gravity = Gravity.CENTER
            send.background = style.rounded(style.primary, 26)
            send.setOnClickListener { deliver() }
            addView(send, style.filling(height = style.dp(56)))

            val add = style.iconButton(R.drawable.ic_add, getString(R.string.basket_add))
            add.setOnClickListener { addToBasket() }
            addView(add, style.after(8))

            val mic =
                style.iconButton(
                    R.drawable.ic_mic,
                    getString(R.string.hold_to_talk),
                    style.accent,
                    style.onAccent,
                )
            mic.setOnClickListener { listen() }
            mic.setOnTouchListener { view, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        view.isPressed = true
                        listen()
                    }

                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        view.isPressed = false
                        voice.stop()
                    }
                }
                true
            }
            addView(mic, style.after(8))
        }

    // endregion

    // region Actions

    private fun showChips() {
        chips.removeAllViews()
        addSecondOpinion()
        val offered = if (attached.isEmpty()) QuickAction.FOR_TEXT else QuickAction.FOR_IMAGE
        offered.forEach { addAction(getString(it.label), it.icon, it.prompt(language)) }
        user.commands.forEach(::addCommand)
        chips.addView(style.chip(getString(R.string.command_add), R.drawable.ic_add) { newCommand() })
    }

    /** Offered when other text than the last question was shared back, most likely an answer. */
    private fun addSecondOpinion() {
        val question = user.lastQuestion
        if (question.isEmpty() || shared.isEmpty() || shared == question || attached.isNotEmpty()) return
        val request = QuickAction.secondOpinion(question, language)
        addAction(getString(R.string.second_opinion), R.drawable.ic_second, request)
    }

    private fun addAction(
        name: String,
        icon: Int,
        request: String,
        app: String = "",
    ): TextView {
        val selected = name == actionName
        val chip =
            style.chip(name, icon, selected) {
                if (selected) select("", "") else select(name, request, app)
            }
        chips.addView(chip)
        return chip
    }

    private fun addCommand(command: Command) {
        addAction(command.name, R.drawable.ic_star, command.prompt, command.app).setOnLongClickListener {
            dialogs.deleteCommand(command) {
                user.commands -= command
                showChips()
            }
            true
        }
    }

    private fun select(
        name: String,
        request: String,
        app: String = "",
    ) {
        actionName = name
        prompt = request
        if (app.isNotEmpty()) target = app
        showChips()
        showApps()
    }

    private fun newCommand() {
        dialogs.newCommand { name, request ->
            user.commands += Command(name, request, target)
            showChips()
        }
    }

    // endregion

    // region AI apps

    private fun showApps() {
        appRow.removeAllViews()
        val shown = apps.shown(apps.targets(attached.isNotEmpty()), user.chosenApps)
        if (target !in shown) target = shown.firstOrNull().orEmpty()
        shown.forEach(::addApp)

        val icon = if (shown.isEmpty()) R.drawable.ic_add else R.drawable.ic_edit
        val label = getString(if (shown.isEmpty()) R.string.choose_apps else R.string.edit)
        addAppCell(style.iconButton(icon, label), label, selected = false) { pickApps() }

        send.text =
            if (target.isEmpty()) getString(R.string.send) else getString(R.string.send_to, apps.name(target))
    }

    private fun addApp(packageName: String) {
        val selected = packageName == target
        val icon =
            ImageView(this).apply {
                setImageDrawable(packageManager.getApplicationIcon(packageName))
                setPadding(style.dp(5), style.dp(5), style.dp(5), style.dp(5))
                if (selected) {
                    background = style.rounded(0, 20).apply { setStroke(style.dp(3), style.accent) }
                }
                contentDescription = apps.name(packageName)
            }
        addAppCell(icon, apps.name(packageName), selected) {
            target = packageName
            showApps()
        }
    }

    private fun addAppCell(
        icon: ImageView,
        name: String,
        selected: Boolean,
        onClick: () -> Unit,
    ) {
        val cell = style.column().apply { gravity = Gravity.CENTER_HORIZONTAL }
        cell.addView(icon, LinearLayout.LayoutParams(style.dp(56), style.dp(56)))
        val weight = if (selected) Style.Weight.STRONG else Style.Weight.REGULAR
        val tint = if (selected) style.ink else style.muted
        val caption = style.text(name, Style.Text.CAPTION, weight, tint, maxLines = 1)
        caption.gravity = Gravity.CENTER
        cell.addView(caption, LinearLayout.LayoutParams(style.dp(68), Style.WRAP))
        icon.setOnClickListener { onClick() }
        cell.setOnClickListener { onClick() }
        appRow.addView(cell, LinearLayout.LayoutParams(style.dp(70), Style.WRAP))
    }

    private fun pickApps() {
        val targets = apps.targets(attached.isNotEmpty())
        dialogs.pickApps(targets, apps.shown(targets, user.chosenApps).toSet()) {
            user.chosenApps = it
            showApps()
        }
    }

    // endregion

    // region Sending and the basket

    private fun message(): String {
        val body = input.text.toString().trim()
        return listOf(prompt, body).filter { it.isNotEmpty() }.joinToString("\n\n")
    }

    private fun deliver() {
        if (target.isEmpty()) return pickApps()
        val text = message()
        if (text.isEmpty() && attached.isEmpty()) return toast(R.string.nothing_to_send)
        if (!sendTo(text, attached)) return
        val asked = input.text.toString().isNotBlank() && actionName != getString(R.string.second_opinion)
        if (asked) user.lastQuestion = text
        finish()
    }

    private fun sendTo(
        text: String,
        imageNames: List<String>,
    ): Boolean {
        val result = apps.send(target, text, imageNames)
        when (result) {
            AiApps.Result.SENT -> Unit
            AiApps.Result.SENT_AND_COPIED -> toast(R.string.also_copied)
            AiApps.Result.REFUSED -> toast(R.string.app_refused)
        }
        return result != AiApps.Result.REFUSED
    }

    private fun addToBasket() {
        val text = input.text.toString().trim()
        val added =
            listOfNotNull(text.takeIf { it.isNotEmpty() }?.let { BasketItem(text = it) }) +
                attached.map { BasketItem(image = it) }
        if (added.isEmpty()) return toast(R.string.nothing_to_send)
        user.basket += added
        toast(R.string.added_to_basket)
        finish()
    }

    private fun showBasketCount() {
        val count = user.basket.size
        basket.text = String.format(resources.configuration.locales[0], "%d", count)
        basket.compoundDrawablePadding = style.dp(7)
        basket.contentDescription = getString(R.string.basket)
    }

    private fun showBasket() {
        val items = user.basket
        if (items.isEmpty()) return toast(R.string.basket_is_empty)
        dialogs.basket(
            items,
            onSend = { sendBasket(items) },
            onEmpty = {
                user.basket = emptyList()
                showBasketCount()
            },
        )
    }

    private fun sendBasket(items: List<BasketItem>) {
        if (target.isEmpty()) return pickApps()
        val texts = items.map { it.text }.filter { it.isNotEmpty() }.joinToString("\n\n") { "- $it" }
        val text = listOf(prompt, texts).filter { it.isNotEmpty() }.joinToString("\n\n")
        if (sendTo(text, items.map { it.image }.filter { it.isNotEmpty() })) finish()
    }

    // endregion

    // region Voice

    private fun listen() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), MICROPHONE_REQUEST)
            return
        }
        if (!voice.isAvailable()) return toast(R.string.no_speech)
        textBeforeSpeaking = input.text.toString()
        voice.start()
    }

    override fun onListening() {
        input.setHint(R.string.listening)
    }

    override fun onWords(
        words: String,
        final: Boolean,
    ) {
        if (words.isNotEmpty()) {
            input.setText(listOf(textBeforeSpeaking, words).filter { it.isNotEmpty() }.joinToString("\n"))
        }
        if (final) {
            input.setHint(R.string.ask_hint)
            matchCommand()
        }
    }

    override fun onFailed() {
        input.setHint(R.string.ask_hint)
        toast(R.string.voice_failed)
    }

    /** Saying a saved command's name first picks that command. */
    private fun matchCommand() {
        val said = input.text.toString()
        val command = user.commands.firstOrNull { said.startsWith(it.name, ignoreCase = true) } ?: return
        input.setText(said.drop(command.name.length).trimStart(' ', ',', '.', ':', '\n'))
        select(command.name, command.prompt, command.app)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        val granted = grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED
        toast(if (granted) R.string.microphone_allowed else R.string.microphone_denied)
    }

    // endregion

    private fun openToday() = startActivity(Intent(this, TodayActivity::class.java))

    private fun toast(message: Int) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    companion object {
        const val EXTRA_TALK = "talk"
        const val EXTRA_TODAY = "today"
        private const val MICROPHONE_REQUEST = 1
        private const val SHEET_RADIUS = 36
        private const val SLIDE_MILLIS = 320L
        private const val MAX_INPUT_LINES = 5
        private const val THUMBNAIL_SAMPLE = 8
    }
}
