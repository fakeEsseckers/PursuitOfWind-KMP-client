package io.github.esseckers.pursuitofwind.core.platform

import platform.UIKit.UIPasteboard

/** The iOS pasteboard. The system asks the rider before it hands over what another app put there. */
internal class IosClipboardReader : ClipboardReader {
    override fun text(): String? = UIPasteboard.generalPasteboard.run { string ?: URL?.absoluteString }
}
