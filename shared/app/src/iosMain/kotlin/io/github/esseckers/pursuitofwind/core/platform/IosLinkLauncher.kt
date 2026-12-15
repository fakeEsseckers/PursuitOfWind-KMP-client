package io.github.esseckers.pursuitofwind.core.platform

import platform.Foundation.NSURL
import platform.UIKit.UIApplication

/**
 * Opens a link with [UIApplication.openURL]: Google Maps (a universal link) when it is installed, otherwise the browser.
 * The system answers after the call returns, so true means the link was handed over; false is a string that is not a URL.
 */
internal class IosLinkLauncher : LinkLauncher {
    override fun open(url: String): Boolean {
        val target = NSURL.URLWithString(url) ?: return false
        UIApplication.sharedApplication.openURL(target, options = emptyMap<Any?, Any>(), completionHandler = null)
        return true
    }
}
