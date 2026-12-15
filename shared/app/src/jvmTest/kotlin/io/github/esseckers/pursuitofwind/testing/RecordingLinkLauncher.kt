package io.github.esseckers.pursuitofwind.testing

import io.github.esseckers.pursuitofwind.core.platform.LinkLauncher

/** The system's link opening in tests: keeps what would have been opened, and answers with [result]. */
internal class RecordingLinkLauncher : LinkLauncher {
    val opened = mutableListOf<String>()

    /** What [open] answers: false is "nothing can open it". */
    var result: Boolean = true

    override fun open(url: String): Boolean {
        opened += url
        return result
    }
}
