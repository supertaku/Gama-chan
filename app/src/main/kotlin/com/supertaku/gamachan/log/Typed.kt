package com.supertaku.gamachan.log

import java.io.Serializable

/** What is in the log bar, and the words in it that the owner made plain text. */
data class Typed(val text: String = "", val plain: List<Span> = emptyList()) : Serializable {

    /** After typing. A plain word stays plain as long as it is not the one being changed. */
    fun edit(next: String): Typed {
        val before = text.commonPrefixWith(next).length
        val after = text.substring(before).commonSuffixWith(next.substring(before)).length
        val shift = next.length - text.length
        val words = wordSpans(next)
        val kept = plain.mapNotNull { span ->
            when {
                span.end <= before -> span
                span.start >= text.length - after -> Span(span.start + shift, span.end + shift)
                else -> null
            }
        }.filter { span -> words.any { it.start == span.start } && words.any { it.end == span.end } }
        return Typed(next, kept)
    }

    /** A tap on a highlighted word makes it plain text, and a tap on a plain one has it read again. */
    fun toggle(span: Span): Typed =
        copy(plain = if (span in plain) plain - span else (plain + span).sortedBy { it.start })
}
