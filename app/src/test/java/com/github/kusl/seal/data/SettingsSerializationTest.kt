package com.github.kusl.seal.data

import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsSerializationTest {

    @Test
    fun `an empty file gives the defaults`() {
        assertEquals(Settings(), StoreJson.decodeFromString(Settings.serializer(), "{}"))
    }

    @Test
    fun `unknown keys and enum values from other versions are tolerated`() {
        val json = """{"videoResolution":"P4320","themeMode":"DARK","someFutureSetting":true,"maxConcurrentDownloads":4}"""
        val settings = StoreJson.decodeFromString(Settings.serializer(), json)
        assertEquals(VideoResolution.BEST, settings.videoResolution)
        assertEquals(ThemeMode.DARK, settings.themeMode)
        assertEquals(4, settings.maxConcurrentDownloads)
    }

    @Test
    fun `settings and history survive a round trip`() {
        val settings = Settings(customFolderUri = "content://tree/primary%3AMovies", sponsorBlockCategories = setOf("intro", "sponsor"))
        assertEquals(settings, StoreJson.decodeFromString(Settings.serializer(), StoreJson.encodeToString(Settings.serializer(), settings)))

        val history = HistoryData(
            listOf(
                HistoryItem(
                    id = "1",
                    title = "T",
                    sourceUrl = "https://example.com",
                    kind = MediaKind.AUDIO,
                    files = listOf(SavedFile("content://media/1", "T.m4a", "audio/mp4", 10)),
                    completedAt = 5,
                ),
            ),
        )
        assertEquals(history, StoreJson.decodeFromString(HistoryData.serializer(), StoreJson.encodeToString(HistoryData.serializer(), history)))
    }

    @Test
    fun `primary file prefers media`() {
        val item = HistoryItem(
            id = "1",
            title = "T",
            sourceUrl = "u",
            files = listOf(SavedFile("a", "T.en.vtt", "text/vtt", 1), SavedFile("b", "T.mp4", "video/mp4", 2)),
        )
        assertEquals("T.mp4", item.primaryFile?.name)
        assertEquals(3L, item.totalBytes)
    }
}
