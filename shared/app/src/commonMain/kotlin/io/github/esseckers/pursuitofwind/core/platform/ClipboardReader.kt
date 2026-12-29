package io.github.esseckers.pursuitofwind.core.platform

/**
 * What the rider copied last. Read only at the moment they ask to paste: the system may tell them, or ask them, that
 * the app reads it. Each platform binds its own in its Koin platform module.
 */
internal interface ClipboardReader {
    /** The copied text; null when there is none, or the system did not hand it over. */
    fun text(): String?
}
