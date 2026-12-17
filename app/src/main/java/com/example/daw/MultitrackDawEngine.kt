package com.example.daw

import com.example.audio.WavAudioCodec
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

data class DawTrackState(
    val id: Long,
    val name: String,
    val gainDb: Float = 0f,
    val isMuted: Boolean = false,
    val isSolo: Boolean = false
)

data class DawRegionState(
    val id: Long,
    val trackId: Long,
    val takeId: Long,
    val title: String,
    val filePath: String,
    val startMs: Long,
    val sourceOffsetMs: Long,
    val durationMs: Long,
    val fadeInMs: Int = 20,
    val fadeOutMs: Int = 30,
    val cachedWaveform: List<Float> = emptyList()
)

data class DawMarkerState(
    val id: Long,
    val label: String,
    val timestampMs: Long,
    val markerType: String = "AYAH"
)

data class DawTimelineSnapshot(
    val tracks: List<DawTrackState>,
    val regions: List<DawRegionState>,
    val markers: List<DawMarkerState>
)

class MultitrackDawEngine {

    private val undoStack = ArrayDeque<DawTimelineSnapshot>()
    private val redoStack = ArrayDeque<DawTimelineSnapshot>()

    fun recordUndoPoint(snapshot: DawTimelineSnapshot) {
        if (undoStack.size >= 40) undoStack.removeFirst()
        undoStack.addLast(snapshot)
        redoStack.clear()
    }

    fun canUndo(): Boolean = undoStack.isNotEmpty()
    fun canRedo(): Boolean = redoStack.isNotEmpty()

    fun undo(current: DawTimelineSnapshot): DawTimelineSnapshot? {
        if (undoStack.isEmpty()) return null
        redoStack.addLast(current)
        return undoStack.removeLast()
    }

    fun redo(current: DawTimelineSnapshot): DawTimelineSnapshot? {
        if (redoStack.isEmpty()) return null
        undoStack.addLast(current)
        return redoStack.removeLast()
    }

    fun splitRegion(
        snapshot: DawTimelineSnapshot,
        regionId: Long,
        splitAtTimelineMs: Long
    ): DawTimelineSnapshot {
        val target = snapshot.regions.firstOrNull { it.id == regionId } ?: return snapshot
        val relativeSplit = splitAtTimelineMs - target.startMs
        if (relativeSplit < 150L || relativeSplit > target.durationMs - 150L) return snapshot

        recordUndoPoint(snapshot)
        val firstHalf = target.copy(
            durationMs = relativeSplit,
            fadeOutMs = 15
        )
        val nextId = (snapshot.regions.maxOfOrNull { it.id } ?: 0L) + 1L
        val secondHalf = target.copy(
            id = nextId,
            title = "${target.title} (2)",
            startMs = target.startMs + relativeSplit,
            sourceOffsetMs = target.sourceOffsetMs + relativeSplit,
            durationMs = target.durationMs - relativeSplit,
            fadeInMs = 15
        )
        val updatedRegions = snapshot.regions.flatMap {
            if (it.id == regionId) listOf(firstHalf, secondHalf) else listOf(it)
        }
        return snapshot.copy(regions = updatedRegions)
    }

    fun trimRegion(
        snapshot: DawTimelineSnapshot,
        regionId: Long,
        trimStartDeltaMs: Long,
        trimEndDeltaMs: Long
    ): DawTimelineSnapshot {
        val target = snapshot.regions.firstOrNull { it.id == regionId } ?: return snapshot
        val newDuration = (target.durationMs - trimStartDeltaMs - trimEndDeltaMs).coerceAtLeast(150L)
        recordUndoPoint(snapshot)
        val updated = target.copy(
            startMs = (target.startMs + trimStartDeltaMs).coerceAtLeast(0L),
            sourceOffsetMs = (target.sourceOffsetMs + trimStartDeltaMs).coerceAtLeast(0L),
            durationMs = newDuration
        )
        return snapshot.copy(regions = snapshot.regions.map { if (it.id == regionId) updated else it })
    }

    fun moveRegion(
        snapshot: DawTimelineSnapshot,
        regionId: Long,
        newStartMs: Long,
        newTrackId: Long? = null
    ): DawTimelineSnapshot {
        recordUndoPoint(snapshot)
        return snapshot.copy(
            regions = snapshot.regions.map {
                if (it.id == regionId) {
                    it.copy(
                        startMs = newStartMs.coerceAtLeast(0L),
                        trackId = newTrackId ?: it.trackId
                    )
                } else it
            }
        )
    }

    fun duplicateRegion(snapshot: DawTimelineSnapshot, regionId: Long): DawTimelineSnapshot {
        val target = snapshot.regions.firstOrNull { it.id == regionId } ?: return snapshot
        recordUndoPoint(snapshot)
        val nextId = (snapshot.regions.maxOfOrNull { it.id } ?: 0L) + 1L
        val copy = target.copy(
            id = nextId,
            title = "${target.title} (Copy)",
            startMs = target.startMs + target.durationMs + 100L
        )
        return snapshot.copy(regions = snapshot.regions + copy)
    }

    fun deleteRegion(snapshot: DawTimelineSnapshot, regionId: Long): DawTimelineSnapshot {
        if (snapshot.regions.none { it.id == regionId }) return snapshot
        recordUndoPoint(snapshot)
        return snapshot.copy(regions = snapshot.regions.filterNot { it.id == regionId })
    }

