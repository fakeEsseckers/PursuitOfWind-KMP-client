package id.esseckers.pursuitofwind.feature.spots.di

import id.esseckers.pursuitofwind.feature.spots.data.repository.SpotsRepositoryImpl
import id.esseckers.pursuitofwind.feature.spots.domain.repository.SpotsRepository
import id.esseckers.pursuitofwind.feature.spots.presentation.viewmodel.SpotsViewModel
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/**
 * The Spots tab: its repository over the shared data layer, and its ViewModel. One repository for the app, as it keeps
 * the order of the rider's writes.
 */
internal val spotsModule: Module =
    module {
        single<SpotsRepository> { SpotsRepositoryImpl(shared = get(), profiles = get(), cachedForecasts = get(), alerts = get()) }
        viewModel { SpotsViewModel(repository = get(), clock = get()) }
    }
