package com.melora.music.di

import android.content.Context
import androidx.media3.database.DatabaseProvider
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import com.melora.music.constants.MaxSongCacheSizeKey
import com.melora.music.db.DatabaseDao
import com.melora.music.db.InternalDatabase
import com.melora.music.db.MusicDatabase
import com.melora.music.eq.EqualizerService
import com.melora.music.eq.data.EQProfileRepository
import com.melora.music.history.HistoryLocalDataSource
import com.melora.music.history.DataStoreListenHistorySettingsRepository
import com.melora.music.history.ListenHistoryRepository
import com.melora.music.history.ListenHistorySettingsRepository
import com.melora.music.history.RoomHistoryLocalDataSource
import com.melora.music.library.LocalPlaylistSongDataSource
import com.melora.music.library.MusicLibraryRemoteDataSource
import com.melora.music.library.MusicPlaylistRemoteDataSource
import com.music.innertube.InnertubeRepository
import com.music.innertube.YouTube
import com.music.innertube.library.InnertubeMusicLibraryDataSource
import com.music.innertube.library.InnertubeMusicPlaylistDataSource
import com.melora.music.library.DataStorePlaylistDisplayPreferencesRepository
import com.melora.music.library.DataStorePendingPlaylistDeletionRepository
import com.melora.music.library.PendingPlaylistDeletionRepository
import com.melora.music.library.PlaylistDisplayPreferencesRepository
import com.melora.music.library.PlaylistRepository
import com.melora.music.library.RoomPlaylistRepository
import com.melora.music.search.RoomSearchHistoryRepository
import com.melora.music.search.SearchHistoryRepository
import com.melora.music.search.DataStoreSearchHistorySettingsRepository
import com.melora.music.search.SearchHistorySettingsRepository
import com.melora.music.jam.JamManager
import com.melora.music.listentogether.ListenTogetherClient
import com.melora.music.listentogether.ListenTogetherManager
import com.melora.music.listentogether.ListenTogetherPlayerConnectionBridge
import com.melora.music.lyrics.LyricsHelper
import com.melora.music.lyrics.LyricsProviderRepository
import com.melora.music.playback.DownloadUtil
import com.melora.music.playback.MediaLibrarySessionCallback
import com.melora.music.playback.PlaybackServiceConnector
import com.melora.music.utils.NetworkConnectivityObserver
import com.melora.music.utils.SyncUtils
import com.melora.music.utils.dataStore
import com.melora.music.utils.get
import com.melora.music.widget.MeloraWidgetManager
import com.melora.storage.data.EncryptedNetworkServerStore
import com.melora.storage.data.NetworkMusicRepository
import com.melora.storage.domain.NetworkServerStore
import com.melora.music.ui.screens.wrapped.WrappedAudioService
import com.melora.music.ui.screens.wrapped.WrappedManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.android.ext.koin.androidContext
import org.koin.core.qualifier.named
import org.koin.dsl.module

val androidAppDependenciesModule = module {
    single<CoroutineScope> { CoroutineScope(SupervisorJob() + Dispatchers.Default) }
    single<MusicDatabase> { InternalDatabase.newInstance(androidContext()) }
    single<InternalDatabase> { get<MusicDatabase>().delegate }
    single<DatabaseDao> { get<InternalDatabase>().dao }
    // Must be the signed-in global client; a new instance has no session.
    single<InnertubeRepository> { YouTube }
    single<MusicLibraryRemoteDataSource> { InnertubeMusicLibraryDataSource(get()) }
    single<MusicPlaylistRemoteDataSource> { InnertubeMusicPlaylistDataSource(get()) }
    single<DatabaseProvider> { StandaloneDatabaseProvider(androidContext()) }
    single<SimpleCache>(named("playerCache")) {
        val context: Context = androidContext()
        val cacheSize = context.dataStore[MaxSongCacheSizeKey] ?: 1024
        val dir = context.filesDir.resolve("exoplayer").apply {
            mkdirs()
            java.io.File(this, ".nomedia").apply { if (!exists()) runCatching { createNewFile() } }
        }
        SimpleCache(
            dir,
            if (cacheSize == -1) NoOpCacheEvictor() else LeastRecentlyUsedCacheEvictor(cacheSize * 1024 * 1024L),
            get(),
        )
    }
    single<SimpleCache>(named("downloadCache")) {
        val context: Context = androidContext()
        val dir = context.filesDir.resolve("download").apply {
            mkdirs()
            java.io.File(this, ".nomedia").apply { if (!exists()) runCatching { createNewFile() } }
        }
        SimpleCache(dir, NoOpCacheEvictor(), get())
    }
    single<NetworkServerStore> { EncryptedNetworkServerStore(androidContext()) }
    single { NetworkMusicRepository(get()) }
    single { NetworkConnectivityObserver(androidContext()) }
    single { RoomHistoryLocalDataSource(get()) }
    single<HistoryLocalDataSource> { get<RoomHistoryLocalDataSource>() }
    single<ListenHistoryRepository> { get<RoomHistoryLocalDataSource>() }
    single<ListenHistorySettingsRepository> {
        DataStoreListenHistorySettingsRepository(androidContext())
    }
    single<RoomPlaylistRepository> { RoomPlaylistRepository(get()) }
    single<PlaylistRepository> { get<RoomPlaylistRepository>() }
    single<LocalPlaylistSongDataSource> { get<RoomPlaylistRepository>() }
    single<PlaylistDisplayPreferencesRepository> {
        DataStorePlaylistDisplayPreferencesRepository(androidContext())
    }
    single<PendingPlaylistDeletionRepository> {
        DataStorePendingPlaylistDeletionRepository(androidContext())
    }
    single<SearchHistoryRepository> { RoomSearchHistoryRepository(get()) }
    single<SearchHistorySettingsRepository> {
        DataStoreSearchHistorySettingsRepository(androidContext())
    }
    single { ListenTogetherPlayerConnectionBridge() }
    single { ListenTogetherClient(androidContext()) }
    single { ListenTogetherManager(get(), androidContext(), get()) }
    single { JamManager(androidContext(), get(), ValueProvider { getKoin().get() }) }
    single { LyricsProviderRepository(androidContext()) }
    single { LyricsHelper(androidContext(), get(), get()) }
    single { SyncUtils(androidContext(), get(), get(), get()) }
    single { EqualizerService() }
    single { EQProfileRepository(androidContext()) }
    single { WrappedManager(get(), androidContext()) }
    single { WrappedAudioService(androidContext()) }
    single {
        DownloadUtil(
            context = androidContext(),
            database = get(),
            databaseProvider = get(),
            downloadCache = get(named("downloadCache")),
            playerCache = get(named("playerCache")),
            lyricsHelper = get(),
        )
    }
    single { MediaLibrarySessionCallback(androidContext(), get(), get()) }
    single { MeloraWidgetManager(androidContext(), get()) }
    factory { PlaybackServiceConnector(ValueProvider { getKoin().get() }, get()) }
}
