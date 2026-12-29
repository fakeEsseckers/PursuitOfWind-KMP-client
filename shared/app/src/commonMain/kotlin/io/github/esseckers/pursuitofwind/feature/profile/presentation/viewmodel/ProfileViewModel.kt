package io.github.esseckers.pursuitofwind.feature.profile.presentation.viewmodel

import androidx.lifecycle.viewModelScope
import io.github.esseckers.pursuitofwind.core.launchFinishing
import io.github.esseckers.pursuitofwind.core.mvi.MviViewModel
import io.github.esseckers.pursuitofwind.data.model.AppError
import io.github.esseckers.pursuitofwind.data.model.Outcome
import io.github.esseckers.pursuitofwind.data.model.Profile
import io.github.esseckers.pursuitofwind.data.model.errorOrNull
import io.github.esseckers.pursuitofwind.data.model.valueOrNull
import io.github.esseckers.pursuitofwind.feature.profile.domain.repository.ProfileEditRepository
import io.github.esseckers.pursuitofwind.feature.profile.presentation.mapper.ProfileFormMapper
import io.github.esseckers.pursuitofwind.feature.profile.presentation.model.AlertsWish
import io.github.esseckers.pursuitofwind.feature.profile.presentation.model.ProfileCheck
import io.github.esseckers.pursuitofwind.feature.profile.presentation.model.ProfileEffect
import io.github.esseckers.pursuitofwind.feature.profile.presentation.model.ProfileIntent
import io.github.esseckers.pursuitofwind.feature.profile.presentation.model.ProfileState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch

/**
 * The profile form in MVI, for onboarding and the Profile tab alike. The saved profile comes in while the form is
 * shown; edits change the draft only. [ProfileIntent.Save] checks the draft, saves it when it differs from the saved
 * profile, and confirms with [ProfileEffect.Saved]. A failed save is part of the state, so the rider can try again.
 * The app's language is not part of the draft: picking one stores it at once. Neither are the alerts about new session
 * windows: turning them on asks the system through [ProfileEffect.AskForNotifications], and its yes stores the choice.
 * Nor is "I rent kites", a choice of this device that is stored as soon as it is switched.
 */
