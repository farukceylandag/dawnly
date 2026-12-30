package app.dawnly.ui

import app.dawnly.R
import app.dawnly.core.Group
import app.dawnly.core.QuickAction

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
