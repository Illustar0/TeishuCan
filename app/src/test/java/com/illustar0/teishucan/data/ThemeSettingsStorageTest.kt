package com.illustar0.teishucan.data

import androidx.datastore.core.CorruptionException
import com.illustar0.teishucan.domain.ColorSpec
import com.illustar0.teishucan.domain.PaletteStyle
import com.illustar0.teishucan.domain.PredictiveBackAnimation
import com.illustar0.teishucan.domain.PredictiveBackExitDirection
import com.illustar0.teishucan.domain.SeedColor
import com.illustar0.teishucan.domain.ThemeMode
import com.illustar0.teishucan.domain.ThemeSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okio.Buffer
import okio.Path.Companion.toPath
import okio.buffer
import okio.fakefilesystem.FakeFileSystem
import okio.use
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ThemeSettingsStorageTest {
    private val serializer = JsonSerializer(ThemeSettings(), ThemeSettings.serializer())

    private suspend fun read(json: String): ThemeSettings = serializer.readFrom(Buffer().writeUtf8(json))

    @Test
    fun readFrom_writtenSettings_returnsThem() = runTest {
        val settings = ThemeSettings(
            mode = ThemeMode.Dark,
            isMonetEnabled = true,
            isWallpaperColorEnabled = false,
            seedColor = SeedColor.Teal,
            paletteStyle = PaletteStyle.Expressive,
            colorSpec = ColorSpec.Spec2021,
            predictiveBackAnimation = PredictiveBackAnimation.Scale,
            predictiveBackExitDirection = PredictiveBackExitDirection.FollowGesture,
        )
        val output = Buffer()

        serializer.writeTo(settings, output)

        assertEquals(settings, read(output.readUtf8()))
    }

    @Test
    fun readFrom_unknownEnumName_defaultsOnlyThatField() = runTest {
        val settings = read("""{"mode":"Dark","paletteStyle":"RemovedStyle"}""")

        assertEquals(ThemeSettings(mode = ThemeMode.Dark), settings)
    }

    @Test
    fun readFrom_corruptContent_reportsCorruption() = runTest {
        try {
            read("not json")
            fail("Expected CorruptionException")
        } catch (expected: CorruptionException) {
            assertTrue(expected.message.orEmpty().contains("JSON"))
        }
    }

    @Test
    fun data_corruptFile_readsDefaultsAndReplacesFile() = runTest {
        val fs = FakeFileSystem()
        val path = "/datastore/theme_settings.json".toPath()
        fs.createDirectories(path.parent!!)
        fs.sink(path).buffer().use { it.writeUtf8("not json") }
        val store = JsonDataStore(path, serializer, scope = backgroundScope, fileSystem = fs)

        assertEquals(ThemeSettings(), store.data.first())
        val rewritten = fs.source(path).buffer().use { it.readUtf8() }
        assertEquals(ThemeSettings(), read(rewritten))
    }
}
