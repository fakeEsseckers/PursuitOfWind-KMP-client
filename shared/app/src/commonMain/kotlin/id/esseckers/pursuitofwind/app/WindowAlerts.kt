package id.esseckers.pursuitofwind.app

import id.esseckers.pursuitofwind.app.language.AppLocale
import id.esseckers.pursuitofwind.data.model.AppLanguage
import id.esseckers.pursuitofwind.data.model.outcomeOf
import id.esseckers.pursuitofwind.data.model.valueOrNull
import id.esseckers.pursuitofwind.data.repository.PreferencesRepository
import id.esseckers.pursuitofwind.feature.alerts.domain.entity.AlertsCheckResultEntity
import id.esseckers.pursuitofwind.feature.alerts.presentation.WindowAlertsCheck
import kotlinx.coroutines.flow.first
import org.koin.core.Koin

/**
 * One background check for new session windows, as the platform's scheduler runs it: in the language the rider picked
 * for the app, which a process started without a screen has not applied yet.
 *
 * @return false when the forecast could not be fetched, so the scheduler may try again before the next scheduled check.
 */
internal suspend fun checkForNewWindows(koin: Koin): Boolean {
    val language = outcomeOf { koin.get<PreferencesRepository>().language.first() }.valueOrNull() ?: AppLanguage.SYSTEM
    koin.get<AppLocale>().use(language.tag)
    return koin.get<WindowAlertsCheck>().run() == AlertsCheckResultEntity.DONE
}
