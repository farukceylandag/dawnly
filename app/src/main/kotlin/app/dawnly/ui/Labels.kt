package app.dawnly.ui

import app.dawnly.R
import app.dawnly.core.Group
import app.dawnly.core.QuickAction
import app.dawnly.core.Shelf

/** The words and pictures for the shared module's values. */
val QuickAction.label: Int
    get() =
        when (this) {
            QuickAction.REPLY -> R.string.action_reply
            QuickAction.TRANSLATE, QuickAction.TRANSLATE_IMAGE -> R.string.action_translate
            QuickAction.SUMMARIZE, QuickAction.DESCRIBE_IMAGE -> R.string.action_summarize
            QuickAction.CHECK -> R.string.action_check
            QuickAction.DECLINE -> R.string.action_decline
            QuickAction.EXPLAIN_ERROR -> R.string.action_error
            QuickAction.EXPLAIN_BILL -> R.string.action_bill
        }

val QuickAction.icon: Int
    get() =
        when (this) {
            QuickAction.REPLY -> R.drawable.ic_reply
            QuickAction.TRANSLATE, QuickAction.TRANSLATE_IMAGE -> R.drawable.ic_translate
            QuickAction.SUMMARIZE, QuickAction.DESCRIBE_IMAGE -> R.drawable.ic_summary
            QuickAction.CHECK -> R.drawable.ic_check
            QuickAction.DECLINE -> R.drawable.ic_decline
            QuickAction.EXPLAIN_ERROR -> R.drawable.ic_warn
            QuickAction.EXPLAIN_BILL -> R.drawable.ic_bill
        }

val Group.label: Int
    get() =
        when (this) {
            Group.LIVE -> R.string.group_live
            Group.MESSAGES -> R.string.group_messages
            Group.MAIL -> R.string.group_mail
            Group.CALENDAR -> R.string.group_calendar
            Group.MONEY -> R.string.group_money
            Group.SHOPPING -> R.string.group_shopping
            Group.DEVELOPER -> R.string.group_developer
            Group.SOCIAL -> R.string.group_social
            Group.OTHER -> R.string.group_other
        }

val Group.icon: Int
    get() =
        when (this) {
            Group.LIVE -> R.drawable.ic_live
            Group.MESSAGES -> R.drawable.ic_second
            Group.MAIL -> R.drawable.ic_mail
            Group.CALENDAR -> R.drawable.ic_calendar
            Group.MONEY -> R.drawable.ic_money
            Group.SHOPPING -> R.drawable.ic_basket
            Group.DEVELOPER -> R.drawable.ic_code
            Group.SOCIAL -> R.drawable.ic_people
            Group.OTHER -> R.drawable.ic_other
        }

val Group.tint: Int
    get() =
        when (this) {
            Group.LIVE -> R.color.group_live
            Group.MESSAGES -> R.color.group_messages
            Group.MAIL -> R.color.group_mail
            Group.CALENDAR -> R.color.group_calendar
            Group.MONEY -> R.color.group_money
            Group.SHOPPING -> R.color.group_shopping
            Group.DEVELOPER -> R.color.group_developer
            Group.SOCIAL -> R.color.group_social
            Group.OTHER -> R.color.group_other
        }

val QuickAction.tint: Int
    get() =
        when (this) {
            QuickAction.REPLY -> R.color.group_messages
            QuickAction.TRANSLATE, QuickAction.TRANSLATE_IMAGE -> R.color.group_mail
            QuickAction.SUMMARIZE, QuickAction.DESCRIBE_IMAGE -> R.color.group_money
            QuickAction.CHECK -> R.color.group_developer
            QuickAction.DECLINE -> R.color.group_calendar
            QuickAction.EXPLAIN_ERROR -> R.color.group_shopping
            QuickAction.EXPLAIN_BILL -> R.color.group_social
        }

val Shelf.label: Int
    get() =
        when (this) {
            Shelf.SOCIAL -> R.string.group_social
            Shelf.WORK -> R.string.shelf_work
            Shelf.MONEY -> R.string.group_money
            Shelf.SHOPPING -> R.string.group_shopping
            Shelf.TRAVEL -> R.string.shelf_travel
            Shelf.MEDIA -> R.string.shelf_media
            Shelf.GAMES -> R.string.shelf_games
            Shelf.TOOLS -> R.string.shelf_tools
        }

val Shelf.icon: Int
    get() =
        when (this) {
            Shelf.SOCIAL -> R.drawable.ic_people
            Shelf.WORK -> R.drawable.ic_mail
            Shelf.MONEY -> R.drawable.ic_money
            Shelf.SHOPPING -> R.drawable.ic_basket
            Shelf.TRAVEL -> R.drawable.ic_travel
            Shelf.MEDIA -> R.drawable.ic_media
            Shelf.GAMES -> R.drawable.ic_games
            Shelf.TOOLS -> R.drawable.ic_tools
        }

val Shelf.tint: Int
    get() =
        when (this) {
            Shelf.SOCIAL -> R.color.group_social
            Shelf.WORK -> R.color.group_mail
            Shelf.MONEY -> R.color.group_money
            Shelf.SHOPPING -> R.color.group_shopping
            Shelf.TRAVEL -> R.color.group_messages
            Shelf.MEDIA -> R.color.group_calendar
            Shelf.GAMES -> R.color.group_developer
            Shelf.TOOLS -> R.color.group_other
        }
