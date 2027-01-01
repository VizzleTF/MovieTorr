package vizzletf.movietorr.ui

import android.content.res.Resources
import android.text.format.DateUtils
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date
import movietorr.core.GB
import movietorr.core.HiddenReason
import movietorr.core.Movie
import movietorr.core.Release
import movietorr.core.TitleParser
import movietorr.core.Torrent
import movietorr.core.Voice
import movietorr.core.Watch
import movietorr.core.isWhole
import movietorr.core.lastEpisode
import vizzletf.movietorr.R

@Composable
fun Release.headline(): String = headline(LocalResources.current)

private fun Release.headline(resources: Resources): String {
    if (!isVideo) return torrent.title
    return listOfNotNull(
        seasons?.let { span ->
            if (span.first == span.last) resources.getString(R.string.season, span.first)
            else resources.getString(R.string.seasons, span.first, span.last)
        },
        resolution?.let { if (it == 480) "SD" else "${it}p" },
        source?.label,
        if (hdr) "HDR" else null,
        if (isSeries) null else voiceWords(resources),
    ).joinToString()
}

@Composable
fun Release.facts(): String {
    val count = episodeCount
    val total = episodesTotal
    return listOfNotNull(
        if (count != null && total != null) stringResource(R.string.episodes_of, count, total) else null,
        if (isSeries) voiceWords(LocalResources.current) else null,
        studios.take(3).joinToString().ifEmpty { null },
        torrent.sizeBytes?.let { sizeWords(it) },
        pluralStringResource(R.plurals.seeds, torrent.seeds, torrent.seeds),
        torrent.trackers.take(3).joinToString("/"),
    ).joinToString()
}

private fun Release.voiceWords(resources: Resources): String? =
    voices.sorted().joinToString(" + ") { resources.getString(it.text) }.ifEmpty { null }

val Voice.text: Int
    get() = when (this) {
        Voice.DUB -> R.string.voice_dub
        Voice.MULTI -> R.string.voice_multi
        Voice.AUTHOR -> R.string.voice_author
        Voice.ORIGINAL -> R.string.voice_original
    }

@Composable
fun Voice.word(): String = stringResource(text)

/** "Разделение, 3 сезон". */
fun Watch.name(resources: Resources): String =
    listOfNotNull(movie.name, season?.let { resources.getString(R.string.season, it) }).joinToString()

fun Watch.newsWords(resources: Resources): String {
    val release = TitleParser.parse(Torrent(emptyList(), news.orEmpty(), "", null, 0))
    return if (release.lastEpisode > 0 && !release.isWhole) {
        resources.getString(R.string.out_episode, release.lastEpisode)
    } else {
        resources.getString(R.string.out, release.headline(resources))
    }
}

@Composable
fun Watch.facts(): String = when {
    news != null -> newsWords(LocalResources.current)
    isSilent -> stringResource(R.string.wait_silent, dayWords(checkedAt))
    episode > 0 -> stringResource(R.string.wait_episode, episode, dayWords(checkedAt))
    else -> stringResource(R.string.wait_quiet, dayWords(checkedAt))
}

@Composable
fun HiddenReason.word(): String = stringResource(
    when (this) {
        HiddenReason.CAM -> R.string.reason_cam
        HiddenReason.NO_SEEDS -> R.string.reason_seeds
        HiddenReason.VOICE -> R.string.reason_voice
        HiddenReason.SIZE -> R.string.reason_size
        HiddenReason.NOT_HDR -> R.string.reason_hdr
        HiddenReason.RESOLUTION -> R.string.reason_resolution
    },
)

@Composable
fun Movie.facts(): String = listOfNotNull(
    original,
    if (isSeries) stringResource(R.string.series) else null,
    year?.toString(),
    minutes?.let {
        if (it < 60) stringResource(R.string.runtime_short, it) else stringResource(R.string.runtime, it / 60, it % 60)
    },
).joinToString()

@Composable
fun sizeWords(bytes: Long): String =
    if (bytes < GB) {
        stringResource(R.string.mb, (bytes / (1024 * 1024)).toInt())
    } else {
        val number = NumberFormat.getInstance().apply { maximumFractionDigits = 1 }.format(bytes.toDouble() / GB)
        stringResource(R.string.gb, number)
    }

fun dateWords(time: Long): String = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(time))

/** "сегодня", "вчера", "3 дня назад". */
private fun dayWords(time: Long): String =
    DateUtils.getRelativeTimeSpanString(time, System.currentTimeMillis(), DateUtils.DAY_IN_MILLIS).toString().lowercase()
