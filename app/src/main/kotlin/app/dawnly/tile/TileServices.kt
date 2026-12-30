package app.dawnly.tile

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.TileService
import app.dawnly.ui.panel.PanelActivity

/** Quick Settings tile that opens the panel. */
open class AskTileService : TileService() {
    protected open val startsListening = false

    @SuppressLint("StartActivityAndCollapseDeprecated") // the Intent form is the only one before Android 14
    override fun onClick() {
        val open =
            Intent(this, PanelActivity::class.java)
                .putExtra(PanelActivity.EXTRA_TALK, startsListening)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val request = if (startsListening) 1 else 0
            val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            startActivityAndCollapse(PendingIntent.getActivity(this, request, open, flags))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(open)
        }
    }
}

/** Same panel, already listening. */
class TalkTileService : AskTileService() {
    override val startsListening = true
}
