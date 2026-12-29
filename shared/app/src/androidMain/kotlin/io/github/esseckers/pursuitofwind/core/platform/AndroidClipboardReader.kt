package io.github.esseckers.pursuitofwind.core.platform

import android.content.ClipboardManager
import android.content.Context

/**
 * The Android clipboard. The system hands it only to the app the rider is in, and shows them that it was read
 * (Android 12 and later).
 */
internal class AndroidClipboardReader(
    private val context: Context,
) : ClipboardReader {
    override fun text(): String? {
        val clip = context.getSystemService(ClipboardManager::class.java)?.primaryClip
        // Text as it is; a link copied as an address is written out.
        return clip
            ?.takeIf { it.itemCount > 0 }
            ?.getItemAt(0)
            ?.coerceToText(context)
            ?.toString()
    }
}
