package io.github.esseckers.pursuitofwind.testing

import io.github.esseckers.pursuitofwind.core.platform.ClipboardReader

/** The clipboard in tests: what the test [copied], and how often the app looked ([reads]). */
internal class ScriptedClipboard : ClipboardReader {
    var copied: String? = null
    var reads = 0
        private set

    override fun text(): String? {
        reads++
        return copied
    }
}