internal class ProfileViewModel(
    private val repository: ProfileEditRepository,
) : MviViewModel<ProfileState, ProfileIntent, ProfileResult, ProfileEffect>(ProfileState(), ProfileReducer) {
    /** The search for a saved profile runs once, however often the screen is made anew. */
    private var search: Job? = null

    override fun onIntent(intent: ProfileIntent) {
        when (intent) {
            // In silence: a rider without a connection fills in the form as a new one does. The find comes through [bind].
            ProfileIntent.FindSaved -> {
                if (search == null) search = viewModelScope.launch { repository.refresh() }
            }

            is ProfileIntent.Edit -> {
                dispatchResult(ProfileResult.Edited(intent.edit))
            }

            ProfileIntent.Save -> {
                save()
            }

            // The choice is stored and comes back through [bind]; the whole app switches as it is stored.
            is ProfileIntent.ChooseLanguage -> {
                viewModelScope.launch { repository.setLanguage(intent.language) }
            }

            // Like the language, the stored choice comes back through [bind]; the switch never moves before the store answers.
            is ProfileIntent.SetRentalKites -> {
                viewModelScope.launch { repository.setRentalKites(intent.on) }
            }

            is ProfileIntent.SetAlerts -> {
                if (intent.on) askForAlerts() else dropAlerts()
            }

            is ProfileIntent.NotificationsChecked -> {
                notificationsChecked(intent.allowed)
            }

            ProfileIntent.OpenNotificationSettings -> {
                postEffect(ProfileEffect.OpenNotificationSettings)
            }

            ProfileIntent.AskToDeleteAccount -> {
                askToDelete()
            }

            ProfileIntent.DismissDeleteDialog -> {
                dispatchResult(ProfileResult.DeleteDismissed)
            }

            ProfileIntent.ConfirmDeleteAccount -> {
                deleteAccount()
            }
        }
    }

    override fun bind(): Flow<ProfileResult> =
        merge(
            repository.profile.map { ProfileResult.Loaded(it) },
            repository.language.map { ProfileResult.LanguageChanged(it) },
            repository.alerts.map { ProfileResult.AlertsChosen(it) },
            repository.rentalKites.map { ProfileResult.RentalKitesChanged(it) },
        )

    /** One question at a time: a second tap while the system is being asked does nothing. */
    private fun askForAlerts() {
        // Not with the deletion dialog open: nothing is asked or stored for a rider who is going.
        if (currentState.inputs.alertsWish == AlertsWish.ASKING || currentState.deletion != null) return
        dispatchResult(ProfileResult.AlertsWished(AlertsWish.ASKING))
        postEffect(ProfileEffect.AskForNotifications)
    }

    /** Takes back the wish, stored or not. Like the language, the stored choice comes back through [bind]. */
    private fun dropAlerts() {
        dispatchResult(ProfileResult.AlertsWished(AlertsWish.NONE))
        viewModelScope.launch { repository.setAlerts(on = false) }
    }

    /**
     * What the system says about the app's notifications. A yes stores a wish the rider has, whether the system was
     * just asked or refused it earlier and allows it now, as after a visit to its settings. A no to the question makes
     * the wish a refused one. Without a wish, nothing follows: notifications being allowed turns no alerts on.
     */
    private fun notificationsChecked(allowed: Boolean) {
        val wish = currentState.inputs.alertsWish
        dispatchResult(ProfileResult.NotificationsChecked(allowed))
        when {
            wish == AlertsWish.NONE -> Unit
            allowed -> storeAlerts()
            wish == AlertsWish.ASKING -> dispatchResult(ProfileResult.AlertsWished(AlertsWish.REFUSED))
        }
    }

    /** The stored choice ends the wish as it comes back through [bind]; a choice that cannot be stored ends it here. */
    private fun storeAlerts() {
        // Not once the account is on its way out: the choice would be stored for a rider who is gone.
        if (currentState.deletion != null) return
        viewModelScope.launch {
            if (repository.setAlerts(on = true) is Outcome.Failure) dispatchResult(ProfileResult.AlertsWished(AlertsWish.NONE))
        }
    }

    /** One save at a time; a tap while the form is loading or saving does nothing. */
    private fun save() {
        // Nothing is written for an account that is being deleted: a save after it would sign in a new rider.
        if (currentState.loading || currentState.saving || currentState.deletion != null) return
        dispatchResult(ProfileResult.Submitted)
        when (val profile = currentState.validProfile) {
            // Not valid: the errors show now.
            null -> Unit

            currentState.inputs.saved -> postEffect(ProfileEffect.Saved)

            else -> store(profile)
        }
    }

    /**
     * The first save waits for a search that is still running: it can find a profile with choices the form does not show
     * ([ProfileFormMapper.formOf]), and those are not to be replaced by defaults.
     */
    private fun store(profile: Profile) {
        val (form, known) = currentState.form to currentState.inputs.saved
        dispatchResult(ProfileResult.SaveStarted)
        viewModelScope.launchFinishing(
            unfinished = Outcome.Failure(AppError.Unknown("Saving did not finish")),
            work = {
                search?.join()
                val found = if (known == null) repository.profile.first() else null
                val merged = found?.let { ProfileFormMapper.check(ProfileFormMapper.formOf(it, typed = form)) as? ProfileCheck.Valid }
                repository.save(merged?.profile ?: profile)
            },
        ) { outcome ->
            dispatchResult(ProfileResult.SaveFinished(error = outcome.errorOrNull(), saved = outcome.valueOrNull()))
            if (outcome is Outcome.Success) postEffect(ProfileEffect.Saved)
        }
    }

    /** The dialog opens once; a second tap while it is open does nothing. */
    private fun askToDelete() {
        if (currentState.deletion != null) return
        dispatchResult(ProfileResult.DeleteAsked)
    }

    /**
     * One request at a time: a second "Delete" while it runs does nothing. Not while a save runs either, which could
     * end after the deletion and write the profile of a rider who is gone; "Delete" is disabled meanwhile, and the
     * rider confirms again once the save has ended. Success is an effect, and the state stays "deleting" until the app
     * leaves the screen, so nothing flashes in between.
     */
    private fun deleteAccount() {
        val deletion = currentState.deletion ?: return
        if (deletion.deleting || currentState.saving || currentState.inputs.deleted) return
        dispatchResult(ProfileResult.DeleteStarted)
        viewModelScope.launchFinishing(
            unfinished = Outcome.Failure(AppError.Unknown("Deleting the account did not finish")),
            work = { repository.deleteAccount() },
        ) { outcome ->
            dispatchResult(ProfileResult.DeleteFinished(error = outcome.errorOrNull()))
            if (outcome is Outcome.Success) postEffect(ProfileEffect.AccountDeleted)
        }
    }
}
