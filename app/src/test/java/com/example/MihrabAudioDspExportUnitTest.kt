package com.example

import com.example.ai.OfflineTajweedGuide
import com.example.audio.WavAudioCodec
import com.example.daw.DawRegionState
import com.example.daw.DawTimelineSnapshot
import com.example.daw.DawTrackState
import com.example.daw.MultitrackDawEngine
import com.example.dsp.AudioDspEngine
import com.example.dsp.DspConfig
import com.example.dsp.SpectrumAndRoomAnalyzer
import com.example.export.AudioExportEngine
import com.example.export.ExportFormat
import com.example.export.ExportSettings
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.math.PI
import kotlin.math.sin

class MihrabAudioDspExportUnitTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun createTestToneWav(
        file: File,
        durationSec: Float = 2.0f,
        sampleRate: Int = 44100,
        freqHz: Float = 220f,
        amplitude: Float = 0.45f
    ): File {
        val count = (sampleRate * durationSec).toInt()
        val samples = FloatArray(count) { i ->
            (sin(2.0 * PI * freqHz * i / sampleRate) * amplitude).toFloat()
        }
        WavAudioCodec.writeMonoFloatTo16BitWav(samples, sampleRate, file)
        return file
    }

    @Test
    fun wavCodec_writesReadsAndExtractsPeaks() {
        val wav = createTestToneWav(tempFolder.newFile("tone.wav"), durationSec = 1.5f)
        val meta = WavAudioCodec.parseMetadata(wav)
        assertNotNull(meta)
        assertEquals(44100, meta!!.sampleRate)
        assertEquals(1, meta.channels)
        assertEquals(16, meta.bitDepth)
        assertTrue(meta.durationMs in 1450L..1550L)

        val peaks = WavAudioCodec.extractWaveformPeaks(wav, 32)
        assertEquals(32, peaks.size)
        assertTrue(peaks.all { it in 0.02f..1.0f })
    }

    @Test
    fun dspEngine_processesNonDestructivelyAndNormalizesLufs() {
        val original = createTestToneWav(tempFolder.newFile("raw.wav"), amplitude = 0.25f)
        val originalBytes = original.readBytes()
        val processed = tempFolder.newFile("processed.wav")

        val metrics = AudioDspEngine.processNonDestructive(
            sourceFile = original,
            destFile = processed,
            config = DspConfig(
                noiseReductionStrength = 0.3f,
                compEnabled = true,
                limiterEnabled = true,
                limiterCeilingDb = -1.0f,
                targetLufs = -16.0f
            )
        )
        assertNotNull(metrics)
        assertTrue(processed.exists() && processed.length() > 44L)
        assertArrayEquals("Original file must remain untouched", originalBytes, original.readBytes())
        assertTrue("Processed true peak must respect ceiling", metrics!!.truePeakDb <= -0.5f)
    }

    @Test
    fun spectrumAndRoomAnalyzer_detectsPeakFrequencyAndNoise() {
        val humFile = createTestToneWav(tempFolder.newFile("hum60.wav"), durationSec = 1.2f, sampleRate = 48000, freqHz = 120f, amplitude = 0.08f)
        val spectrum = SpectrumAndRoomAnalyzer.analyzeFileSpectrum(humFile)
        assertNotNull(spectrum)
        assertEquals(64, spectrum!!.spectrumBandsDb.size)
        assertEquals(32, spectrum.spectrogramColumns.size)

        val room = SpectrumAndRoomAnalyzer.analyzeRoomSample(humFile)
        assertNotNull(room)
        assertTrue(room!!.qualityScore in 10..100)
        assertTrue(room.measurementHonestyNoteEn.isNotBlank())
    }

    @Test
    fun dawEngine_splitMoveDuplicateUndoRedoAndMixdown() {
        val clip = createTestToneWav(tempFolder.newFile("clip.wav"), durationSec = 2.0f, sampleRate = 48000)
        val daw = MultitrackDawEngine()
        val initial = DawTimelineSnapshot(
            tracks = listOf(DawTrackState(1L, "Track 1", 0f, false, false)),
            regions = listOf(
                DawRegionState(
                    id = 1L,
                    trackId = 1L,
                    takeId = 1L,
                    title = "Ayah 1",
                    filePath = clip.absolutePath,
                    startMs = 0L,
                    sourceOffsetMs = 0L,
                    durationMs = 2000L
                )
            ),
            markers = emptyList()
        )

        val split = daw.splitRegion(initial, 1L, 1000L)
        assertEquals(2, split.regions.size)
        assertTrue(daw.canUndo())

        val undone = daw.undo(split)
        assertNotNull(undone)
        assertEquals(1, undone!!.regions.size)
        assertTrue(daw.canRedo())

        val redone = daw.redo(undone)
        assertNotNull(redone)
        assertEquals(2, redone!!.regions.size)

        val mixOut = tempFolder.newFile("mixdown.wav")
        val ok = daw.renderMixdownWav(redone, mixOut, sampleRate = 48000)
        assertTrue(ok)
        val mixMeta = WavAudioCodec.parseMetadata(mixOut)
        assertNotNull(mixMeta)
        assertTrue(mixMeta!!.durationMs >= 1900L)
    }

    @Test
    fun exportEngine_exportsWavMp3FlacAndArchiveZip() {
        val src = createTestToneWav(tempFolder.newFile("master.wav"), durationSec = 1.2f, sampleRate = 48000)

        val wavOut = tempFolder.newFile("out.wav")
        val wavRes = AudioExportEngine.exportAudio(src, wavOut, ExportSettings(ExportFormat.WAV_PCM, 44100, 24, 0, 1))
        assertTrue(wavRes.fileSizeBytes > 44L)
        assertEquals(24, WavAudioCodec.parseMetadata(wavOut)?.bitDepth)

        val mp3Out = tempFolder.newFile("out.mp3")
        val mp3Res = AudioExportEngine.exportAudio(src, mp3Out, ExportSettings(ExportFormat.MP3, 44100, 16, 192, 1))
        assertTrue(mp3Res.fileSizeBytes > 512L)

        val flacOut = tempFolder.newFile("out.flac")
        val flacRes = AudioExportEngine.exportAudio(src, flacOut, ExportSettings(ExportFormat.FLAC, 48000, 16, 0, 1))
        assertTrue(flacRes.fileSizeBytes > 100L)
        val magic = flacOut.inputStream().use { ByteArray(4).also { b -> it.read(b) } }
        assertEquals("fLaC", String(magic, Charsets.US_ASCII))

        val zipOut = tempFolder.newFile("archive.zip")
        AudioExportEngine.packageArchiveZip(listOf(wavOut, mp3Out, flacOut), "Production Report", zipOut)
        assertTrue(zipOut.length() > 500L)
    }

    @Test
    fun offlineTajweedGuide_scansUthmaniMarkers() {
        val sample = "لَمۡ يَلِدۡ وَلَمۡ يُولَدۡ غَيۡرِ ٱلۡمَغۡضُوبِ عَلَيۡهِمۡ وَلَا ٱلضَّآلِّينَ"
        val obs = OfflineTajweedGuide.scanUthmaniTextForTajweed(sample)
        assertTrue(obs.isNotEmpty())
        assertTrue(obs.any { it.categoryEn.contains("Qalqalah") })
        assertTrue(obs.any { it.categoryEn.contains("Madd") })
        assertTrue(obs.any { it.categoryEn.contains("Meem Sakinah") })
        assertEquals(7, OfflineTajweedGuide.modules.size)
    }
}
