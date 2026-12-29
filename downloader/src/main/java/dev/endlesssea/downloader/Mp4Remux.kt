package dev.endlesssea.downloader

import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.nio.ByteBuffer

/**
 * Remuxage MP4 + M4A en un seul fichier (copie d'échantillons, aucun
 * ré-encodage). §tranche15 : une piste audio séparée DASH/HLS fMP4
 * n'est plus seulement un sidecar que le lecteur ne sait pas joindre —
 * quand le conteneur s'y prête, l'épisode final contient l'audio.
 * En cas d'échec, l'appelant conserve le sidecar enregistré.
 */
object Mp4Remux {

    /** Vrai si [video] et [audio] peuvent être remuxés ensemble. */
    fun canRemux(video: File, audio: File): Boolean = canRemux(video, listOf(audio))

    /** Vrai si toutes les pistes audio peuvent être ajoutées au conteneur vidéo. */
    fun canRemux(video: File, audios: List<File>): Boolean {
        val videoExt = video.extension.lowercase()
        return audios.isNotEmpty() &&
            videoExt in setOf("mp4", "m4v", "mov") &&
            audios.all { it.extension.lowercase() in setOf("m4a", "mp4") }
    }

    /**
     * Écrit [output] = pistes de [video] + première piste audio de
     * [audio]. Renvoie false sans laisser de fichier partiel si les
     * formats ne s'y prêtent pas.
     */
    fun remux(video: File, audio: File, output: File): Boolean =
        remux(video, listOf(audio), output)

    /**
     * Écrit [output] avec la vidéo et toutes les pistes de [audios]. Chaque
     * fichier audio contribue sa première piste audio ; les métadonnées de
     * langue du MediaFormat sont conservées par MediaMuxer.
     */
    fun remux(video: File, audios: List<File>, output: File): Boolean {
        if (!canRemux(video, audios) || !video.isFile || audios.any { !it.isFile }) return false
        val videoExtractor = MediaExtractor()
        val audioExtractors = audios.map { MediaExtractor() }
        var muxer: MediaMuxer? = null
        return try {
            videoExtractor.setDataSource(video.absolutePath)
            audioExtractors.zip(audios).forEach { (extractor, file) ->
                extractor.setDataSource(file.absolutePath)
            }
            val audioTracks = audioExtractors.map { extractor ->
                (0 until extractor.trackCount).firstOrNull { index ->
                    extractor.getTrackFormat(index)
                        .getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
                } ?: return false
            }
            val hasAudio = (0 until videoExtractor.trackCount).any { index ->
                videoExtractor.getTrackFormat(index)
                    .getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            }
            if (hasAudio) return false
            output.parentFile?.mkdirs()
            if (output.exists()) output.delete()
            muxer = MediaMuxer(output.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val trackMap = mutableListOf<Pair<MediaExtractor, Int>>()
            for (index in 0 until videoExtractor.trackCount) {
                val format = videoExtractor.getTrackFormat(index)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (!mime.startsWith("video/")) continue
                videoExtractor.selectTrack(index)
                trackMap += videoExtractor to muxer.addTrack(format)
            }
            if (trackMap.isEmpty()) return false
            audioExtractors.zip(audioTracks).forEach { (extractor, track) ->
                extractor.selectTrack(track)
                trackMap += extractor to muxer.addTrack(extractor.getTrackFormat(track))
            }
            muxer.start()
            val buffer = ByteBuffer.allocate(1024 * 1024)
            val info = android.media.MediaCodec.BufferInfo()
            val pending = trackMap.map { (extractor, muxerTrack) ->
                Triple(extractor, muxerTrack, extractor.sampleTime)
            }.toMutableList()
            while (pending.isNotEmpty()) {
                val next = pending.minByOrNull { it.third } ?: break
                val (extractor, muxerTrack, _) = next
                buffer.clear()
                val size = extractor.readSampleData(buffer, 0)
                if (size < 0) {
                    pending.remove(next)
                    continue
                }
                info.offset = 0
                info.size = size
                info.presentationTimeUs = extractor.sampleTime.coerceAtLeast(0L)
                info.flags = if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) {
                    android.media.MediaCodec.BUFFER_FLAG_KEY_FRAME
                } else 0
                muxer.writeSampleData(muxerTrack, buffer, info)
                if (!extractor.advance()) {
                    pending.remove(next)
                } else {
                    val index = pending.indexOf(next)
                    pending[index] = Triple(extractor, muxerTrack, extractor.sampleTime)
                }
            }
            muxer.stop()
            output.isFile && output.length() > video.length() / 2
        } catch (e: Exception) {
            runCatching { output.delete() }
            false
        } finally {
            runCatching { muxer?.release() }
            runCatching { videoExtractor.release() }
            audioExtractors.forEach { extractor -> runCatching { extractor.release() } }
        }
    }
}
