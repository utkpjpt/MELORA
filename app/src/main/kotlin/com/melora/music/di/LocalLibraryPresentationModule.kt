package com.melora.music.di

import com.melora.music.ui.screens.library.LocalMusicViewModel
import com.melora.music.ui.screens.library.apple.AppleLibraryViewModel
import com.melora.music.ui.screens.library.apple.AppleLocalSongsViewModel
import com.melora.music.viewmodels.LocalHomeViewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val localLibraryPresentationModule = module {
    viewModelOf(::LocalMusicViewModel)
    viewModelOf(::LocalHomeViewModel)
    viewModelOf(::AppleLibraryViewModel)
    viewModelOf(::AppleLocalSongsViewModel)
}
