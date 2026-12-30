package id.esseckers.pursuitofwind.app

import androidx.compose.runtime.Composable
import id.esseckers.pursuitofwind.app.navigation.AppNavigation
import id.esseckers.pursuitofwind.core.designsystem.theme.PursuitOfWindTheme

/**
 * Root composable shared by the Android and iOS apps. Koin must be started first (`startPursuitOfWind` on Android,
 * `MainViewController` on iOS).
 */
@Composable
fun App() {
    PursuitOfWindTheme {
        AppNavigation()
    }
}
