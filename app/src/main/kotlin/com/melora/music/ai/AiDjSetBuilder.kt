/**
 * Melora Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.melora.music.ai

import android.content.Context
import androidx.media3.common.MediaItem
import com.music.innertube.SearchFilter
import com.music.innertube.YouTube
import com.music.innertube.models.SongItem
import com.music.innertube.models.WatchEndpoint
import com.melora.music.db.MusicDatabase
import com.melora.music.db.entities.PlaylistEntity
import com.melora.music.db.entities.PlaylistSongMap
import com.melora.music.db.entities.Song
import com.melora.music.db.entities.SongAnalysisEntity
import com.melora.music.db.entities.SongEntity
import com.melora.music.extensions.toMediaItem
import com.melora.music.playback.audio.DjSetOrderer
import com.melora.music.playback.dj.BeatGrid
import com.melora.music.playback.dj.MusicalKey
import com.melora.music.utils.dataStore
import com.melora.music.utils.get
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDateTime
import java.util.concurrent.atomic.AtomicInteger

/** Maximum number of local songs included as AI candidates. */
private const val MAX_LIBRARY_CANDIDATES = 150

/** An AI-selected song and its position in a concert set. */
private data class ChosenSong(val title: String, val artist: String, val role: String)

/** Playback order for roles in a concert set. */
private val CONCERT_ROLES = listOf("opener", "rising", "peak", "closer")

data class AiDjSetResult(
    val playlistName: String,
    val orderedTitles: List<String>,
    val unmatchedTitles: List<String>,
    /** Description of how this set was generated. */
    val method: String,
    /** Song ids in playback order. */
    val orderedIds: List<String>,
    /** Resolved YouTube songs, keyed by id; excludes the local seed song. */
    val songsById: Map<String, SongItem>,
    /** Local or downloaded library songs selected by fallback/matching, keyed by id. */
    val localSongsById: Map<String, Song> = emptyMap(),
    /** Local library song used as the seed, if any. */
    val seedSong: Song?,
)

/**
 * Builds a set from a prompt or seed song. Prompted and concert sets use AI;
 * a seed-only set uses related songs. Concert mode preserves the AI's role
 * order, while other sets use [DjSetOrderer]. Saving is a separate operation.
 */
object AiDjSetBuilder {

    /** Assumed track length, used to estimate how many songs meet a duration target. */
    private const val ASSUMED_AVERAGE_SONG_SECONDS = 210

    /** Builds a set from a prompt, seed song, or both. Without a prompt, non-concert mode uses related songs directly. */
    suspend fun buildSet(
        context: Context,
        database: MusicDatabase,
        prompt: String?,
        seedSongId: String?,
        songCount: Int,
        /** Target set duration in seconds. When set, this determines the song count. */
        targetDurationSeconds: Long? = null,
        /** Keep the AI's role order for a concert set. */
        concertMode: Boolean = false,
        onLog: suspend (String) -> Unit,
    ): AiDjSetResult? = withContext(Dispatchers.IO) {
        val effectiveSongCount = targetDurationSeconds
            ?.let { (it / ASSUMED_AVERAGE_SONG_SECONDS).toInt().coerceAtLeast(1) }
            ?: songCount
        val trimmedPrompt = prompt?.trim().orEmpty()
        val librarySongs = database.allSearchableSongs().first()
        if (trimmedPrompt.isEmpty() && seedSongId.isNullOrBlank()) {
            onLog("Need a vibe or a song to start from.")
            return@withContext null
        }

        onLog(
            "Gathering candidates... (prompt=${if (trimmedPrompt.isEmpty()) "none" else "\"$trimmedPrompt\""}, " +
                "seed=${seedSongId ?: "none"})"
        )
        // The seed is already local; fetch it directly instead of relying on related results.
        val seedSong = if (!seedSongId.isNullOrBlank()) database.song(seedSongId).first() else null
        val related = findSeedRelatedSongs(seedSongId, seedSong, onLog)

        // Concert mode uses the seed artist as its theme when the prompt is blank.
        val conceptLabel = trimmedPrompt.ifBlank {
            seedSong?.artists?.firstOrNull()?.name ?: seedSong?.song?.title.orEmpty()
        }
        val useAi = trimmedPrompt.isNotEmpty() || (concertMode && conceptLabel.isNotBlank())

