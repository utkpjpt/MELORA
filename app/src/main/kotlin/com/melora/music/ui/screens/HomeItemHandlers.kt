/**
 * Melora Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.melora.music.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.navigation.NavController
import com.melora.music.constants.HideHomeFavoriteIconKey
import com.melora.music.db.entities.Album
import com.melora.music.db.entities.Artist
import com.melora.music.db.entities.LocalItem
import com.melora.music.db.entities.Playlist
import com.melora.music.db.entities.Song
import com.melora.music.models.MediaMetadata
import com.melora.music.models.toMediaMetadata
import com.melora.music.playback.PlayerConnection
import com.melora.music.playback.queues.YouTubeQueue
import com.melora.music.ui.component.AlbumGridItem
import com.melora.music.ui.component.ArtistGridItem
import com.melora.music.ui.component.MenuState
import com.melora.music.ui.component.SongGridItem
import com.melora.music.ui.menu.AlbumMenu
import com.melora.music.ui.menu.ArtistMenu
import com.melora.music.ui.menu.SongMenu
import com.melora.music.ui.utils.albumRoute
import com.melora.music.ui.utils.artistRoute
import com.melora.music.ui.utils.combinedBounceClick
import com.melora.music.utils.rememberPreference
import kotlinx.coroutines.CoroutineScope

internal class HomeItemHandlers(
    val onLocalItemClick: (LocalItem) -> Unit,
    val localGridItem: @Composable (LocalItem) -> Unit,
)

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun rememberHomeItemHandlers(
    navController: NavController,
    playerConnection: PlayerConnection,
    menuState: MenuState,
    haptic: HapticFeedback,
    scope: CoroutineScope,
    mediaMetadataState: State<MediaMetadata?>,
    isPlayingState: State<Boolean>,
): HomeItemHandlers {
    val (hideHomeFavoriteIcon) = rememberPreference(HideHomeFavoriteIconKey, false)

    // The tap behaviour of localGridItem below, reachable without rendering a tile —
    // the spotlight row draws its own card but wants the same navigation.
    val onLocalItemClick: (LocalItem) -> Unit = { localItem ->
        when (localItem) {
            is Song -> if (localItem.id == mediaMetadataState.value?.id) {
                playerConnection.togglePlayPause()
            } else {
                playerConnection.playQueue(YouTubeQueue.radio(localItem.toMediaMetadata()))
            }

            is Album -> navController.navigate(albumRoute(localItem.id, localItem.thumbnailUrl))
            is Artist -> navController.navigate(artistRoute(localItem.id, localItem.thumbnailUrl))
            // Matches localGridItem, which also renders no tap target for a playlist
            // here: this shelf is built from songs and albums only.
            is Playlist -> Unit
        }
    }

    val localGridItem: @Composable (LocalItem) -> Unit = {
        when (it) {
            is Song -> SongGridItem(
                song = it,
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedBounceClick(
                        onClick = {
                            if (it.id == mediaMetadataState.value?.id) {
                                playerConnection.togglePlayPause()
                            } else {
                                playerConnection.playQueue(
                                    YouTubeQueue.radio(it.toMediaMetadata()),
                                )
                            }
                        },
                        onLongClick = {
                            haptic.performHapticFeedback(
                                HapticFeedbackType.LongPress,
                            )
                            menuState.show {
                                SongMenu(
                                    originalSong = it,
                                    navController = navController,
                                    onDismiss = menuState::dismiss,
                                )
                            }
                        },
                    ),
                isActive = it.id == mediaMetadataState.value?.id,
                isPlaying = isPlayingState.value && it.id == mediaMetadataState.value?.id,
                showLikedIcon = !hideHomeFavoriteIcon,
                showDuration = false,
                // GridItem applies its own width after the outer modifier.
                fillMaxWidth = true,
            )

            is Album -> AlbumGridItem(
                album = it,
                isActive = it.id == mediaMetadataState.value?.album?.id,
                isPlaying = isPlayingState.value && it.id == mediaMetadataState.value?.album?.id,
                coroutineScope = scope,
                showLikedIcon = !hideHomeFavoriteIcon,
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedBounceClick(
                        onClick = {
                            navController.navigate(albumRoute(it.id, it.thumbnailUrl))
                        },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            menuState.show {
                                AlbumMenu(
                                    originalAlbum = it,
                                    navController = navController,
                                    onDismiss = menuState::dismiss
                                )
                            }
                        }
                    ),
                fillMaxWidth = true,
            )

            is Artist -> ArtistGridItem(
                artist = it,
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedBounceClick(
                        onClick = {
                            navController.navigate(artistRoute(it.id, it.thumbnailUrl))
                        },
                        onLongClick = {
                            haptic.performHapticFeedback(
                                HapticFeedbackType.LongPress,
                            )
                            menuState.show {
                                ArtistMenu(
                                    originalArtist = it,
                                    coroutineScope = scope,
                                    onDismiss = menuState::dismiss,
                                )
                            }
                        },
                    ),
                fillMaxWidth = true,
            )

            is Playlist -> {}
        }
    }
    return remember(navController, playerConnection, menuState, haptic, scope, hideHomeFavoriteIcon) {
        HomeItemHandlers(onLocalItemClick, localGridItem)
    }
}
