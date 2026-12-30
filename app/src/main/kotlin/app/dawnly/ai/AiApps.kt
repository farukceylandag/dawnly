package app.dawnly.ai

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable

/** The AI apps on the phone, reached through their share targets. */
class AiApps(
    private val context: Context,
    private val images: ImageStore = ImageStore(context),
) {
    enum class Result { SENT, SENT_AND_COPIED, REFUSED }

    /** Package names of every app that accepts this kind of content. */
    fun targets(withImage: Boolean): List<String> {
        val probe = Intent(Intent.ACTION_SEND).setType(if (withImage) "image/*" else "text/plain")
        return context.packageManager
            .queryIntentActivities(probe, 0)
            .map { it.activityInfo.packageName }
            .filterNot { it == context.packageName }
            .distinct()
    }

    /** The user's pick, or the known AI apps before the first pick. Known apps come first. */
    fun shown(
        targets: List<String>,
        chosen: Set<String>?,
    ): List<String> {
        val wanted = chosen ?: KNOWN.toSet()
        return targets.filter { it in wanted }.sortedBy { KNOWN.indexOf(it).takeIf { at -> at >= 0 } ?: KNOWN.size }
    }

    /** A pick made from [offered] must not forget the apps that were not on that list. */
    fun merged(
        picked: Set<String>,
        offered: List<String>,
        chosen: Set<String>?,
    ): Set<String> = picked + (chosen ?: shown(targets(false), null).toSet()).filterNot { it in offered }

    fun name(packageName: String): String =
        try {
            val info = context.packageManager.getApplicationInfo(packageName, 0)
            context.packageManager.getApplicationLabel(info).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            packageName
        }

    fun icon(packageName: String): Drawable? =
        try {
            context.packageManager.getApplicationIcon(packageName)
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }

    fun send(
        packageName: String,
        text: String,
        imageNames: List<String>,
    ): Result {
        val uris = ArrayList(imageNames.map(images::uri))
        val intent =
            Intent(if (uris.size > 1) Intent.ACTION_SEND_MULTIPLE else Intent.ACTION_SEND)
                .setPackage(packageName)
                .setType(if (uris.isEmpty()) "text/plain" else "image/*")
        if (text.isNotEmpty()) intent.putExtra(Intent.EXTRA_TEXT, text)
        val copy = uris.isNotEmpty() && text.isNotEmpty()
        if (uris.isNotEmpty()) {
            val clip = ClipData.newRawUri("", uris.first())
            uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
            intent.clipData = clip
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (uris.size > 1) {
                intent.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            } else {
                intent.putExtra(Intent.EXTRA_STREAM, uris.first())
            }
        }
        // Its own task: from the home screen it would join ours, and the Home button would end the chat.
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            // Some apps drop the text that comes with an image, so it is copied too.
            if (copy) context.copyToClipboard(text)
            context.startActivity(intent)
            if (copy) Result.SENT_AND_COPIED else Result.SENT
        } catch (_: ActivityNotFoundException) {
            Result.REFUSED
        } catch (_: SecurityException) {
            Result.REFUSED
        }
    }

    private companion object {
        val KNOWN =
            listOf(
                "com.anthropic.claude",
                "com.google.android.apps.bard",
                "com.openai.chatgpt",
                "ai.x.grok",
                "ai.perplexity.app.android",
                "com.microsoft.copilot",
                "com.deepseek.chat",
                "ai.mistral.chat",
            )
    }
}

fun Context.copyToClipboard(text: String) {
    getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Dawnly", text))
}
