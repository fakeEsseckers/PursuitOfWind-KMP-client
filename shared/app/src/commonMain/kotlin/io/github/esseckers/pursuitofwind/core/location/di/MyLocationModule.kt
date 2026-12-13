package io.github.esseckers.pursuitofwind.core.location.di

import io.github.esseckers.pursuitofwind.core.location.LocationAskRepository
import io.github.esseckers.pursuitofwind.core.location.LocationAskRepositoryImpl
import io.github.esseckers.pursuitofwind.core.location.MyLocation
import org.koin.core.module.Module
import org.koin.dsl.module

/** "My location" on a map: the rules, over the platform's permission and the device's settings. */
internal val myLocationModule: Module =
    module {
        factory<LocationAskRepository> { LocationAskRepositoryImpl(get()) }
        factory { MyLocation(permission = get(), asks = get()) }
    }
