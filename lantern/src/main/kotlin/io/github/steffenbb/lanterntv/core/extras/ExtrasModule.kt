package io.github.steffenbb.lanterntv.core.extras

import org.koin.dsl.module

/** Wave 4 extras: recaps, the cast panel, the screensaver, Wrapped and the seasonal look's setting. */
val lanternExtrasModule = module {
    single { ExtrasRepository(get(), get(), get()) }
    single { ExtrasPreferences(get(), get()) }
}
