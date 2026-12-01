package com.melora.music.di

import com.melora.music.viewmodels.LyricsAppearanceViewModel
import com.melora.music.viewmodels.LyricsMenuViewModel
import com.melora.music.viewmodels.LyricsProviderViewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val lyricsPresentationModule = module {
    viewModelOf(::LyricsAppearanceViewModel)
    viewModelOf(::LyricsMenuViewModel)
    viewModelOf(::LyricsProviderViewModel)
}
