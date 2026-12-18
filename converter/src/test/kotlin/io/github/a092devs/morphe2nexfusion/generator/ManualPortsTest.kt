package io.github.a092devs.morphe2nexfusion.generator

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ManualPortsTest {
    private val expected = mapOf(
        "Custom branding" to "CustomBranding",
        "Remove telemetry & analytics" to "RemoveTelemetryAnalytics",
        "Share privacy & EXIF scrubber" to "SharePrivacyExifScrubber",
        "Spoof features" to "SpoofFeatures",
        "AMOLED dark theme" to "AmoledDarkTheme",
        "Auto-download AI models" to "AutoDownloadAiModels",
        "Story fonts & Memory carousel" to "StoryFontsMemoryCarousel",
        "External storage & USB media scanner" to "ExternalStorageUsbMediaScanner",
        "Floating tab bar" to "FloatingTabBar",
        "Phenotype flag manager" to "PhenotypeFlagManager",
        "Google Photos toolkit" to "GooglePhotosToolkit",
        "Morphe settings" to "MorpheSettings",
        "Restore Made for You & creation downloads" to "RestoreMadeForYouCreationDownloads",
        "DCIM & backup folder control" to "DcimBackupFolderControl",
        "Timeline folder filter" to "TimelineFolderFilter",
    )

    @Test
    fun everyGooglePhotosPatchHasAnExecutableManualPort() {
        val missing = expected.filter { (name, _) -> ManualPorts.sourceFor(name) == null }
        assertEquals(emptyMap<String, String?>(), missing.mapValues { null }, "Every patch needs a real manual runtime port")
    }

    @Test
    fun manualPortsDeclareTheirPatchInsteadOfDelegatingToStubs() {
        for ((name, symbol) in expected) {
            val source = assertNotNull(ManualPorts.sourceFor(name), name)
            assertTrue(source.contains("val $symbol = patch("), "$name must be an executable patch")
            assertTrue(source.contains(".hook") || source.contains("hookMethod") || source.contains("XposedHelpers.findAndHookMethod"), "$name must install a hook")
        }
    }
}