    fun arrangeRegionsSequentially(snapshot: DawTimelineSnapshot, gapMs: Long = 250L): DawTimelineSnapshot {
        if (snapshot.regions.isEmpty()) return snapshot
        recordUndoPoint(snapshot)
        val grouped = snapshot.regions.groupBy { it.trackId }
        val newList = mutableListOf<DawRegionState>()
        grouped.forEach { (_, list) ->
            var cursor = 0L
            list.sortedBy { it.startMs }.forEach { r ->
                newList.add(r.copy(startMs = cursor))
                cursor += r.durationMs + gapMs
            }
        }
        return snapshot.copy(regions = newList)
    }

    /**
     * Streaming non-destructive multitrack mixdown: mixes unmuted/soloed regions in 4096-frame windows
     * so multi-hour Surah sessions never load full WAVs into RAM.
     */
    fun renderMixdownWav(
        snapshot: DawTimelineSnapshot,
        outputFile: File,
        sampleRate: Int = 48000,
        onProgress: (Float) -> Unit = {}
    ): Boolean {
        val anySolo = snapshot.tracks.any { it.isSolo }
        val activeTracks = snapshot.tracks.filter { track ->
            if (anySolo) track.isSolo else !track.isMuted
        }.associateBy { it.id }

        val activeRegions = snapshot.regions.filter {
            activeTracks.containsKey(it.trackId) && File(it.filePath).exists()
        }
        if (activeRegions.isEmpty()) return false

        val totalMs = activeRegions.maxOf { it.startMs + it.durationMs }.coerceAtLeast(100L)
        val totalFrames = (totalMs * sampleRate) / 1000L
        outputFile.parentFile?.mkdirs()

        BufferedOutputStream(FileOutputStream(outputFile), 32 * 1024).use { bos ->
            bos.write(WavAudioCodec.buildHeaderBytes(totalFrames * 2L, sampleRate, 1, 16))
            val chunkFrames = 4096
            val mixBuf = FloatArray(chunkFrames)
            val outBytes = ByteArray(chunkFrames * 2)
            var frameCursor = 0L

            while (frameCursor < totalFrames) {
                val blockCount = min(chunkFrames.toLong(), totalFrames - frameCursor).toInt()
                mixBuf.fill(0f, 0, blockCount)
                val blockStartMs = (frameCursor * 1000L) / sampleRate
                val blockEndMs = ((frameCursor + blockCount) * 1000L) / sampleRate

                for (region in activeRegions) {
                    val regEndMs = region.startMs + region.durationMs
                    if (regEndMs <= blockStartMs || region.startMs >= blockEndMs) continue

                    val trackGainLin = 10.0.pow((activeTracks[region.trackId]?.gainDb ?: 0f) / 20.0).toFloat()
                    val srcFile = File(region.filePath)
                    val meta = WavAudioCodec.parseMetadata(srcFile) ?: continue

                    val overlapStartFrame = max(frameCursor, (region.startMs * sampleRate) / 1000L)
                    val overlapEndFrame = min(frameCursor + blockCount, (regEndMs * sampleRate) / 1000L)
                    val overlapFrames = (overlapEndFrame - overlapStartFrame).toInt()
                    if (overlapFrames <= 0) continue

                    val regionOffsetFrames = overlapStartFrame - ((region.startMs * sampleRate) / 1000L)
                    val srcStartFrame = (((region.sourceOffsetMs * meta.sampleRate) / 1000L) +
                        ((regionOffsetFrames * meta.sampleRate) / sampleRate)).coerceAtLeast(0L)
                    val (_, samples) = WavAudioCodec.readNormalizedWindow(
                        srcFile,
                        srcStartFrame,
                        ((overlapFrames * meta.sampleRate) / sampleRate).coerceAtLeast(1)
                    ) ?: continue
                    if (samples.isEmpty()) continue

                    val fadeInFrames = (region.fadeInMs * sampleRate) / 1000L
                    val fadeOutFrames = (region.fadeOutMs * sampleRate) / 1000L
                    val totalRegFrames = (region.durationMs * sampleRate) / 1000L

                    for (i in 0 until overlapFrames) {
                        val srcIdx = ((i.toLong() * samples.size) / overlapFrames).toInt().coerceIn(0, samples.lastIndex)
                        val posInReg = regionOffsetFrames + i
                        var env = 1f
                        if (fadeInFrames > 0 && posInReg < fadeInFrames) {
                            env *= (posInReg.toFloat() / fadeInFrames.toFloat()).coerceIn(0f, 1f)
                        }
                        if (fadeOutFrames > 0 && posInReg > totalRegFrames - fadeOutFrames) {
                            env *= ((totalRegFrames - posInReg).coerceAtLeast(0L).toFloat() / fadeOutFrames.toFloat()).coerceIn(0f, 1f)
                        }
                        val destIdx = (overlapStartFrame - frameCursor).toInt() + i
                        mixBuf[destIdx] += samples[srcIdx] * trackGainLin * env
                    }
                }

                for (i in 0 until blockCount) {
                    var s = mixBuf[i]
                    if (abs(s) > 0.96f) {
                        // Gentle soft limiter on bus mixdown
                        s = if (s > 0f) 0.96f else -0.96f
                    }
                    WavAudioCodec.encodeSampleNorm(s, 16, outBytes, i * 2)
                }
                bos.write(outBytes, 0, blockCount * 2)
                frameCursor += blockCount
                onProgress(frameCursor.toFloat() / totalFrames.toFloat())
            }
        }
        return true
    }
}
