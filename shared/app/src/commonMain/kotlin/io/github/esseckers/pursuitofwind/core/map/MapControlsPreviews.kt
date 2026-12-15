package io.github.esseckers.pursuitofwind.core.map

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.esseckers.pursuitofwind.core.designsystem.theme.PursuitOfWindTheme

// The map's controls on a plain background, in both themes; the screens' previews show them over a map.

@Composable
private fun MapControlsPreview(darkTheme: Boolean) {
    PursuitOfWindTheme(darkTheme = darkTheme) {
        Box(modifier = Modifier.width(160.dp).height(320.dp)) {
            MapControls(zoom = rememberMapZoom(), onMyLocation = {}, covered = PaddingValues(), tagPrefix = "preview")
        }
    }
}

@Preview
@Composable
private fun MapControlsLightPreview() = MapControlsPreview(darkTheme = false)

@Preview
@Composable
private fun MapControlsDarkPreview() = MapControlsPreview(darkTheme = true)
