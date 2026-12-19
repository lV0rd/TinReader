package io.github.lv0rd.tinreader.ui

import io.github.lv0rd.tinreader.ui.tr
import io.github.lv0rd.tinreader.ui.trp

import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes

/**
 * Translated text, usable anywhere (screens, view models, enums). Android picks the language: the phone's,
 * or the one chosen for TinReader in Settings → Apps → TinReader → Language. Changing it restarts the
 * screens, so text is always current.
 */
object Strings {
    lateinit var context: Context
}

fun tr(@StringRes id: Int, vararg args: Any): String =
    if (args.isEmpty()) Strings.context.getString(id) else Strings.context.getString(id, *args)

/** Text that depends on a count ("1 book", "3 books"). The count is also the first format argument. */
fun trp(@PluralsRes id: Int, count: Int, vararg args: Any): String =
    Strings.context.resources.getQuantityString(id, count, *(if (args.isEmpty()) arrayOf<Any>(count) else args))
