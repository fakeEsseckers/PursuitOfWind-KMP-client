package io.github.esseckers.pursuitofwind.app

import androidx.compose.ui.window.ComposeUIViewController
import platform.UIKit.UIViewController

/**
 * Entry point for the iOS app's screen: hosts [App] in a UIKit view controller (see iosApp/iosApp/ContentView.swift).
 * The graph is normally up already, started by the app delegate; starting it here too is harmless.
 */
@Suppress("FunctionName", "ktlint:standard:function-naming")
fun MainViewController(): UIViewController {
    startPursuitOfWindIos()
    return ComposeUIViewController { App() }
}
