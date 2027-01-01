package vizzletf.movietorr.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date
import movietorr.core.GB
import movietorr.core.HiddenReason
import movietorr.core.Movie
import movietorr.core.Release
import movietorr.core.Voice
import vizzletf.movietorr.R

@Composable
fun Release.headline(): String {
    if (!isVideo) return torrent.title
    return listOfNotNull(
        seasons?.let { span ->
            if (span.first == span.last) stringResource(R.string.season, span.first)
            else stringResource(R.string.seasons, span.first, span.last)
        },
        resolution?.let { if (it == 480) "SD" else "${it}p" },
        source?.label,
        if (hdr) "HDR" else null,
        if (isSeries) null else voiceWords(),
    ).joinToString()
}

@Composable
fun Release.facts(): String {
    val count = episodeCount
    val total = episodesTotal
    return listOfNotNull(
        if (count != null && total != null) stringResource(R.string.episodes_of, count, total) else null,
        if (isSeries) voiceWords() else null,
        studios.take(3).joinToString().ifEmpty { null },
        torrent.sizeBytes?.let { sizeWords(it) },
        pluralStringResource(R.plurals.seeds, torrent.seeds, torrent.seeds),
        torrent.trackers.take(3).joinToString("/"),
    ).joinToString()
}

@Composable
private fun Release.voiceWords(): String? = voices.sorted().map { it.word() }.joinToString(" + ").ifEmpty { null }

@Composable
fun Voice.word(): String = stringResource(
    when (this) {
        Voice.DUB -> R.string.voice_dub
        Voice.MULTI -> R.string.voice_multi
        Voice.AUTHOR -> R.string.voice_author
        Voice.ORIGINAL -> R.string.voice_original
    },
)

@Composable
fun HiddenReason.word(): String = stringResource(
    when (this) {
        HiddenReason.CAM -> R.string.reason_cam
        HiddenReason.NO_SEEDS -> R.string.reason_seeds
        HiddenReason.VOICE -> R.string.reason_voice
        HiddenReason.SIZE -> R.string.reason_size
        HiddenReason.NOT_HDR -> R.string.reason_hdr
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
