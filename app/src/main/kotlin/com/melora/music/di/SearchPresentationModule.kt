package com.melora.music.di

import com.melora.music.ui.screens.search.AppleSearchViewModel
import com.melora.music.ui.screens.search.suggestions.SuggestionsViewModel
import com.melora.music.viewmodels.MoodAndGenresViewModel
import com.melora.music.viewmodels.OnlineSearchViewModel
import com.melora.music.viewmodels.OnlineSearchSuggestionViewModel
import com.melora.music.viewmodels.ExploreViewModel
import com.melora.music.viewmodels.LocalSearchViewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val searchPresentationModule = module {
    viewModelOf(::AppleSearchViewModel)
    viewModelOf(::SuggestionsViewModel)
    viewModelOf(::MoodAndGenresViewModel)
    viewModelOf(::OnlineSearchViewModel)
    viewModelOf(::OnlineSearchSuggestionViewModel)
    viewModelOf(::ExploreViewModel)
    viewModelOf(::LocalSearchViewModel)
}
