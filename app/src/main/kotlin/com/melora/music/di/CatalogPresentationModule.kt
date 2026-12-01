package com.melora.music.di

import com.melora.music.viewmodels.AlbumViewModel
import com.melora.music.viewmodels.AiDjSetViewModel
import com.melora.music.viewmodels.ArtistAlbumsViewModel
import com.melora.music.viewmodels.ArtistViewModel
import com.melora.music.viewmodels.ArtistSongsViewModel
import com.melora.music.viewmodels.SongInsightViewModel
import com.melora.music.viewmodels.TopPlaylistViewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val catalogPresentationModule = module {
    viewModelOf(::AlbumViewModel)
    viewModelOf(::ArtistViewModel)
    viewModelOf(::ArtistSongsViewModel)
    viewModelOf(::ArtistAlbumsViewModel)
    viewModelOf(::TopPlaylistViewModel)
    viewModelOf(::AiDjSetViewModel)
    viewModelOf(::SongInsightViewModel)
}
