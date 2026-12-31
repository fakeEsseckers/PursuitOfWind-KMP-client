package id.esseckers.pursuitofwind.feature.windquestion.di

import id.esseckers.pursuitofwind.core.AppFeatures
import id.esseckers.pursuitofwind.feature.windquestion.data.repository.WindQuestionRepositoryImpl
import id.esseckers.pursuitofwind.feature.windquestion.domain.mapper.PlannedSessionMapper
import id.esseckers.pursuitofwind.feature.windquestion.domain.repository.WindQuestionRepository
import id.esseckers.pursuitofwind.feature.windquestion.presentation.viewmodel.WindQuestionViewModel
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import kotlin.time.Clock

/**
 * The question about the wind after a session. Its ViewModel outlives the screens, so the rider's time zone is read when
 * it is needed, not when the ViewModel is created.
 */
internal val windQuestionModule: Module =
    module {
        factory<WindQuestionRepository> {
            WindQuestionRepositoryImpl(
                profiles = get(),
                spots = get(),
                forecasts = get(),
                reports = get(),
                sessionMapper = {
                    PlannedSessionMapper(
                        now = get<Clock>().now(),
                        riderZone = get(),
                        askAfter = get<AppFeatures>().windQuestionAfter,
                    )
                },
            )
        }
        viewModel { WindQuestionViewModel(repository = get(), clock = get(), riderZone = { get() }) }
    }
