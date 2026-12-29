package id.esseckers.pursuitofwind.feature.spotmap.di

import id.esseckers.pursuitofwind.engine.model.SpotId
import id.esseckers.pursuitofwind.feature.spotmap.data.repository.SpotMapRepositoryImpl
import id.esseckers.pursuitofwind.feature.spotmap.domain.repository.SpotMapRepository
import id.esseckers.pursuitofwind.feature.spotmap.presentation.viewmodel.SpotMapViewModel
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/**
 * The map of spots: its repository over the shared data layer, and its ViewModel, which takes the spot to change and the
 * spot to show, if any, and whether the map is the last step of setting up.
 */
internal val spotMapModule: Module =
    module {
        factory<SpotMapRepository> { SpotMapRepositoryImpl(get(), get(), get()) }
        viewModel { (editing: SpotId?, showing: SpotId?, settingUp: Boolean) ->
            SpotMapViewModel(
                repository = get(),
                editing = editing,
                showing = showing,
                settingUp = settingUp,
                myLocation = get(),
                clipboard = get(),
            )
        }
    }
