package io.github.esseckers.pursuitofwind.feature.profile.data.repository

import co.touchlab.kermit.Logger
import io.github.esseckers.pursuitofwind.core.AppFeatures
import io.github.esseckers.pursuitofwind.data.model.AppLanguage
import io.github.esseckers.pursuitofwind.data.model.Outcome
import io.github.esseckers.pursuitofwind.data.model.Profile
import io.github.esseckers.pursuitofwind.data.repository.AccountRepository
import io.github.esseckers.pursuitofwind.data.repository.PreferencesRepository
import io.github.esseckers.pursuitofwind.data.repository.ProfileRepository
import io.github.esseckers.pursuitofwind.data.repository.WindowAlertsRepository
import io.github.esseckers.pursuitofwind.feature.profile.domain.repository.ProfileEditRepository
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * [ProfileEditRepository] over the shared [ProfileRepository], [PreferencesRepository], [WindowAlertsRepository] and
 * [AccountRepository]. A cached profile that cannot be read shows as none, so the rider can fill in the form again and
 * the save replaces it.
 */
internal class ProfileEditRepositoryImpl(
    private val profiles: ProfileRepository,
    private val preferences: PreferencesRepository,
    private val windowAlerts: WindowAlertsRepository,
    private val account: AccountRepository,
    features: AppFeatures,
) : ProfileEditRepository {
    override val crewOn: Boolean = features.crew

    override val profile: Flow<Profile?> =
        profiles.profile
            .map<_, Profile?> { it.value?.copy(rentalKites = false) }
            .catch { failure ->
                Logger.withTag("Profile").e(failure) { "Reading the cached profile failed" }
                emit(null)
            }.distinctUntilChanged()

    override val language: Flow<AppLanguage> =
        preferences.language.catch { failure ->
            Logger.withTag("Profile").e(failure) { "Reading the language failed" }
            emit(AppLanguage.SYSTEM)
        }

    override val alerts: Flow<Boolean> =
        windowAlerts.enabled
            .catch { failure ->
                Logger.withTag("Profile").e(failure) { "Reading the alerts choice failed" }
                emit(false)
            }.distinctUntilChanged()

    override val rentalKites: Flow<Boolean> =
        profiles.rentalKites
            .catch { failure ->
                Logger.withTag("Profile").e(failure) { "Reading the rental kites choice failed" }
                emit(false)
            }.distinctUntilChanged()

    override suspend fun save(profile: Profile): Outcome<Profile> =
        when (val outcome = profiles.save(profile)) {
            is Outcome.Success -> Outcome.Success(outcome.value.copy(rentalKites = false))
            is Outcome.Failure -> outcome
        }

    override suspend fun setLanguage(language: AppLanguage): Outcome<Unit> = preferences.setLanguage(language)

    override suspend fun setAlerts(on: Boolean): Outcome<Unit> = windowAlerts.setEnabled(on)

    override suspend fun setRentalKites(on: Boolean): Outcome<Unit> = profiles.setRentalKites(on)

    override suspend fun deleteAccount(): Outcome<Unit> = withContext(NonCancellable) { account.deleteAccount() }
}
