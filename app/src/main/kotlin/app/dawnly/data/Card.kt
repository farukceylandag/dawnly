package app.dawnly.data

import app.dawnly.core.Group

/** One notification, as kept on the phone. */
data class Card(
    val key: String,
    val packageName: String,
    val group: Group,
    val title: String,
    val text: String,
    val time: Long,
)
