package app.dawnly.ui.home

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.telephony.TelephonyManager
import app.dawnly.core.Sky
import app.dawnly.data.UserStore
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.concurrent.thread
import kotlin.math.roundToInt

/** Today's weather from open-meteo.com, asked at most every half hour and kept in between. */
class Weather(
    private val context: Context,
) {
    data class Now(
        val degrees: Int,
        val sky: Sky,
    )

    private val kept = context.getSharedPreferences("weather", Context.MODE_PRIVATE)

    val allowed
        get() =
            context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED

    fun last(): Now? {
        if (!allowed || !kept.contains(CODE)) return null
        if (System.currentTimeMillis() - kept.getLong(AT, 0) > STALE_MILLIS) return null
        return Now(kept.getInt(DEGREES, 0), Sky.of(kept.getInt(CODE, 0)))
    }

    /** Calls [onNew] on the main thread when a newer reading has arrived. */
    @SuppressLint("MissingPermission")
    fun refresh(
        onNew: () -> Unit,
        atOnce: Boolean = false,
    ) {
        val now = System.currentTimeMillis()
        if (!allowed || (!atOnce && now - kept.getLong(AT, 0) < FRESH_MILLIS) || now - asked < RETRY_MILLIS) return
        asked = now
        val places = context.getSystemService(LocationManager::class.java)
        // An old fix may be another city.
        val known =
            places
                .getProviders(true)
                .mapNotNull(places::getLastKnownLocation)
                .maxByOrNull { it.time }
                ?.takeIf { now - it.time < STALE_MILLIS }
        if (known != null) return fetch(known, onNew)
        if (!places.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) return
        places.getCurrentLocation(LocationManager.NETWORK_PROVIDER, null, context.mainExecutor) { place ->
            place?.let { fetch(it, onNew) }
        }
    }

    /** The location is rounded to one decimal, about ten kilometres. */
    private fun fetch(
        place: Location,
        onNew: () -> Unit,
    ) {
        val network = context.getSystemService(TelephonyManager::class.java).networkCountryIso.uppercase()
        val fahrenheit =
            when (UserStore(context).degrees) {
                "F" -> true
                "C" -> false
                else -> network.ifEmpty { Locale.getDefault().country } in FAHRENHEIT
            }
        val address =
            String.format(
                Locale.ROOT,
                "https://api.open-meteo.com/v1/forecast?latitude=%.1f&longitude=%.1f" +
                    "&current=temperature_2m,weather_code&temperature_unit=%s",
                place.latitude,
                place.longitude,
                if (fahrenheit) "fahrenheit" else "celsius",
            )
        thread {
            try {
                val link = URL(address).openConnection() as HttpURLConnection
                link.connectTimeout = TIMEOUT_MILLIS
                link.readTimeout = TIMEOUT_MILLIS
                val answer = link.inputStream.bufferedReader().use { it.readText() }
                val current = JSONObject(answer).getJSONObject("current")
                kept
                    .edit()
                    .putInt(DEGREES, current.getDouble("temperature_2m").roundToInt())
                    .putInt(CODE, current.getInt("weather_code"))
                    .putLong(AT, System.currentTimeMillis())
                    .apply()
                context.mainExecutor.execute(onNew)
            } catch (_: IOException) {
                // Offline: the last reading stays until it is too old to show.
            } catch (_: JSONException) {
                // An answer in another shape is treated the same way.
            }
        }
    }

    private companion object {
        const val DEGREES = "degrees"
        const val CODE = "code"
        const val AT = "at"
        const val FRESH_MILLIS = 30 * 60 * 1000L
        const val STALE_MILLIS = 3 * 60 * 60 * 1000L
        const val TIMEOUT_MILLIS = 8000

        /** Without a network every return home would otherwise ask again. */
        const val RETRY_MILLIS = 60 * 1000L
        var asked = 0L
        val FAHRENHEIT = setOf("US", "LR", "MM")
    }
}