        // Always search YouTube with normalized general prompt queries so any free-form prompt
        // yields strong candidates even when AI is unconfigured or returns partial output.
        if (conceptLabel.isNotBlank()) {
            gatherPromptCandidates(
                conceptLabel = conceptLabel,
                seedSongId = seedSongId,
                target = related,
                minDesired = effectiveSongCount.coerceAtLeast(12),
            )
        }

        val chosenSongs = mutableListOf<ChosenSong>()
        var usedAi = false

        if (useAi) {
            val hasApiKey = context.dataStore.get(com.melora.music.constants.OpenRouterApiKey, "").isNotBlank()
            if (hasApiKey) {
                onLog(
                    if (concertMode) "Asking AI to design a concert set for \"$conceptLabel\"..."
                    else "Asking AI to pick songs for \"$conceptLabel\"..."
                )
                val poolJson = buildCandidatePool(related.values, librarySongs.take(MAX_LIBRARY_CANDIDATES))
                val systemPrompt = buildAiPrompt(conceptLabel, poolJson, effectiveSongCount, concertMode)
                val response = AiChatClient.complete(context, systemPrompt, conceptLabel, onLog)
                chosenSongs += parseAiResponse(response, onLog)
                usedAi = chosenSongs.isNotEmpty()
                if (usedAi) {
                    onLog("AI picked: " + chosenSongs.joinToString { "${it.title} — ${it.artist} [${it.role}]" })
                }
            } else {
                onLog("Building playlist directly from \"$conceptLabel\" matches & library...")
            }
        }

        val resolved = LinkedHashMap<String, SongItem>()
        val localSelected = LinkedHashMap<String, Song>()
        val roleById = mutableMapOf<String, String>()
        val unmatched = mutableListOf<String>()

        if (usedAi && chosenSongs.isNotEmpty()) {
            onLog("Resolving ${chosenSongs.size} songs...")
            val results = resolveChosenSongs(chosenSongs, related.values, onLog)
            results.forEach { (chosen, item) ->
                if (item != null) {
                    resolved[item.id] = item
                    roleById[item.id] = chosen.role
                } else {
                    val localHit = findBestLocalSongMatch(chosen, librarySongs, seedSongId, localSelected.keys)
                    if (localHit != null) {
                        localSelected[localHit.id] = localHit
                        roleById[localHit.id] = chosen.role
                    } else {
                        unmatched += chosen.title
                    }
                }
            }
        }

        // Fill missing slots from prompt search / related songs so no valid prompt returns empty.
        addRelatedSongs(
            target = resolved,
            relatedSongs = related.values.filter { it.id !in resolved },
            targetDurationSeconds = targetDurationSeconds,
            songCount = effectiveSongCount,
        )

        // If still under target (e.g. offline mode or narrow search), fill from ranked library songs.
        if (resolved.size + localSelected.size < effectiveSongCount) {
            val rankedLocal = rankLibrarySongsForPrompt(
                librarySongs = librarySongs,
                prompt = conceptLabel,
                excludeIds = buildSet {
                    seedSongId?.let(::add)
                    addAll(resolved.keys)
                    addAll(localSelected.keys)
                },
            )
            val remaining = (effectiveSongCount - resolved.size - localSelected.size).coerceAtLeast(0)
            rankedLocal.take(remaining).forEach { song ->
                localSelected[song.id] = song
            }
        }

        if (resolved.isEmpty() && localSelected.isEmpty() && seedSong == null) {
            onLog("No playable songs found for \"$conceptLabel\". Connect to the internet or add songs to your library.")
            return@withContext null
        }

        val method = when {
            concertMode && usedAi -> "AI-designed concert set for \"$conceptLabel\" (opener, rising, peak, closer)"
            usedAi && trimmedPrompt.isNotEmpty() -> "AI-curated from \"$conceptLabel\""
            trimmedPrompt.isNotEmpty() && resolved.isEmpty() -> "Matched from your offline library for \"$conceptLabel\""
            trimmedPrompt.isNotEmpty() -> "Matched from \"$conceptLabel\""
            seedSong != null -> "Related songs for \"${seedSong.song.title}\", no AI involved"
            else -> "Related songs, no AI involved"
        }

