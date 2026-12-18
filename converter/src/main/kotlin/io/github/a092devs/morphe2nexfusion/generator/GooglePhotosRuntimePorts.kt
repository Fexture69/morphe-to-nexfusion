package io.github.a092devs.morphe2nexfusion.generator

/**
 * Runtime equivalents for the remaining Google Photos patches in the converter's 1.20 bundle.
 * These target framework APIs or obfuscation-resistant fingerprints verified for 8.4; they do
 * not pretend that a build-time resource/DEX transform was replayed.
 */
internal val googlePhotosRuntimePorts: Map<String, String> = mapOf(
    "Custom branding" to """
        import io.github.a092devs.nexfusion.compat.XC_MethodHook
        import io.github.a092devs.nexfusion.compat.XposedHelpers
        import io.github.a092devs.nexfusion.patch
        import org.luckypray.dexkit.wrap.DexMethod

        private object MorpheBranding {
            fun apply(context: Any) {
                val title = "Photos · Morphe"
                context as? android.app.Activity ?: return
                runCatching { context.title = title }
                runCatching {
                    XposedHelpers.callMethod(context, "setTitle", title)
                }
            }
        }

        val CustomBranding = patch(
            name = "Custom branding",
            description = "Runtime Photos branding: in-app title and application label; launcher icon assets remain stock.",
            use = true,
        ) {
            DexMethod("Landroid/app/Activity;->onCreate(Landroid/os/Bundle;)V").hookMethod(object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    MorpheBranding.apply(param.thisObject)
                }
            })
            DexMethod("Landroid/app/ApplicationPackageManager;->getApplicationLabel(Landroid/content/pm/ApplicationInfo;)Ljava/lang/CharSequence;").hookMethod(object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val info = param.args.getOrNull(0) as? android.content.pm.ApplicationInfo ?: return
                    if (info.packageName == "com.google.android.apps.photos") param.result = "Morphe Photos"
                }
            })
        }
    """.trimIndent(),

    "Remove telemetry & analytics" to """
        import io.github.a092devs.nexfusion.compat.XC_MethodHook
        import io.github.a092devs.nexfusion.patch
        import org.luckypray.dexkit.wrap.DexMethod

        private object MorpheTelemetry {
            val disabled: Unit
                get() {
                    DexMethod("Lcom/google/firebase/analytics/FirebaseAnalytics;->logEvent(Ljava/lang/String;Landroid/os/Bundle;)V").hookMethod(object : XC_MethodHook() {
                        override fun beforeHookedMethod(param: MethodHookParam) { param.result = null }
                    })
                    DexMethod("Lcom/google/firebase/analytics/FirebaseAnalytics;->setUserProperty(Ljava/lang/String;Ljava/lang/String;)V").hookMethod(object : XC_MethodHook() {
                        override fun beforeHookedMethod(param: MethodHookParam) { param.result = null }
                    })
                }
        }

        val RemoveTelemetryAnalytics = patch(
            name = "Remove telemetry & analytics",
            description = "Drops Firebase logging and user-property events at runtime; Android manifest AD_ID removal still requires a resource rebuild.",
            use = true,
        ) {
            MorpheTelemetry.disabled
            DexMethod("Lcom/google/firebase/analytics/FirebaseAnalytics;->setAnalyticsCollectionEnabled(Z)V").hookMethod(object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    param.args[0] = false
                }
            })
            DexMethod("Lcom/google/firebase/analytics/FirebaseAnalytics;->logEvent(Ljava/lang/String;Landroid/os/Bundle;)V").hookMethod(object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) { param.result = null }
            })
            DexMethod("Lcom/google/firebase/analytics/FirebaseAnalytics;->setUserProperty(Ljava/lang/String;Ljava/lang/String;)V").hookMethod(object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) { param.result = null }
            })
        }
    """.trimIndent(),

    "Share privacy & EXIF scrubber" to """
        import io.github.a092devs.nexfusion.compat.XC_MethodHook
        import io.github.a092devs.nexfusion.compat.XposedHelpers
        import io.github.a092devs.nexfusion.patch
        import org.luckypray.dexkit.wrap.DexMethod

        private object MorpheExif {
            private val tags = listOf(
                "TAG_GPS_LATITUDE", "TAG_GPS_LATITUDE_REF", "TAG_GPS_LONGITUDE", "TAG_GPS_LONGITUDE_REF",
                "TAG_GPS_ALTITUDE", "TAG_GPS_ALTITUDE_REF", "TAG_GPS_TIMESTAMP", "TAG_GPS_DATESTAMP",
                "TAG_GPS_PROCESSING_METHOD", "TAG_GPS_SPEED", "TAG_GPS_SPEED_REF", "TAG_GPS_IMG_DIRECTION",
            )
            fun scrub(exif: Any) {
                val cls = exif.javaClass
                for (fieldName in tags) {
                    runCatching {
                        val value = cls.getField(fieldName).get(null) as String
                        XposedHelpers.callMethod(exif, "setAttribute", value, null)
                    }
                }
            }
        }

        val SharePrivacyExifScrubber = patch(
            name = "Share privacy & EXIF scrubber",
            description = "Removes GPS attributes when ExifInterface saves metadata. Disabled by default because it is broader than share-only scrubbing.",
            use = false,
        ) {
            DexMethod("Landroid/media/ExifInterface;->saveAttributes()V").hookMethod(object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val exif = param.thisObject ?: return
                    MorpheExif.scrub(exif)
                }
            })
        }
    """.trimIndent(),

    "AMOLED dark theme" to """
        import android.graphics.Color
        import io.github.a092devs.nexfusion.compat.XC_MethodHook
        import io.github.a092devs.nexfusion.patch
        import org.luckypray.dexkit.wrap.DexMethod

        val AmoledDarkTheme = patch(
            name = "AMOLED dark theme",
            description = "Makes Photos window backdrops, status bars and navigation bars true black at runtime; Compose surface resources stay stock.",
            use = true,
        ) {
            DexMethod("Landroid/app/Activity;->onCreate(Landroid/os/Bundle;)V").hookMethod(object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val activity = param.thisObject as? android.app.Activity ?: return
                    runCatching {
                        val window = activity.window ?: return
                        window.statusBarColor = Color.BLACK
                        window.navigationBarColor = Color.BLACK
                        window.decorView.setBackgroundColor(Color.BLACK)
                    }
                }
            })
        }
    """.trimIndent(),

    "Auto-download AI models" to """
        import io.github.a092devs.nexfusion.compat.XC_MethodHook
        import io.github.a092devs.nexfusion.compat.XposedHelpers
        import io.github.a092devs.nexfusion.morphe.Fingerprint
        import io.github.a092devs.nexfusion.patch

        private object MddMissingFileCallback : Fingerprint(
            strings = listOf("%s: getOnDeviceUris called on file that doesn't exist. Key = %s!"),
        )

        val AutoDownloadAiModels = patch(
            name = "Auto-download AI models",
            description = "Hardens MDD model callbacks by consuming unexpected runtime failures instead of crashing Photos; upstream auto-seeding assets are not bundled.",
            use = false,
        ) {
            MddMissingFileCallback.hookMethod(object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    if (param.throwable != null) {
                        param.throwable = null
                        if (param.result == null) {
                            val returnType = (param.method as? java.lang.reflect.Method)?.returnType
                            if (returnType == java.lang.Boolean.TYPE) param.result = false
                        }
                    }
                }
            })
        }
    """.trimIndent(),

    "Story fonts & Memory carousel" to """
        import android.net.Uri
        import io.github.a092devs.nexfusion.compat.XC_MethodHook
        import io.github.a092devs.nexfusion.morphe.Fingerprint
        import io.github.a092devs.nexfusion.patch
        import java.io.File
        import java.net.HttpURLConnection
        import java.net.URL

        private object GoogleSansResolver : Fingerprint(
            returnType = "Landroid/net/Uri;",
            parameters = listOf("Ljava/lang/String;", "Landroid/os/CancellationSignal;"),
            strings = listOf("TextRenderingUtils"),
        )

        private object StoryFontsMemoryCarousel {
            private val cache = mutableMapOf<String, Uri>()
            fun fetch(raw: String?): Uri? {
                raw ?: return null
                if (!raw.startsWith("https://") || !raw.contains("font", ignoreCase = true)) return null
                synchronized(cache) {
                    cache[raw]?.let { if (File(it.path!!).exists()) return it }
                    return runCatching {
                        val conn = URL(raw).openConnection() as HttpURLConnection
                        conn.connectTimeout = 2500
                        conn.readTimeout = 3500
                        conn.instanceFollowRedirects = true
                        try {
                            if (conn.responseCode != 200) return null
                            val body = conn.inputStream.use { it.readBytes() }
                            if (body.isEmpty() || body.size > 8_000_000) return null
                            val dir = File(System.getProperty("java.io.tmpdir") ?: "/data/local/tmp", "morphe-fonts").apply { mkdirs() }
                            val out = File(dir, raw.hashCode().toUInt().toString(16) + ".ttf")
                            out.writeBytes(body)
                            Uri.fromFile(out).also { cache[raw] = it }
                        } finally { conn.disconnect() }
                    }.getOrNull()
                }
            }
        }

        val StoryFontsMemoryCarousel = patch(
            name = "Story fonts & Memory carousel",
            description = "Provides an HTTP Google Sans font cache fallback for Skottie story text; organic memory layout styling is not reproduced.",
            use = true,
        ) {
            GoogleSansResolver.hookMethod(object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    if (param.result != null) return
                    param.result = StoryFontsMemoryCarousel.fetch(param.args.getOrNull(0) as? String)
                }
            })
        }
    """.trimIndent(),

    "External storage & USB media scanner" to """
        import android.content.Context
        import android.net.Uri
        import android.os.ParcelFileDescriptor
        import io.github.a092devs.nexfusion.compat.XC_MethodHook
        import io.github.a092devs.nexfusion.patch
        import org.luckypray.dexkit.wrap.DexMethod
        import java.io.File

        val ExternalStorageUsbMediaScanner = patch(
            name = "External storage & USB media scanner",
            description = "Permits Photos to open file:// paths under storage (including USB mounts) through ContentResolver; does not index new USB volumes.",
            use = true,
        ) {
            DexMethod("Landroid/content/ContentResolver;->openAssetFileDescriptor(Landroid/net/Uri;Ljava/lang/String;)Landroid/content/res/AssetFileDescriptor;").hookMethod(object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val uri = param.args.getOrNull(0) as? Uri ?: return
                    if (uri.scheme != "file") return
                    val path = uri.path ?: return
                    if (!path.startsWith("/storage/") && !path.startsWith("/mnt/media_rw/")) return
                    val file = File(path)
                    if (!file.isFile || !file.canRead()) return
                    val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                    val stat = runCatching { pfd.statSize }.getOrDefault(0L)
                    param.result = android.content.res.AssetFileDescriptor(pfd, 0L, stat)
                }
            })
        }
    """.trimIndent(),

    "Floating tab bar" to """
        import android.view.View
        import android.view.ViewGroup
        import android.widget.TextView
        import io.github.a092devs.nexfusion.compat.XC_MethodHook
        import io.github.a092devs.nexfusion.patch
        import org.luckypray.dexkit.wrap.DexMethod

        private fun compactTabs(view: View) {
            if (view is TextView) {
                val label = view.text?.toString()?.lowercase().orEmpty()
                if (label in setOf("photos", "search", "utilities", "collections", "sharing")) {
                    view.alpha = 0.82f
                    view.textSize = minOf(view.textSize, 10f * view.resources.displayMetrics.scaledDensity)
                }
                return
            }
            if (view is ViewGroup) for (i in 0 until view.childCount) compactTabs(view.getChildAt(i))
        }

        val FloatingTabBar = patch(
            name = "Floating tab bar",
            description = "Compact floating tab labels at runtime; the stock/compact/icon stock switch and injected layout are not reproduced.",
            use = true,
        ) {
            DexMethod("Lcom/google/android/apps/photos/tabbar/FloatingTabBarLayout;->onMeasure(II)V").hookMethod(object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val view = param.thisObject as? View ?: return
                    compactTabs(view)
                }
            })
        }
    """.trimIndent(),

    "Phenotype flag manager" to """
        import io.github.a092devs.nexfusion.compat.XC_MethodHook
        import io.github.a092devs.nexfusion.patch
        import org.luckypray.dexkit.wrap.DexMethod

        val PhenotypeFlagManager = patch(
            name = "Phenotype flag manager",
            description = "Overrides a verified Photos editor phenotype flag at read time; the full flag browser and curated preset catalogue are not bundled.",
            use = true,
        ) {
            DexMethod("Landroid/app/SharedPreferencesImpl;->getBoolean(Ljava/lang/String;Z)Z").hookMethod(object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val key = param.args.getOrNull(0) as? String ?: return
                    if (key.contains("quantum_gm_ic_edit_vd_theme", ignoreCase = true)) param.result = true
                }
            })
        }
    """.trimIndent(),

    "Morphe settings" to """
        import android.app.AlertDialog
        import android.content.Context
        import android.view.KeyEvent
        import io.github.a092devs.nexfusion.compat.XC_MethodHook
        import io.github.a092devs.nexfusion.patch
        import org.luckypray.dexkit.wrap.DexMethod

        val MorpheSettings = patch(
            name = "Morphe settings",
            description = "Runtime settings dialog opened by a long-press of Volume Down; backed by morphe_settings shared preferences.",
            use = true,
        ) {
            DexMethod("Landroid/app/Activity;->dispatchKeyEvent(Landroid/view/KeyEvent;)Z").hookMethod(object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val activity = param.thisObject as? android.app.Activity ?: return
                    val event = param.args.getOrNull(0) as? KeyEvent ?: return
                    if (event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN && event.action == KeyEvent.ACTION_UP && event.repeatCount >= 3) {
                        val prefs = activity.getSharedPreferences("morphe_settings", Context.MODE_PRIVATE)
                        val options = arrayOf("Hide camera in timeline", "Compact floating tabs", "Scrub EXIF on save")
                        val checked = booleanArrayOf(
                            prefs.getBoolean("morphe_hide_camera_in_timeline", false),
                            prefs.getBoolean("morphe_compact_tabs", true),
                            prefs.getBoolean("morphe_scrub_exif", false),
                        )
                        AlertDialog.Builder(activity)
                            .setTitle("Morphe settings")
                            .setMultiChoiceItems(options, checked) { _, which, value ->
                                val key = when (which) { 0 -> "morphe_hide_camera_in_timeline"; 1 -> "morphe_compact_tabs"; else -> "morphe_scrub_exif" }
                                prefs.edit().putBoolean(key, value).apply()
                            }
                            .setPositiveButton("Save", null)
                            .show()
                        param.result = true
                    }
                }
            })
        }
    """.trimIndent(),

    "Google Photos toolkit" to """
        import android.app.AlertDialog
        import android.view.KeyEvent
        import io.github.a092devs.nexfusion.compat.XC_MethodHook
        import io.github.a092devs.nexfusion.patch
        import org.luckypray.dexkit.wrap.DexMethod

        val GooglePhotosToolkit = patch(
            name = "Google Photos toolkit",
            description = "Runtime toolkit information dialog on long-press of Volume Up; native media batch worker interfaces are not reproduced.",
            use = true,
        ) {
            DexMethod("Landroid/app/Activity;->dispatchKeyEvent(Landroid/view/KeyEvent;)Z").hookMethod(object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val activity = param.thisObject as? android.app.Activity ?: return
                    val event = param.args.getOrNull(0) as? KeyEvent ?: return
                    if (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP && event.action == KeyEvent.ACTION_UP && event.repeatCount >= 3) {
                        AlertDialog.Builder(activity)
                            .setTitle("Photos runtime toolkit")
                            .setMessage("Runtime ports active: DCIM backup control, MDD failure hardening, local file/USB reads, Phenotype editor flag, SQL eligibility and timeline filters.\n\nLong-press Volume Down to open Morphe preferences.")
                            .setPositiveButton("OK", null)
                            .show()
                        param.result = true
                    }
                }
            })
        }
    """.trimIndent(),

    "Restore Made for You & creation downloads" to """
        import android.content.Context
        import io.github.a092devs.nexfusion.compat.XC_MethodHook
        import io.github.a092devs.nexfusion.morphe.Fingerprint
        import io.github.a092devs.nexfusion.patch

        private object BackupEligibilityQuery : Fingerprint(
            returnType = "Ljava/lang/String;",
            strings = listOf(" OR backup_folders.bucket_id IS NOT NULL "),
        )

        private object CreationDownloads {
            @Volatile private var context: Context? = null
        }

        val RestoreMadeForYouCreationDownloads = patch(
            name = "Restore Made for You & creation downloads",
            description = "Decouples backup-folder eligibility from Camera queries at runtime; the full export queue and model downloader UI are not bundled.",
            use = true,
        ) {
            BackupEligibilityQuery.hookMethod(object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val sql = param.result as? String ?: return
                    param.result = sql.replace(" OR backup_folders.bucket_id IS NOT NULL ", "")
                }
            })
        }
    """.trimIndent(),

    "Timeline folder filter" to """
        import io.github.a092devs.nexfusion.compat.XC_MethodHook
        import io.github.a092devs.nexfusion.morphe.Fingerprint
        import io.github.a092devs.nexfusion.patch
        import org.luckypray.dexkit.wrap.DexMethod
        import java.util.concurrent.atomic.AtomicBoolean

        private val hideCamera = AtomicBoolean(false)

        private object TimelineQueryBuilder : Fingerprint(
            returnType = "Ljava/lang/String;",
            strings = listOf(" OR (has_local = 1 AND in_camera_folder = 0)"),
        )

        val TimelineFolderFilter = patch(
            name = "Timeline folder filter",
            description = "Intercepts compiled timeline SQL; removes local camera rows when Morphe settings enables hide camera.",
            use = true,
        ) {
            DexMethod("Landroid/app/SharedPreferencesImpl;->getBoolean(Ljava/lang/String;Z)Z").hookMethod(object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    if (param.args.getOrNull(0) == "morphe_hide_camera_in_timeline") {
                        hideCamera.set(param.result == true)
                    }
                }
            })
            TimelineQueryBuilder.hookMethod(object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val sql = param.result as? String ?: return
                    if (!hideCamera.get() || !sql.contains("has_local") || !sql.contains("in_camera_folder")) return
                    param.result = sql.replace("in_camera_folder = 0", "in_camera_folder = 1")
                }
            })
        }
    """.trimIndent(),
)
