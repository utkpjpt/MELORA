package com.melora.music.di

import com.melora.music.viewmodels.AppleMusicImportViewModel
import com.melora.music.viewmodels.AutoPlaylistViewModel
import com.melora.music.viewmodels.PlaylistsViewModel
import com.melora.music.viewmodels.SpotifyImportViewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val playlistPresentationModule = module {
    viewModelOf(::PlaylistsViewModel)
    viewModelOf(::AutoPlaylistViewModel)
    viewModelOf(::SpotifyImportViewModel)
    viewModelOf(::AppleMusicImportViewModel)
}
