package app.dawnly.core

/** The few words for the sky, out of the weather service's WMO codes. */
enum class Sky {
    CLEAR,
    CLOUDY,
    FOG,
    RAIN,
    SNOW,
    STORM,
    ;

    companion object {
        fun of(code: Int): Sky =
            when (code) {
                0, 1 -> CLEAR
                45, 48 -> FOG
                in 51..67, in 80..82 -> RAIN
                in 71..77, 85, 86 -> SNOW
                in 95..99 -> STORM
                else -> CLOUDY
            }
    }
}
