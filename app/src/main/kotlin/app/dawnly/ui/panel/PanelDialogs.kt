package app.dawnly.ui.panel

import android.app.Activity
import android.widget.LinearLayout
import android.widget.ScrollView
import app.dawnly.R
import app.dawnly.ai.AiApps
import app.dawnly.data.BasketItem
import app.dawnly.data.Command
import app.dawnly.ui.Style
import app.dawnly.ui.showSheet

/** The panel's pop-ups. Each one reports the user's choice and changes nothing outside itself. */
class PanelDialogs(
    private val activity: Activity,
    private val style: Style,
    private val apps: AiApps,
) {
    /** [targets] are the AI apps a command can be tied to; an empty pick means whichever is selected. */
    fun newCommand(
        targets: List<String>,
        current: String,
        onSave: (Command) -> Unit,
    ) {
        activity.showSheet(style, activity.getString(R.string.command_new)) { body, close ->
            val name = style.field(activity.getString(R.string.command_name_hint), maxLines = 1)
            val prompt = style.field(activity.getString(R.string.command_prompt_hint), minLines = 3)
            body.addView(name, style.below(14))
            body.addView(prompt, style.below(8))

            var app = current
            val choices = style.flow()
            body.addView(choices, style.below(12))

            fun showChoices() {
                choices.removeAllViews()
                targets.forEach { target ->
                    choices.addView(
                        style.chip(apps.name(target), R.drawable.ic_star, target == app, apps.icon(target)) {
                            app = if (target == app) "" else target
                            showChoices()
                        },
                    )
                }
            }
            showChoices()

            val save =
                style.button(activity.getString(R.string.save), drawable = R.drawable.ic_check) {
                    val command = Command(name.text.toString().trim(), prompt.text.toString().trim(), app)
                    if (command.name.isNotEmpty() && command.prompt.isNotEmpty()) {
                        onSave(command)
                        close()
                    }
                }
            body.addView(save, style.below(16, height = style.dp(BUTTON_DP)))
        }
    }

    fun commands(
        items: List<Command>,
        onDelete: (Command) -> Unit,
        onAdd: () -> Unit,
    ) {
        activity.showSheet(style, activity.getString(R.string.commands)) { body, close ->
            items.forEach { command ->
                val row =
                    removableRow(command.name) {
                        close()
                        onDelete(command)
                    }
                body.addView(row, style.below(8))
            }
            val add =
                style.button(activity.getString(R.string.command_add), drawable = R.drawable.ic_add) {
                    close()
                    onAdd()
                }
            body.addView(add, style.below(16, height = style.dp(BUTTON_DP)))
        }
    }

    fun deleteCommand(
        command: Command,
        onDelete: () -> Unit,
    ) {
        val question = activity.getString(R.string.command_delete_question, command.name)
        activity.showSheet(style, question) { body, close ->
            val delete =
                style.button(activity.getString(R.string.delete), drawable = R.drawable.ic_close) {
                    onDelete()
                    close()
                }
            body.addView(delete, style.below(16, height = style.dp(BUTTON_DP)))
            val cancel = style.button(activity.getString(R.string.cancel), primary = false) { close() }
            body.addView(cancel, style.below(4, height = style.dp(BUTTON_DP)))
        }
    }

    fun pickApps(
        targets: List<String>,
        chosen: Set<String>,
        onPick: (Set<String>) -> Unit,
    ) {
        val selected = chosen.toMutableSet()
        activity.showSheet(style, activity.getString(R.string.your_ai_apps)) { body, close ->
            val list = style.column()
            val height = activity.resources.displayMetrics.heightPixels / 2
            body.addView(ScrollView(activity).apply { addView(list) }, style.below(10, height = height))
            val ordered = targets.sortedWith(compareBy({ it !in chosen }, { apps.name(it).lowercase() }))

            fun showApps() {
                list.removeAllViews()
                ordered.forEach { target ->
                    val row =
                        style.choice(apps.name(target), apps.icon(target), target in selected) {
                            if (!selected.remove(target)) selected.add(target)
                            showApps()
                        }
                    list.addView(row, style.below(8))
                }
            }
            showApps()

            val save =
                style.button(activity.getString(R.string.save), drawable = R.drawable.ic_check) {
                    onPick(selected)
                    close()
                }
            body.addView(save, style.below(16, height = style.dp(BUTTON_DP)))
        }
    }

    fun basket(
        items: List<BasketItem>,
        sendLabel: String,
        onChange: (List<BasketItem>) -> Unit,
        onSend: (List<BasketItem>) -> Unit,
    ) {
        val kept = items.toMutableList()
        activity.showSheet(style, activity.getString(R.string.basket)) { body, close ->
            val list = style.column()
            body.addView(list, style.below(10))

            fun showItems() {
                list.removeAllViews()
                kept.forEach { item ->
                    val row =
                        removableRow(label(item)) {
                            kept.remove(item)
                            onChange(kept.toList())
                            if (kept.isEmpty()) close() else showItems()
                        }
                    list.addView(row, style.below(8))
                }
            }
            showItems()

            val send =
                style.button(sendLabel, drawable = R.drawable.ic_second) {
                    close()
                    onSend(kept)
                }
            body.addView(send, style.below(16, height = style.dp(BUTTON_DP)))
            val empty =
                style.button(activity.getString(R.string.empty), primary = false, drawable = R.drawable.ic_close) {
                    onChange(emptyList())
                    close()
                }
            body.addView(empty, style.below(4, height = style.dp(BUTTON_DP)))
        }
    }

    private fun label(item: BasketItem) =
        item.text.ifEmpty { activity.resources.getQuantityString(R.plurals.images, 1, 1) }

    private fun removableRow(
        label: String,
        onRemove: () -> Unit,
    ): LinearLayout {
        val row = style.panelRow()
        row.addView(style.text(label, Style.Text.BODY, maxLines = 2), style.filling())
        val remove = style.iconButton(R.drawable.ic_close, activity.getString(R.string.delete), fill = 0)
        remove.setOnClickListener { onRemove() }
        row.addView(remove, LinearLayout.LayoutParams(style.dp(48), style.dp(48)))
        return row
    }

    private companion object {
        const val BUTTON_DP = 56
    }
}
