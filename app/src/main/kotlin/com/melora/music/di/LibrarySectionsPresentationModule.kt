package com.melora.music.di

import com.melora.music.viewmodels.LibraryAlbumsViewModel
import com.melora.music.viewmodels.LibraryArtistsViewModel
import com.melora.music.viewmodels.LibraryMixViewModel
import com.melora.music.viewmodels.LibraryPlaylistsViewModel
import com.melora.music.viewmodels.LibrarySongsViewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val librarySectionsPresentationModule = module {
    viewModelOf(::LibrarySongsViewModel)
    viewModelOf(::LibraryArtistsViewModel)
    viewModelOf(::LibraryAlbumsViewModel)
    viewModelOf(::LibraryPlaylistsViewModel)
    viewModelOf(::LibraryMixViewModel)
}