        onLog("Ordering for the mix...")
        val allIds = buildList {
            addAll(resolved.keys)
            addAll(localSelected.keys)
        }
        val orderedIds = orderSongs(
            database = database,
            songIds = allIds,
            roleById = roleById,
            concertMode = concertMode,
            seedSongId = seedSongId,
        )
        val seedTitle = seedSong?.song?.title

        val name = playlistName(
            concertMode = concertMode,
            conceptLabel = conceptLabel,
            prompt = trimmedPrompt,
            seedTitle = seedTitle,
        )

        onLog("Done! Built \"$name\" with ${orderedIds.size} songs.")
        AiDjSetResult(
            playlistName = name,
            orderedTitles = orderedIds.map { id ->
                resolved[id]?.title ?: localSelected[id]?.song?.title ?: seedTitle.takeIf { id == seedSongId } ?: id
            },
            unmatchedTitles = unmatched,
            method = method,
            orderedIds = orderedIds,
            songsById = resolved,
            localSongsById = localSelected,
            seedSong = seedSong,
        )
    }

    private fun addRelatedSongs(
        target: MutableMap<String, SongItem>,
        relatedSongs: Collection<SongItem>,
        targetDurationSeconds: Long?,
        songCount: Int,
    ) {
        if (targetDurationSeconds == null) {
            for (song in relatedSongs) {
                if (target.size >= songCount) break
                target.putIfAbsent(song.id, song)
            }
            return
        }

        var totalSeconds = target.values.sumOf { (it.duration ?: ASSUMED_AVERAGE_SONG_SECONDS).toLong() }
        for (song in relatedSongs) {
            if (totalSeconds >= targetDurationSeconds) break
            if (target.putIfAbsent(song.id, song) == null) {
                totalSeconds += song.duration ?: ASSUMED_AVERAGE_SONG_SECONDS
            }
        }
    }

    private suspend fun gatherPromptCandidates(
        conceptLabel: String,
        seedSongId: String?,
        target: LinkedHashMap<String, SongItem>,
        minDesired: Int,
    ) {
        for (query in buildPromptSearchQueries(conceptLabel)) {
            if (target.size >= minDesired) break
            val found = runCatching {
                YouTube.search(query, SearchFilter.FILTER_SONG).getOrNull()
                    ?.items?.filterIsInstance<SongItem>()
                    .orEmpty()
            }.getOrDefault(emptyList())
            found.forEach { item ->
                if (item.id != seedSongId) target.putIfAbsent(item.id, item)
            }
        }
    }

    internal fun buildPromptSearchQueries(rawPrompt: String): List<String> {
        val cleaned = rawPrompt.trim().replace(Regex("\\s+"), " ")
        if (cleaned.isEmpty()) return emptyList()
        val stripped = cleaned
            .replace(
                Regex("(?i)\\b(make me a|create a|generate a|build me|play some|give me|songs for|music for|playlist for|playlist of|mix of|songs|music|playlist|vibe|vibes|mood|set)\\b"),
                " ",
            )
            .replace(Regex("[^\\p{L}\\p{N}\\s'-]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        val queries = LinkedHashSet<String>()
        queries += cleaned
        if (stripped.length >= 2 && !stripped.equals(cleaned, ignoreCase = true)) {
            queries += stripped
        }
        val base = stripped.ifBlank { cleaned }
        if (!base.contains("songs", ignoreCase = true) && !base.contains("music", ignoreCase = true)) {
            queries += "$base songs"
        }
        val words = base.split(' ').filter { it.length >= 3 }
        if (words.size > 3) {
            queries += words.take(3).joinToString(" ")
        }
        return queries.toList()
    }

    private fun findBestLocalSongMatch(
        chosen: ChosenSong,
        librarySongs: List<Song>,
        seedSongId: String?,
        alreadyChosen: Set<String>,
    ): Song? {
        val title = chosen.title.trim()
        if (title.isBlank()) return null
        val artist = chosen.artist.trim()
        return librarySongs.firstOrNull { song ->
            song.id != seedSongId &&
                song.id !in alreadyChosen &&
                song.song.title.contains(title, ignoreCase = true) &&
                (artist.isBlank() || song.artists.any { it.name.contains(artist, ignoreCase = true) })
        } ?: librarySongs.firstOrNull { song ->
            song.id != seedSongId &&
                song.id !in alreadyChosen &&
                song.song.title.equals(title, ignoreCase = true)
        }
    }

    private fun rankLibrarySongsForPrompt(
        librarySongs: List<Song>,
        prompt: String,
        excludeIds: Set<String>,
    ): List<Song> {
        val tokens = prompt.lowercase()
            .split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.length >= 2 }
            .distinct()
        val eligible = librarySongs.filter { it.id !in excludeIds }
        if (tokens.isEmpty()) return eligible.sortedByDescending { it.song.isDownloaded || it.song.isLocal }
        return eligible.sortedWith(
            compareByDescending<Song> { song ->
                val haystack = buildString {
                    append(song.song.title.lowercase()).append(' ')
                    append(song.artists.joinToString(" ") { it.name.lowercase() }).append(' ')
                    append(song.album?.title?.lowercase().orEmpty())
                }
                tokens.count { token -> haystack.contains(token) }
            }.thenByDescending { it.song.isDownloaded || it.song.isLocal }
                .thenByDescending { it.song.totalPlayTime }
        )
    }

    private fun playlistName(
        concertMode: Boolean,
        conceptLabel: String,
        prompt: String,
        seedTitle: String?,
    ): String = when {
        concertMode -> "Concert: $conceptLabel"
        prompt.isNotEmpty() && seedTitle != null -> "AI DJ Mix: $seedTitle + $prompt"
        prompt.isNotEmpty() -> "AI DJ Mix: $prompt"
        seedTitle != null -> "AI DJ Mix: $seedTitle"
        else -> "AI DJ Mix"
    }.take(100)

    private suspend fun orderSongs(
        database: MusicDatabase,
        songIds: Collection<String>,
        roleById: Map<String, String>,
        concertMode: Boolean,
        seedSongId: String?,
    ): List<String> {
        val ids = songIds.toMutableList()
        if (seedSongId != null) {
            ids.remove(seedSongId)
            ids.add(0, seedSongId)
        }

        if (concertMode && roleById.isNotEmpty()) {
            return orderConcertSongs(ids, roleById, seedSongId)
        }

        val analysisRows = database.songAnalyses(ids, SongAnalysisEntity.CURRENT_ANALYSIS_VERSION)
        val analysisById = analysisRows.associate { row ->
            row.id to (
                BeatGrid(row.bpm, row.anchorBeatMs, row.bpmConfidence) to
                    MusicalKey(row.keyIndex, row.keyIsMinor, row.keyConfidence)
                )
        }
        return DjSetOrderer.order(ids, analysisById)
    }

    /** Keeps the AI's concert arc and appends songs with unrecognized or missing roles. */
    internal fun orderConcertSongs(
        ids: List<String>,
        roleById: Map<String, String>,
        seedSongId: String?,
    ): List<String> {
        // BPM and key ordering would break the concert arc chosen by the AI.
        val ordered = listOfNotNull(seedSongId) + CONCERT_ROLES.flatMap { role ->
            ids.filter { it != seedSongId && roleById[it] == role }
        }
        val orderedSet = ordered.toHashSet()
        return ordered + ids.filterNot(orderedSet::contains)
    }

    private suspend fun resolveChosenSongs(
        chosenSongs: List<ChosenSong>,
        relatedSongs: Collection<SongItem>,
        onLog: suspend (String) -> Unit,
    ): List<Pair<ChosenSong, SongItem?>> = coroutineScope {
        val semaphore = Semaphore(4)
        val completedCount = AtomicInteger(0)

        // awaitAll preserves the AI's order even when searches finish out of order.
        chosenSongs.map { chosen ->
            async {
                semaphore.withPermit {
                    val relatedMatch = relatedSongs.firstOrNull {
                        it.title.equals(chosen.title, ignoreCase = true)
                    }
                    val song = relatedMatch ?: run {
                        val query = if (chosen.artist.isBlank()) {
                            chosen.title
                        } else {
                            "${chosen.title} ${chosen.artist}"
                        }
                        runCatching {
                            YouTube.search(query, SearchFilter.FILTER_SONG).getOrNull()
                                ?.items?.filterIsInstance<SongItem>()?.firstOrNull()
                                ?: if (chosen.artist.isNotBlank()) {
                                    YouTube.search(chosen.title, SearchFilter.FILTER_SONG).getOrNull()
                                        ?.items?.filterIsInstance<SongItem>()?.firstOrNull()
                                } else {
                                    null
                                }
                        }.getOrNull()
                    }

                    val completed = completedCount.incrementAndGet()
                    onLog("Resolving [$completed/${chosenSongs.size}]: ${chosen.title}")
                    chosen to song
                }
            }
        }.awaitAll()
    }

    private suspend fun findSeedRelatedSongs(
        seedSongId: String?,
        seedSong: Song?,
        onLog: suspend (String) -> Unit,
    ): LinkedHashMap<String, SongItem> {
        val related = LinkedHashMap<String, SongItem>()
        if (seedSongId.isNullOrBlank()) return related

        val endpoint = YouTube.next(WatchEndpoint(videoId = seedSongId))
            .getOrNull()
            ?.relatedEndpoint
        if (endpoint != null) {
            val page = YouTube.related(endpoint)
            page.onFailure { onLog("Related songs request failed: ${it.message}") }
            page.getOrNull()?.songs?.forEach { song ->
                if (song.id != seedSongId) related[song.id] = song
            }
        }

        if (related.isEmpty()) {
            // If there are no related results, search for more songs by the seed artist.
            val artist = seedSong?.artists?.firstOrNull()?.name
            if (!artist.isNullOrBlank()) {
                onLog("No related songs for the seed — searching more by $artist instead.")
                YouTube.search(artist, SearchFilter.FILTER_SONG).getOrNull()
                    ?.items?.filterIsInstance<SongItem>()
                    ?.forEach { song ->
                        if (song.id != seedSongId) related[song.id] = song
                    }
            }
        }

        onLog("Found ${related.size} candidates from the seed.")
        return related
    }

    private fun buildAiPrompt(
        conceptLabel: String,
        poolJson: String,
        songCount: Int,
        concertMode: Boolean,
    ): String = if (concertMode) {
                """
                    You are a knowledgeable concert-setlist designer with real,
                    accurate knowledge of "$conceptLabel"'s discography and how
                    their live shows are actually structured. Research this
                    from what you genuinely know — don't guess or pad with
                    generic genre filler.

                    Rules:
                    - Prefer this artist's own real songs (or, if this is a
                      genre/vibe rather than one artist, songs that genuinely
                      fit it) — not merely similar artists or a loose radio mix.
                    - Where it's true to how this artist/genre actually performs
                      live, you may include a well-known remix, mashup, or VIP
                      edit instead of the plain studio version — use judgement,
                      don't force it if their real sets are mostly album cuts.
                    - Include a known walk-on/intro moment if this artist
                      genuinely opens their real shows with one.
                    - The candidates below are a hint, not a limit — use your
                      own knowledge of real songs first, and only fall back to
                      this list if you don't know better ones:
                    $poolJson

                    Design the full running order as an actual concert arc,
                    structured into these parts, in this order:
                    - opener: 1 song that eases the crowd in, or a known live intro
                    - rising: a few songs building energy
                    - peak: the biggest hits, highest energy — most of the set
                    - closer: 1-2 songs that wind the set down, or a known encore/finale

                    List the songs in the exact sequence they should play — the
                    order you output IS the running order used directly, with no
                    reordering afterward, so put real thought into what follows
                    what for a natural energy/tempo flow, not just genre match.

                    Pick exactly $songCount songs total across all four parts.
                    Output ONLY a JSON array of objects, in that exact sequence:
                    [{"title": "...", "artist": "...", "role": "opener|rising|peak|closer"}].
                    Do NOT include markdown formatting, explanations, or any other text.
                """.trimIndent()
            } else {
                """
                    You are a DJ curating a set for the user. They describe a vibe or mood.
                    Candidate songs, prefer these when they fit (title/artist pairs):
                    $poolJson

                    Pick exactly $songCount songs that best match the requested vibe. You may
                    suggest a well-known song not in the candidate list if nothing there fits.
                    Output ONLY a JSON array of objects: [{"title": "...", "artist": "..."}].
                    Do NOT include markdown formatting, explanations, or any other text.
                """.trimIndent()
            }

    private fun buildCandidatePool(relatedSongs: Collection<SongItem>, librarySongs: List<Song>): String =
        JSONArray().apply {
            relatedSongs.forEach { song ->
                put(JSONObject().apply {
                    put("title", song.title)
                    put("artist", song.artists.joinToString { it.name })
                })
            }
            librarySongs.forEach { song ->
                put(JSONObject().apply {
                    put("title", song.song.title)
                    put("artist", song.artists.firstOrNull()?.name.orEmpty())
                })
            }
        }.toString()

    private suspend fun parseAiResponse(
        response: String?,
        onLog: suspend (String) -> Unit,
    ): List<ChosenSong> {
        val chosenSongs = mutableListOf<ChosenSong>()
        if (response.isNullOrBlank()) return chosenSongs

        val arrayCandidate = runCatching {
            val trimmed = AiRequests.jsonPart(response, '[')
            if (trimmed.trimStart().startsWith("[")) {
                JSONArray(trimmed)
            } else {
                val obj = JSONObject(AiRequests.jsonPart(response, '{'))
                listOf("songs", "tracks", "playlist", "set", "items")
                    .firstNotNullOfOrNull { obj.optJSONArray(it) }
            }
        }.getOrNull()

        if (arrayCandidate != null) {
            for (index in 0 until arrayCandidate.length()) {
                val song = arrayCandidate.optJSONObject(index) ?: continue
                val title = song.optString("title").ifBlank { song.optString("name") }
                if (title.isBlank()) continue
                val artist = song.optString("artist").ifBlank { song.optString("artists") }
                val role = song.optString("role").lowercase().takeIf { it in CONCERT_ROLES } ?: "peak"
                chosenSongs += ChosenSong(title, artist, role)
            }
        }

        if (chosenSongs.isEmpty()) {
            // Fall back to plain numbered/bulleted lists when a model answers in prose.
            response.lineSequence()
                .map { it.trim().replace(Regex("^[-*•\\d.)\\s]+"), "").trim() }
                .filter { it.length >= 3 && !it.startsWith("{") && !it.startsWith("`") }
                .forEach { line ->
                    val sep = listOf(" — ", " – ", " - ", " by ").firstOrNull { line.contains(it, ignoreCase = true) }
                    if (sep != null) {
                        val parts = line.split(sep, limit = 2, ignoreCase = true)
                        val t = parts[0].trim().trim('"', '\'')
                        val a = parts.getOrNull(1).orEmpty().trim().trim('"', '\'')
                        if (t.isNotBlank()) chosenSongs += ChosenSong(t, a, "peak")
                    }
                }
        }

        if (chosenSongs.isEmpty()) {
            onLog("Using prompt search & library matching for your mix.")
        }
        return chosenSongs
    }

    /** Saves a generated set as a playlist in the library. */

    suspend fun savePlaylist(database: MusicDatabase, result: AiDjSetResult): String = withContext(Dispatchers.IO) {
        val playlistId = PlaylistEntity.generatePlaylistId()
        database.insert(
            PlaylistEntity(
                id = playlistId,
                name = result.playlistName,
                bookmarkedAt = LocalDateTime.now(),
                lastUpdateTime = LocalDateTime.now(),
                thumbnailUrl = result.seedSong?.song?.thumbnailUrl
                    ?: result.songsById.values.firstOrNull()?.thumbnail
                    ?: result.localSongsById.values.firstOrNull()?.song?.thumbnailUrl,
                isEditable = true,
            )
        )
        result.orderedIds.forEachIndexed { index, id ->
            // Local/seed songs are already in the database; only insert playlist mapping for them.
            result.songsById[id]?.let { item ->
                database.upsert(
                    SongEntity(
                        id = item.id,
                        title = item.title,
                        duration = item.duration ?: 0,
                        thumbnailUrl = item.thumbnail,
                    )
                )
            }
            database.insert(PlaylistSongMap(playlistId = playlistId, songId = id, position = index))
        }
        playlistId
    }
}

/** Converts the ordered set, including its local seed and matched library tracks, into playable queue items. */

fun AiDjSetResult.toMediaItems(): List<MediaItem> = orderedIds.mapNotNull { id ->
    songsById[id]?.toMediaItem()
        ?: localSongsById[id]?.toMediaItem()
        ?: seedSong?.takeIf { it.song.id == id }?.toMediaItem()
}
