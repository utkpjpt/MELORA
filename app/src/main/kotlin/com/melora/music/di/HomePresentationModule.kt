package com.melora.music.di

import com.melora.music.viewmodels.NewReleaseViewModel
import com.melora.music.viewmodels.HomeViewModel
import com.melora.music.history.ListenHistoryRepository
import com.melora.music.history.ListenHistorySettingsRepository
import com.melora.music.utils.SyncUtils
import com.melora.music.ui.screens.wrapped.WrappedAudioService
import com.melora.music.ui.screens.wrapped.WrappedManager
import org.koin.androidx.viewmodel.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val homePresentationModule = module {
    viewModelOf(::NewReleaseViewModel)
    viewModel {
        val koin = getKoin()
        HomeViewModel(
            context = get(),
            database = get(),
            listenHistoryRepository = ValueProvider { koin.get<ListenHistoryRepository>() },
            listenHistorySettingsRepository = ValueProvider { koin.get<ListenHistorySettingsRepository>() },
            syncUtils = ValueProvider { koin.get<SyncUtils>() },
            wrappedManager = get<WrappedManager>(),
            wrappedAudioService = get<WrappedAudioService>(),
        )
    }
}
