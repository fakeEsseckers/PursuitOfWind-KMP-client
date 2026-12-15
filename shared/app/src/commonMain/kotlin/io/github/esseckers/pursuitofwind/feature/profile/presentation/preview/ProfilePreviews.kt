package io.github.esseckers.pursuitofwind.feature.profile.presentation.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import io.github.esseckers.pursuitofwind.core.designsystem.theme.PursuitOfWindTheme
import io.github.esseckers.pursuitofwind.feature.profile.presentation.model.ProfileMode
import io.github.esseckers.pursuitofwind.feature.profile.presentation.model.ProfileState
import io.github.esseckers.pursuitofwind.feature.profile.presentation.view.ProfileScreen

// One preview per state of the profile form, on the data in ProfilePreviewData.

@Composable
private fun ProfilePreview(
    state: ProfileState,
    mode: ProfileMode = ProfileMode.TAB,
    darkTheme: Boolean = false,
) {
    PursuitOfWindTheme(darkTheme = darkTheme) { ProfileScreen(state = state, mode = mode, onIntent = {}, deletionOffered = true) }
}

@Preview
@Composable
private fun ProfileSetUpPreview() = ProfilePreview(ProfilePreviewData.empty, mode = ProfileMode.SET_UP)

@Preview
@Composable
private fun ProfileSetUpDarkPreview() = ProfilePreview(ProfilePreviewData.empty, mode = ProfileMode.SET_UP, darkTheme = true)

@Preview
@Composable
private fun ProfileSavedPreview() = ProfilePreview(ProfilePreviewData.saved)

@Preview
@Composable
private fun ProfileEditedDarkPreview() = ProfilePreview(ProfilePreviewData.edited, darkTheme = true)

@Preview
@Composable
private fun ProfileInvalidPreview() = ProfilePreview(ProfilePreviewData.invalid, mode = ProfileMode.SET_UP)

@Preview
@Composable
private fun ProfileSaveFailedPreview() = ProfilePreview(ProfilePreviewData.saveFailed)

@Preview
@Composable
private fun ProfileLoadingPreview() = ProfilePreview(ProfilePreviewData.loading)

@Preview
@Composable
private fun ProfileSavingPreview() = ProfilePreview(ProfilePreviewData.saving)

@Preview
@Composable
private fun ProfileAlertsOnPreview() = ProfilePreview(ProfilePreviewData.alertsOn)

@Preview
@Composable
private fun ProfileAlertsBlockedDarkPreview() = ProfilePreview(ProfilePreviewData.alertsBlocked, darkTheme = true)

@Preview
@Composable
private fun ProfileRentalDarkPreview() = ProfilePreview(ProfilePreviewData.rental, darkTheme = true)

@Preview
@Composable
private fun ProfileDeleteAskedPreview() = ProfilePreview(ProfilePreviewData.deleteAsked)

@Preview
@Composable
private fun ProfileDeleteAskedWithCrewDarkPreview() = ProfilePreview(ProfilePreviewData.deleteAskedWithCrew, darkTheme = true)

@Preview
@Composable
private fun ProfileDeletingPreview() = ProfilePreview(ProfilePreviewData.deleting)

@Preview
@Composable
private fun ProfileDeleteFailedDarkPreview() = ProfilePreview(ProfilePreviewData.deleteFailed, darkTheme = true)
