package app.dawnly.ui

import app.dawnly.R

/** The colours of the glass ground: what the sky behind every screen is made of. */
enum class Tone(
    val label: Int,
    val top: Int,
    val middle: Int,
    val low: Int,
    val bottom: Int,
    val one: Int,
    val two: Int,
    val three: Int,
    val sheet: Int,
    /** The same ground for a widget, which cannot run the glass. */
    val widget: Int,
) {
    SUNRISE(
        R.string.background_sunrise,
        R.color.glow_start,
        R.color.glow_middle,
        R.color.sky_low,
        R.color.glow_end,
        R.color.blob_one,
        R.color.blob_two,
        R.color.blob_three,
        R.color.sheet_tint,
        R.drawable.widget_ground,
    ),
    SEA(
        R.string.tone_sea,
        R.color.sea_top,
        R.color.sea_middle,
        R.color.sea_low,
        R.color.sea_bottom,
        R.color.sea_one,
        R.color.sea_two,
        R.color.sea_three,
        R.color.sea_sheet,
        R.drawable.widget_ground_sea,
    ),
    MINT(
        R.string.tone_mint,
        R.color.mint_top,
        R.color.mint_middle,
        R.color.mint_low,
        R.color.mint_bottom,
        R.color.mint_one,
        R.color.mint_two,
        R.color.mint_three,
        R.color.mint_sheet,
        R.drawable.widget_ground_mint,
    ),
    LILAC(
        R.string.tone_lilac,
        R.color.lilac_top,
        R.color.lilac_middle,
        R.color.lilac_low,
        R.color.lilac_bottom,
        R.color.lilac_one,
        R.color.lilac_two,
        R.color.lilac_three,
        R.color.lilac_sheet,
        R.drawable.widget_ground_lilac,
    ),
}
