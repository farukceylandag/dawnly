package app.dawnly.ui.panel

import android.app.Activity
import android.app.AlertDialog
import android.widget.EditText
import android.widget.LinearLayout
import app.dawnly.R
import app.dawnly.ai.AiApps
import app.dawnly.data.BasketItem
import app.dawnly.data.Command
import app.dawnly.ui.Style

/** The panel's pop-ups. Each one reports the user's choice and changes nothing itself. */
class PanelDialogs(
    private val activity: Activity,
    private val style: Style,
    private val apps: AiApps,
) {
    fun newCommand(onSave: (name: String, prompt: String) -> Unit) {
        val name = EditText(activity).apply { setHint(R.string.command_name_hint) }
        val prompt =
            EditText(activity).apply {
                setHint(R.string.command_prompt_hint)
                minLines = 2
            }
        val form =
            LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(style.dp(22), style.dp(8), style.dp(22), 0)
                addView(name)
                addView(prompt)
            }
        AlertDialog
            .Builder(activity)
            .setTitle(R.string.command_new)
            .setView(form)
            .setPositiveButton(R.string.save) { _, _ ->
                val typedName = name.text.toString().trim()
                val typedPrompt = prompt.text.toString().trim()
                if (typedName.isNotEmpty() && typedPrompt.isNotEmpty()) onSave(typedName, typedPrompt)
            }.setNegativeButton(R.string.cancel, null)
            .show()
    }

    fun deleteCommand(
        command: Command,
        onDelete: () -> Unit,
    ) {
        AlertDialog
            .Builder(activity)
            .setMessage(activity.getString(R.string.command_delete_question, command.name))
            .setPositiveButton(R.string.delete) { _, _ -> onDelete() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    fun pickApps(
        targets: List<String>,
        chosen: Set<String>,
        onPick: (Set<String>) -> Unit,
    ) {
        val sorted = targets.sortedBy { apps.name(it).lowercase() }
        val selected = chosen.toMutableSet()
        AlertDialog
            .Builder(activity)
            .setTitle(R.string.your_ai_apps)
            .setMultiChoiceItems(
                sorted.map(apps::name).toTypedArray<CharSequence>(),
                BooleanArray(sorted.size) { sorted[it] in selected },
            ) { _, index, checked ->
                if (checked) selected.add(sorted[index]) else selected.remove(sorted[index])
            }.setPositiveButton(android.R.string.ok) { _, _ -> onPick(selected) }
            .show()
    }

    fun basket(
        items: List<BasketItem>,
        onSend: () -> Unit,
        onEmpty: () -> Unit,
    ) {
        val images = items.count { it.image.isNotEmpty() }
        val texts = items.map { it.text }.filter { it.isNotEmpty() }
        val summary =
            buildList {
                if (images > 0) add(activity.resources.getQuantityString(R.plurals.images, images, images))
                addAll(texts)
            }.joinToString("\n\n")
        AlertDialog
            .Builder(activity)
            .setTitle(R.string.basket)
            .setMessage(summary)
            .setPositiveButton(R.string.send) { _, _ -> onSend() }
            .setNeutralButton(R.string.empty) { _, _ -> onEmpty() }
            .setNegativeButton(R.string.close, null)
            .show()
    }
}
