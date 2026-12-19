package io.github.a092devs.morphe2nexfusion.generator

/**
 * Runtime ports for the Google Photos Morphe patches, written against the framework APIs and the
 * upstream fingerprints that were verified for Google Photos 8.4.0.1038368332.
 *
 * Morphe applies resource/manifest transforms at patch time; NexFusion bundles run inside the
 * app process, so resource and manifest behavior is reproduced with runtime hooks where the
 * platform allows it. Manifest attributes and launcher icons cannot be rewritten at runtime.
 */
internal val googlePhotosRuntimePorts: Map<String, String> = mapOf(

    "Custom branding" to """
        import android.graphics.Bitmap
        import android.graphics.Canvas
        import android.graphics.Color
        import android.graphics.Paint
        import android.graphics.RectF
        import android.graphics.drawable.BitmapDrawable
        import android.content.res.Resources
        import io.github.a092devs.nexfusion.compat.XC_MethodHook
        import io.github.a092devs.nexfusion.patch
        import org.luckypray.dexkit.wrap.DexMethod

        private object MorpheBranding {
            const val APP_NAME = "Morphe Photos"
            private val stringNames = setOf("photos_launchericon_label", "photos_theme_google_photos")
            private val drawableNames = setOf(
                "product_logo_photos_color_144", "product_logo_photos_2025_color_144",
                "product_logo_photos_2025_color_36", "product_logo_photos_color_48",
                "product_logo_photos_color_24", "product_logo_photos_color_192",
            )
            private val petalColors = intArrayOf(0xFF6C48B2.toInt(), 0xFF1B7963.toInt(), 0xFF7475B2.toInt(), 0xFF5F82A2.toInt())
            private val cache = java.util.concurrent.ConcurrentHashMap<String, BitmapDrawable>()

            fun brandedLabel(res: Resources, id: Int): String? {
                val name = runCatching { res.getResourceEntryName(id) }.getOrNull() ?: return null
                return if (name in stringNames) APP_NAME else null
            }

            fun brandedDrawable(res: Resources, id: Int): BitmapDrawable? {
                val name = runCatching { res.getResourceEntryName(id) }.getOrNull() ?: return null
                if (name !in drawableNames) return null
                return cache[name] ?: pinwheel(res).also { cache[name] = it }
            }

            private fun pinwheel(res: Resources): BitmapDrawable {
                val size = 144
                val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG)
                val bounds = RectF(size * 0.08f, size * 0.08f, size * 0.92f, size * 0.92f)
                for (i in 0 until 4) {
                    paint.color = petalColors[i]
                    canvas.drawArc(bounds, i * 90f - 45f, 84f, true, paint)
                }
                val hole = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
                canvas.drawCircle(size / 2f, size / 2f, size * 0.13f, hole)
                return BitmapDrawable(res, bitmap)
            }
        }

        val CustomBranding = patch(
            name = "Custom branding",
            description = "Replaces the Photos app name, title strings and in-app pinwheel logos at runtime; launcher icon assets stay stock because the bundle cannot rewrite the app manifest/resources.",
            use = true,
        ) {
            DexMethod("Landroid/app/ApplicationPackageManager;->getApplicationLabel(Landroid/content/pm/ApplicationInfo;)Ljava/lang/CharSequence;").hookMethod(object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val info = param.args.getOrNull(0) as? android.content.pm.ApplicationInfo ?: return
                    if (info.packageName == "com.google.android.apps.photos") param.result = MorpheBranding.APP_NAME
                }
            })
            val textReplacement = object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val res = param.thisObject as? Resources ?: return
                    val id = param.args.getOrNull(0) as? Int ?: return
                    val label = MorpheBranding.brandedLabel(res, id) ?: return
                    param.result = label
                }
            }
            DexMethod("Landroid/content/res/Resources;->getString(I)Ljava/lang/String;").hookMethod(textReplacement)
            DexMethod("Landroid/content/res/Resources;->getText(I)Ljava/lang/CharSequence;").hookMethod(textReplacement)
            val drawableReplacement = object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val res = param.thisObject as? Resources ?: return
                    val id = param.args.getOrNull(0) as? Int ?: return
                    param.result = MorpheBranding.brandedDrawable(res, id) ?: return
                }
            }
            DexMethod("Landroid/content/res/Resources;->getDrawable(I)Landroid/graphics/drawable/Drawable;").hookMethod(drawableReplacement)
            DexMethod("Landroid/content/res/Resources;->getDrawable(ILandroid/content/res/Theme;)Landroid/graphics/drawable/Drawable;").hookMethod(drawableReplacement)
            DexMethod("Landroid/content/res/Resources;->getDrawableForDensity(IILandroid/content/res/Theme;)Landroid/graphics/drawable/Drawable;").hookMethod(drawableReplacement)
        }
    """.trimIndent(),

    "Remove telemetry & analytics" to """
        import android.app.Activity
        import android.content.ComponentName
        import android.content.pm.PackageManager
        import io.github.a092devs.nexfusion.compat.XC_MethodHook
        import io.github.a092devs.nexfusion.patch
        import org.luckypray.dexkit.wrap.DexMethod

        private object MorpheTelemetry {
            private val receiversDisabled = java.util.concurrent.atomic.AtomicBoolean(false)
            private val strippedReceivers = listOf(
                "com.google.android.libraries.performance.primes.transmitter.LifeboatReceiver",
                "com.google.android.apps.photos.analytics.install.InstallReceiver",
            )

            fun disableAnalyticsReceivers(activity: Activity) {
                if (!receiversDisabled.compareAndSet(false, true)) return
                val pm = activity.packageManager ?: return
                for (receiver in strippedReceivers) {
                    runCatching {
                        pm.setComponentEnabledSetting(
                            ComponentName(activity.packageName, receiver),
                            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                            PackageManager.DONT_KILL_APP,
                        )
                    }
                }
            }
        }

        val RemoveTelemetryAnalytics = patch(
            name = "Remove telemetry & analytics",
            description = "Drops Firebase Analytics events/user properties and disables the Primes and Install analytics receivers at runtime; the AD_ID manifest permission and manifest meta-data cannot be rewritten by a runtime bundle.",
            use = true,
        ) {
            DexMethod("Landroid/app/Activity;->onCreate(Landroid/os/Bundle;)V").hookMethod(object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val activity = param.thisObject as? Activity ?: return
                    MorpheTelemetry.disableAnalyticsReceivers(activity)
                }
            })

            val dropVoid = object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) { param.result = null }
            }
            DexMethod("Lcom/google/firebase/analytics/FirebaseAnalytics;->logEvent(Ljava/lang/String;Landroid/os/Bundle;)V").hookMethod(dropVoid)
            DexMethod("Lcom/google/firebase/analytics/FirebaseAnalytics;->setUserProperty(Ljava/lang/String;Ljava/lang/String;)V").hookMethod(dropVoid)
            DexMethod("Lcom/google/firebase/analytics/FirebaseAnalytics;->setUserId(Ljava/lang/String;)V").hookMethod(dropVoid)
            DexMethod("Lcom/google/firebase/analytics/FirebaseAnalytics;->setCurrentScreen(Landroid/app/Activity;Ljava/lang/String;Ljava/lang/String;)V").hookMethod(dropVoid)
            DexMethod("Lcom/google/firebase/analytics/FirebaseAnalytics;->setSessionTimeoutDuration(J)V").hookMethod(dropVoid)
            DexMethod("Lcom/google/firebase/analytics/FirebaseAnalytics;->setDefaultEventParameters(Landroid/os/Bundle;)V").hookMethod(dropVoid)
            DexMethod("Lcom/google/firebase/analytics/FirebaseAnalytics;->resetAnalyticsData()V").hookMethod(dropVoid)
            DexMethod("Lcom/google/firebase/analytics/FirebaseAnalytics;->setAnalyticsCollectionEnabled(Z)V").hookMethod(object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) { param.args[0] = false }
            })
        }
    """.trimIndent(),

    "Share privacy & EXIF scrubber" to """
        import android.app.Activity
        import android.content.ClipData
        import android.content.ClipboardManager
        import android.content.ContextWrapper
        import android.content.Intent
        import android.content.res.Resources
        import android.graphics.drawable.Drawable
        import io.github.a092devs.nexfusion.compat.XC_MethodHook
        import io.github.a092devs.nexfusion.compat.XposedHelpers
        import io.github.a092devs.nexfusion.patch
        import org.luckypray.dexkit.wrap.DexMethod

        private object MorpheSharePrivacy {
            private val trackingParams = setOf(
                "fbclid", "gclid", "dclid", "gbraid", "wbraid", "msclkid", "yclid", "twclid",
                "ttclid", "li_fat_id", "si", "igsh", "igshid", "mc_cid", "mc_eid",
                "_hsenc", "_hsmi", "hsctatracking", "mkt_tok", "vero_conv", "vero_id",
                "ref_src", "ref_url", "__s", "share_app_id", "spm", "scm", "aff_trace_key",
                "oly_anon_id", "oly_enc_id", "rb_clickid", "s_cid", "wickedid",
                "_openstat", "icid", "ncid", "cmpid", "guce_referrer", "guce_referrer_sig",
                "feature", "pp", "s",
            )
            private val urlPattern = Regex("https?://[^\\s<>\"'\\]\\)]+")

            private fun isTracking(raw: String): Boolean {
                val name = runCatching { java.net.URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw).trim().lowercase()
                return name.startsWith("utm_") || name.startsWith("hsa_") || name.startsWith("mtm_") ||
                    name.startsWith("pk_") || name in trackingParams
            }

            fun sanitizeUrl(url: String): String {
                val q = url.indexOf('?')
                if (q < 0) return url
                val hash = url.indexOf('#', q)
                val base = url.substring(0, q)
                val fragment = if (hash >= 0) url.substring(hash) else ""
                val query = if (hash >= 0) url.substring(q + 1, hash) else url.substring(q + 1)
                var changed = false
                val kept = query.split('&').filter { part ->
                    if (part.isEmpty()) { changed = true; false }
                    else {
                        val name = part.substringBefore('=')
                        if (isTracking(name)) { changed = true; false } else true
                    }
                }
                if (!changed) return url
                return if (kept.isEmpty()) base + fragment else base + "?" + kept.joinToString("&") + fragment
            }

            fun sanitizeText(text: CharSequence?): CharSequence? {
                text ?: return null
                val raw = text.toString()
                if (!raw.contains("://")) return text
                var modified = false
                val out = urlPattern.replace(raw) { match ->
                    var core = match.value
                    var trailing = ""
                    while (core.length > 8 && core.last() in ".,;!?") {
                        trailing = core.last() + trailing
                        core = core.dropLast(1)
                    }
                    val clean = sanitizeUrl(core) + trailing
                    if (clean != match.value) modified = true
                    clean
                }
                return if (modified) out else text
            }

            fun sanitizeClip(clip: ClipData?) {
                clip ?: return
                for (i in 0 until clip.itemCount) {
                    val item = clip.getItemAt(i)
                    val text = sanitizeText(item.text) ?: continue
                    if (text !== item.text) {
                        runCatching { item.javaClass.getMethod("setText", CharSequence::class.java).invoke(item, text) }
                    }
                }
            }

            @Suppress("DEPRECATION")
            fun sanitizeIntent(intent: Intent?) {
                intent ?: return
                runCatching { sanitizeClip(intent.clipData) }
                runCatching {
                    val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)
                    val clean = sanitizeText(text)
                    if (clean != null && clean !== text) intent.putExtra(Intent.EXTRA_TEXT, clean)
                }
                runCatching {
                    val nested = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                    if (nested != null) sanitizeIntent(nested)
                }
            }
        }

        private object MorpheExif {
            private val tags = listOf(
                "TAG_GPS_LATITUDE", "TAG_GPS_LATITUDE_REF", "TAG_GPS_LONGITUDE", "TAG_GPS_LONGITUDE_REF",
                "TAG_GPS_ALTITUDE", "TAG_GPS_ALTITUDE_REF", "TAG_GPS_TIMESTAMP", "TAG_GPS_DATESTAMP",
                "TAG_GPS_PROCESSING_METHOD", "TAG_GPS_SPEED", "TAG_GPS_SPEED_REF", "TAG_GPS_IMG_DIRECTION",
                "TAG_GPS_IMG_DIRECTION_REF", "TAG_GPS_STATUS", "TAG_GPS_MEASURE_MODE", "TAG_GPS_DOP",
                "TAG_GPS_TRACK_REF", "TAG_GPS_TRACK", "TAG_GPS_DEST_LATITUDE", "TAG_GPS_DEST_LATITUDE_REF",
                "TAG_GPS_DEST_LONGITUDE", "TAG_GPS_DEST_LONGITUDE_REF", "TAG_GPS_DEST_BEARING",
                "TAG_GPS_DEST_BEARING_REF", "TAG_GPS_DEST_DISTANCE", "TAG_GPS_DEST_DISTANCE_REF",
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
            description = "Strips tracking query parameters from shared links, chooser payloads, clipboard text and started Intents, and removes GPS Exif attributes when ExifInterface saves metadata. XMP/IPTC and Motion Photo trailer scrubbing still need the full Morphe scrubber.",
            use = true,
        ) {
            val sanitizeIntentArg = object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    MorpheSharePrivacy.sanitizeIntent(param.args.getOrNull(0) as? Intent)
                }
            }
            val sanitizeIntentResult = object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    MorpheSharePrivacy.sanitizeIntent(param.result as? Intent)
                }
            }
            DexMethod("Landroid/content/Intent;->createChooser(Landroid/content/Intent;Ljava/lang/CharSequence;)Landroid/content/Intent;").hookMethod(object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    MorpheSharePrivacy.sanitizeIntent(param.args.getOrNull(0) as? Intent)
                }
                override fun afterHookedMethod(param: MethodHookParam) {
                    MorpheSharePrivacy.sanitizeIntent(param.result as? Intent)
                }
            })
            DexMethod("Landroid/content/Intent;->createChooser(Landroid/content/Intent;Ljava/lang/CharSequence;Landroid/content/IntentSender;)Landroid/content/Intent;").hookMethod(object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    MorpheSharePrivacy.sanitizeIntent(param.args.getOrNull(0) as? Intent)
                }
                override fun afterHookedMethod(param: MethodHookParam) {
                    MorpheSharePrivacy.sanitizeIntent(param.result as? Intent)
                }
            })
            DexMethod("Landroid/content/ClipboardManager;->setPrimaryClip(Landroid/content/ClipData;)V").hookMethod(object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    MorpheSharePrivacy.sanitizeClip(param.args.getOrNull(0) as? ClipData)
                }
            })
            for (signature in listOf(
                "Landroid/app/Activity;->startActivity(Landroid/content/Intent;)V",
                "Landroid/app/Activity;->startActivity(Landroid/content/Intent;Landroid/os/Bundle;)V",
                "Landroid/app/Activity;->startActivityForResult(Landroid/content/Intent;I)V",
                "Landroid/app/Activity;->startActivityForResult(Landroid/content/Intent;ILandroid/os/Bundle;)V",
                "Landroid/content/ContextWrapper;->startActivity(Landroid/content/Intent;)V",
                "Landroid/content/ContextWrapper;->startActivity(Landroid/content/Intent;Landroid/os/Bundle;)V",
            )) {
                runCatching { DexMethod(signature).hookMethod(sanitizeIntentArg) }
            }
            runCatching { DexMethod("Landroid/app/Activity;->startActivityForResult(Landroid/content/Intent;I)V").hookMethod(sanitizeIntentArg) }

            DexMethod("Landroid/media/ExifInterface;->saveAttributes()V").hookMethod(object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val exif = param.thisObject ?: return
                    MorpheExif.scrub(exif)
                }
            })
        }
    """.trimIndent(),

    "AMOLED dark theme" to """
        import android.app.Activity
        import android.content.res.ColorStateList
        import android.content.res.Configuration
        import android.content.res.Resources
        import android.graphics.Color
        import io.github.a092devs.nexfusion.compat.XC_MethodHook
        import io.github.a092devs.nexfusion.patch
        import org.luckypray.dexkit.wrap.DexMethod
        import java.util.concurrent.ConcurrentHashMap

        private object MorpheAmoled {
            private const val BLACK = 0xFF000000.toInt()
            private const val LOW = 0xFF121214.toInt()
            private const val CARD = 0xFF18181B.toInt()
            private const val HIGH = 0xFF222226.toInt()
            private const val HIGHEST = 0xFF2A2A2E.toInt()

            private val background = setOf(
                "gm3_legacy_sys_color_dark_background", "gm3_sys_color_dark_background", "gm3_sys_color_dark_surface",
                "gm3_sys_color_dark_surface_dim", "gm3_sys_color_dark_surface_container_lowest",
                "gm3_sys_color_dynamic_dark_background", "gm3_sys_color_dynamic_dark_surface",
                "gm3_sys_color_dynamic_dark_surface_dim", "gm3_sys_color_dynamic_dark_surface_container_lowest",
                "gm_sys_color_dark_background", "gm_sys_color_dark_surface", "google_dark_default_color_background",
                "google_dark_default_color_primary", "google_dark_default_color_primary_dark",
                "google_dark_default_color_primary_variant", "google_dark_default_color_surface",
                "google_dark_default_color_surface_variant", "m3_sys_color_dark_background", "m3_sys_color_dark_surface",
                "m3_sys_color_dark_surface_dim", "m3_sys_color_dark_surface_container_lowest",
                "m3_sys_color_dynamic_dark_background", "m3_sys_color_dynamic_dark_surface",
                "m3_sys_color_dynamic_dark_surface_dim", "m3_sys_color_dynamic_dark_surface_container_lowest",
                "settingslib_surface_dark", "sud_color_background_dark", "sud_glif_window_bg_dark_color",
                "sud_system_background_dark", "sud_system_surface_dark", "sud_system_surface_dim_dark",
                "sud_system_surface_container_lowest_dark", "background_material_dark", "design_dark_default_color_background",
                "design_dark_default_color_surface",
                "colorSurface", "colorSurfaceDim", "colorSurfaceContainerLowest", "material_grey_white_1000",
                "photos_daynight_white", "photos_pager_background_daynight_white", "photos_photoeditor_background_daynight_white",
                "photos_printingskus_common_ui_education_splash_background", "photos_printingskus_editing_background",
                "photos_printingskus_storefront_config_contentrow_alpha50", "photos_theme_activity_background",
                "photos_theme_bottom_nav_background", "sud_system_background_surface", "sud_system_surface",
            )
            private val low = setOf(
                "gm3_sys_color_dark_surface_container_low", "gm3_sys_color_dynamic_dark_surface_container_low",
                "m3_sys_color_dark_surface_container_low", "m3_sys_color_dynamic_dark_surface_container_low",
                "sud_system_surface_container_low_dark", "colorSurfaceContainerLow",
                "photos_daynight_white_elevation_1dp",
            )
            private val card = setOf(
                "cardview_dark_background", "color_surface_elevation_plus_two_dark",
                "gm3_sys_color_dark_surface_container", "gm3_sys_color_dynamic_dark_surface_container",
                "m3_sys_color_dark_surface_container", "m3_sys_color_dynamic_dark_surface_container",
                "sud_system_surface_container_dark", "colorSurfaceContainer", "photosSurface2",
                "photos_daynight_white_elevation_3dp", "settingslib_materialColorSurfaceContainer",
                "settingslib_materialColorSurfaceVariant",
            )
            private val high = setOf(
                "background_floating_material_dark", "gm3_sys_color_dark_surface_container_high",
                "gm3_sys_color_dynamic_dark_surface_container_high", "m3_sys_color_dark_surface_container_high",
                "m3_sys_color_dynamic_dark_surface_container_high", "sud_glif_v3_dialog_background_color_dark",
                "sud_system_surface_container_high_dark", "colorSurfaceContainerHigh", "colorBackgroundFloating",
                "photos_daynight_white_elevation_8dp", "settingslib_materialColorSurfaceContainerHigh",
            )
            private val highest = setOf(
                "gm3_sys_color_dark_surface_container_highest", "gm3_sys_color_dark_surface_bright",
                "gm3_sys_color_dynamic_dark_surface_container_highest", "gm3_sys_color_dynamic_dark_surface_bright",
                "m3_sys_color_dark_surface_container_highest", "m3_sys_color_dark_surface_bright",
                "m3_sys_color_dynamic_dark_surface_container_highest", "m3_sys_color_dynamic_dark_surface_bright",
                "sud_glif_edit_text_bg_dark_color", "sud_system_surface_container_highest_dark",
                "sud_system_surface_bright_dark", "colorSurfaceContainerHighest", "colorSurfaceBright",
                "photos_daynight_white_elevation_12dp", "settingslib_materialColorSurfaceContainerHighest",
            )
            private val cache = ConcurrentHashMap<Int, Int>()

            fun isNight(res: Resources): Boolean =
                (res.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

            fun color(res: Resources, id: Int): Int? {
                if (!isNight(res)) return null
                cache[id]?.let { return it }
                val name = runCatching { res.getResourceEntryName(id) }.getOrNull() ?: return null
                val mapped = when {
                    name in background -> BLACK
                    name in low -> LOW
                    name in card -> CARD
                    name in high -> HIGH
                    name in highest -> HIGHEST
                    else -> return null
                }
                cache[id] = mapped
                return mapped
            }
        }

        val AmoledDarkTheme = patch(
            name = "AMOLED dark theme",
            description = "Maps Photos' dark surface color resources (Material/Google/Sud/Photos tokens) to true-black AMOLED values at runtime while leaving light mode untouched; theme style attributes and XML-inflated backgrounds that bypass Resources.getColor keep their stock colors.",
            use = true,
        ) {
            val colorHook = object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val res = param.thisObject as? Resources ?: return
                    val id = param.args.getOrNull(0) as? Int ?: return
                    val mapped = MorpheAmoled.color(res, id) ?: return
                    param.result = mapped
                }
            }
            DexMethod("Landroid/content/res/Resources;->getColor(I)I").hookMethod(colorHook)
            DexMethod("Landroid/content/res/Resources;->getColor(ILandroid/content/res/Theme;)I").hookMethod(colorHook)
            val stateListHook = object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val res = param.thisObject as? Resources ?: return
                    val id = param.args.getOrNull(0) as? Int ?: return
                    val mapped = MorpheAmoled.color(res, id) ?: return
                    param.result = ColorStateList.valueOf(mapped)
                }
            }
            DexMethod("Landroid/content/res/Resources;->getColorStateList(I)Landroid/content/res/ColorStateList;").hookMethod(stateListHook)
            DexMethod("Landroid/content/res/Resources;->getColorStateList(ILandroid/content/res/Theme;)Landroid/content/res/ColorStateList;").hookMethod(stateListHook)

            DexMethod("Landroid/app/Activity;->onCreate(Landroid/os/Bundle;)V").hookMethod(object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val activity = param.thisObject as? Activity ?: return
                    if (!MorpheAmoled.isNight(activity.resources)) return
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
        import io.github.a092devs.nexfusion.morphe.Fingerprint
        import io.github.a092devs.nexfusion.patch

        private object MddMissingFileCallback : Fingerprint(
            strings = listOf("%s: getOnDeviceUris called on file that doesn't exist. Key = %s!"),
        )

        private object ByteSizeFeatureFactory : Fingerprint(
            parameters = listOf("I", "Ljava/lang/Object;"),
            strings = listOf("byte_size"),
        )

        val AutoDownloadAiModels = patch(
            name = "Auto-download AI models",
            description = "Keeps the MDD resilience hooks (missing model/file keys resolve to an empty failure instead of a fatal crash) and the byte-size feature guard from Morphe. Seeding the Gemini Nano / Magic Eraser model manifests and files still requires the full Morphe ModelDownloadManager hooks.",
            use = false,
        ) {
            MddMissingFileCallback.hookMethod(object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    if (param.throwable != null) {
                        param.throwable = null
                        val returnType = (param.method as? java.lang.reflect.Method)?.returnType
                        if (returnType == java.lang.Boolean.TYPE) param.result = false
                    }
                }
            })
            ByteSizeFeatureFactory.hookMethod(object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    if (param.throwable != null && param.throwable !is OutOfMemoryError) {
                        param.throwable = null
                    }
                }
            })
        }
    """.trimIndent(),

    "Story fonts & Memory carousel" to """
        import android.content.Context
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

        private object StoryFontCache {
            private val cache = java.util.concurrent.ConcurrentHashMap<String, Uri>()

            private fun appContext(): Context? = runCatching {
                val activityThread = Class.forName("android.app.ActivityThread")
                activityThread.getMethod("currentApplication").invoke(null) as? Context
            }.getOrNull()

            private fun isFontUrl(raw: String): Boolean {
                val lower = raw.lowercase()
                if (!lower.startsWith("https://")) return false
                return lower.contains(".ttf") || lower.contains(".otf") || lower.contains("font")
            }

            fun resolve(raw: String?): Uri? {
                raw ?: return null
                if (!isFontUrl(raw)) return null
                cache[raw]?.let { uri -> uri.path?.let { if (File(it).length() > 0) return uri } }
                return runCatching {
                    val conn = URL(raw).openConnection() as HttpURLConnection
                    conn.connectTimeout = 4000
                    conn.readTimeout = 6000
                    conn.instanceFollowRedirects = true
                    try {
                        if (conn.responseCode != 200) return null
                        val body = conn.inputStream.use { it.readBytes() }
                        if (body.isEmpty() || body.size > 12_000_000) return null
                        val base = appContext()?.cacheDir ?: File(System.getProperty("java.io.tmpdir") ?: "/data/local/tmp")
                        val dir = File(base, "morphe-story-fonts").apply { mkdirs() }
                        val out = File(dir, Integer.toHexString(raw.hashCode()) + ".ttf")
                        val tmp = File(dir, out.name + ".part")
                        tmp.writeBytes(body)
                        if (!tmp.renameTo(out)) { out.writeBytes(body); tmp.delete() }
                        Uri.fromFile(out).also { cache[raw] = it }
                    } finally { conn.disconnect() }
                }.getOrNull()
            }
        }

        val StoryFontsMemoryCarousel = patch(
            name = "Story fonts & Memory carousel",
            description = "Resolves missing Skottie story font URIs by downloading Google Sans and the other Google Fonts used by Morphe into the app cache; the scrapbook Memory layout/typography decoration is not reproduced.",
            use = true,
        ) {
            GoogleSansResolver.hookMethod(object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    if (param.result != null) return
                    param.result = StoryFontCache.resolve(param.args.getOrNull(0) as? String)
                }
            })
        }
    """.trimIndent(),

    "External storage & USB media scanner" to """
        import android.content.Context
        import android.content.res.AssetFileDescriptor
        import android.net.Uri
        import android.os.ParcelFileDescriptor
        import io.github.a092devs.nexfusion.compat.XC_MethodHook
        import io.github.a092devs.nexfusion.patch
        import org.luckypray.dexkit.wrap.DexMethod
        import java.io.File
        import java.io.FileInputStream

        private object MorpheExternalStorage {
            fun localFile(uri: Uri?): File? {
                if (uri == null || uri.scheme != "file") return null
                val path = uri.path ?: return null
                if (!(path.startsWith("/storage/") || path.startsWith("/mnt/media_rw/") ||
                        path.startsWith("/mnt/usb/") || path.startsWith("/mnt/media_rw/"))) return null
                val file = File(path)
                if (!file.isFile || !file.canRead()) return null
                return file
            }
        }

        val ExternalStorageUsbMediaScanner = patch(
            name = "External storage & USB media scanner",
            description = "Lets Photos open readable file:// media under /storage, /mnt/media_rw and USB mounts through ContentResolver (asset/file descriptors and input streams). The Morphe USB engine, MediaStore mirroring and SAF folder picker are not reproduced.",
            use = true,
        ) {
            DexMethod("Landroid/content/ContentResolver;->openAssetFileDescriptor(Landroid/net/Uri;Ljava/lang/String;)Landroid/content/res/AssetFileDescriptor;").hookMethod(object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val file = MorpheExternalStorage.localFile(param.args.getOrNull(0) as? Uri) ?: return
                    val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                    val stat = runCatching { pfd.statSize }.getOrDefault(0L)
                    param.result = AssetFileDescriptor(pfd, 0L, stat)
                }
            })
            DexMethod("Landroid/content/ContentResolver;->openFileDescriptor(Landroid/net/Uri;Ljava/lang/String;)Landroid/os/ParcelFileDescriptor;").hookMethod(object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val file = MorpheExternalStorage.localFile(param.args.getOrNull(0) as? Uri) ?: return
                    param.result = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                }
            })
            DexMethod("Landroid/content/ContentResolver;->openInputStream(Landroid/net/Uri;)Ljava/io/InputStream;").hookMethod(object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val file = MorpheExternalStorage.localFile(param.args.getOrNull(0) as? Uri) ?: return
                    param.result = FileInputStream(file)
                }
            })
            DexMethod("Landroid/content/ContentResolver;->openTypedAssetFileDescriptor(Landroid/net/Uri;Ljava/lang/String;Landroid/os/Bundle;)Landroid/content/res/AssetFileDescriptor;").hookMethod(object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val file = MorpheExternalStorage.localFile(param.args.getOrNull(0) as? Uri) ?: return
                    val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                    val stat = runCatching { pfd.statSize }.getOrDefault(0L)
                    param.result = AssetFileDescriptor(pfd, 0L, stat)
                }
            })
        }
    """.trimIndent(),

    "Floating tab bar" to """
        import android.content.Context
        import android.view.View
        import android.view.ViewGroup
        import android.widget.TextView
        import io.github.a092devs.nexfusion.compat.XC_MethodHook
        import io.github.a092devs.nexfusion.patch
        import org.luckypray.dexkit.wrap.DexMethod

        private object MorpheFloatingTabs {
            private val tabLabels = setOf("photos", "search", "utilities", "collections", "sharing")
            private const val PREFS = "com.google.android.apps.photos.phenotype"
            private const val KEY_MODE = "morphe_floating_bar_mode"

            fun mode(context: Context?): String {
                context ?: return "stock"
                return runCatching {
                    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_MODE, "stock") ?: "stock"
                }.getOrDefault("stock").lowercase()
            }

            private fun apply(view: View, mode: String) {
                if (view is TextView) {
                    val label = view.text?.toString()?.lowercase() ?: return
                    if (label in tabLabels) {
                        when (mode) {
                            "icon_only" -> { view.alpha = 0f; view.isEnabled = false }
                            "compact" -> {
                                view.alpha = 0.85f
                                view.textSize = minOf(view.textSize, 10f * view.resources.displayMetrics.scaledDensity)
                            }
                        }
                    }
                    return
                }
                if (view is ViewGroup) for (i in 0 until view.childCount) apply(view.getChildAt(i), mode)
            }

            fun applyTo(view: View) {
                val mode = mode(view.context)
                if (mode != "compact" && mode != "icon_only") return
                apply(view, mode)
            }
        }

        val FloatingTabBar = patch(
            name = "Floating tab bar",
            description = "Reads Morphe's morphe_floating_bar_mode preference and applies the Compact (smaller labels) or Minimal (icon-only) tab styling during FloatingTabBarLayout measuring. The stock enum-driven layout switch is not injected into onMeasure.",
            use = true,
        ) {
            DexMethod("Lcom/google/android/apps/photos/tabbar/FloatingTabBarLayout;->onMeasure(II)V").hookMethod(object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val view = param.thisObject as? View ?: return
                    runCatching { MorpheFloatingTabs.applyTo(view) }
                }
            })
        }
    """.trimIndent(),

    "Phenotype flag manager" to """
        import android.content.Context
        import io.github.a092devs.nexfusion.compat.XC_MethodHook
        import io.github.a092devs.nexfusion.patch
        import org.luckypray.dexkit.wrap.DexMethod

        private object MorphePhenotype {
            fun applyCuratedPresets(context: Context?) {
                context ?: return
                runCatching {
                    val prefs = context.getSharedPreferences("morphe_settings", Context.MODE_PRIVATE)
                    if (!prefs.getBoolean("morphe_apply_curated_presets", true)) return
                    // Verified editor flag from the upstream curated Editor preset.
                    prefs.edit().putBoolean("morphe_phenotype_override_quantum_gm_ic_edit_vd_theme", true).apply()
                }
            }
        }

        val PhenotypeFlagManager = patch(
            name = "Phenotype flag manager",
            description = "Overrides the verified Photos editor Phenotype flag (quantum_gm_ic_edit_vd_theme) on preference reads and records the curated-preset preference at activity start. The in-app flag browser and remaining curated flag bundles from Morphe are not bundled.",
            use = true,
        ) {
            DexMethod("Landroid/app/SharedPreferencesImpl;->getBoolean(Ljava/lang/String;Z)Z").hookMethod(object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val key = param.args.getOrNull(0) as? String ?: return
                    if (key.contains("quantum_gm_ic_edit_vd_theme", ignoreCase = true)) param.result = true
                }
            })
            DexMethod("Landroid/app/Activity;->onCreate(Landroid/os/Bundle;)V").hookMethod(object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val activity = param.thisObject as? android.app.Activity ?: return
                    MorphePhenotype.applyCuratedPresets(activity.applicationContext)
                }
            })
        }
    """.trimIndent(),

    "Morphe settings" to """
        import android.app.Activity
        import android.app.AlertDialog
        import android.content.Context
        import android.view.KeyEvent
        import io.github.a092devs.nexfusion.compat.XC_MethodHook
        import io.github.a092devs.nexfusion.patch
        import org.luckypray.dexkit.wrap.DexMethod

        private object MorpheSettingsDialog {
            private const val PREFS = "morphe_settings"

            fun show(activity: Activity) {
                val prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                val options = arrayOf(
                    "Hide camera in timeline",
                    "Compact floating tab bar",
                    "Minimal (icon-only) floating tab bar",
                    "Scrub EXIF on save",
                )
                val checked = booleanArrayOf(
                    prefs.getBoolean("morphe_hide_camera_in_timeline", false),
                    prefs.getString("morphe_floating_bar_mode", "stock") == "compact",
                    prefs.getString("morphe_floating_bar_mode", "stock") == "icon_only",
                    prefs.getBoolean("morphe_scrub_exif", true),
                )
                AlertDialog.Builder(activity)
                    .setTitle("Morphe settings")
                    .setMultiChoiceItems(options, checked) { _, which, value ->
                        when (which) {
                            0 -> prefs.edit().putBoolean("morphe_hide_camera_in_timeline", value).apply()
                            1 -> prefs.edit().putString("morphe_floating_bar_mode", if (value) "compact" else "stock").apply()
                            2 -> prefs.edit().putString("morphe_floating_bar_mode", if (value) "icon_only" else "stock").apply()
                            3 -> prefs.edit().putBoolean("morphe_scrub_exif", value).apply()
                        }
                    }
                    .setPositiveButton("Close", null)
                    .show()
            }
        }

        val MorpheSettings = patch(
            name = "Morphe settings",
            description = "Runtime Morphe preferences dialog opened by a long-press of Volume Down and backed by the morphe_settings shared preferences; the full in-app Morphe Settings hub inside Photos Settings is not reproduced.",
            use = true,
        ) {
            DexMethod("Landroid/app/Activity;->dispatchKeyEvent(Landroid/view/KeyEvent;)Z").hookMethod(object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val activity = param.thisObject as? Activity ?: return
                    val event = param.args.getOrNull(0) as? KeyEvent ?: return
                    if (event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN && event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 3) {
                        MorpheSettingsDialog.show(activity)
                        param.result = true
                    }
                }
            })
        }
    """.trimIndent(),

    "Google Photos toolkit" to """
        import android.app.Activity
        import android.app.AlertDialog
        import android.view.KeyEvent
        import io.github.a092devs.nexfusion.compat.XC_MethodHook
        import io.github.a092devs.nexfusion.patch
        import org.luckypray.dexkit.wrap.DexMethod
        import java.io.File

        private object MorpheToolkitDialog {
            private fun dirSize(file: File?): Long {
                file ?: return 0L
                if (!file.exists()) return 0L
                var total = 0L
                file.walkTopDown().forEach { if (it.isFile) total += it.length() }
                return total
            }

            private fun human(bytes: Long): String = when {
                bytes >= 1_048_576 -> String.format(java.util.Locale.US, "%.1f MB", bytes / 1_048_576.0)
                bytes >= 1024 -> String.format(java.util.Locale.US, "%.1f KB", bytes / 1024.0)
                else -> "${'$'}bytes B"
            }

            fun show(activity: Activity) {
                val cache = dirSize(activity.cacheDir)
                val codeCache = dirSize(activity.codeCacheDir)
                val message = "Photos cache: ${'$'}{human(cache)}\nCode cache: ${'$'}{human(codeCache)}\n\n" +
                    "Runtime ports active: share link privacy, EXIF GPS scrub, dark AMOLED colors, external file reads, Phenotype editor flag and timeline filter.\n" +
                    "Native Media Toolkit workers, Safe Offload, Storage Cleaner and Batch Export Queue are not reproduced by this runtime bundle."
                AlertDialog.Builder(activity)
                    .setTitle("Google Photos toolkit")
                    .setMessage(message)
                    .setPositiveButton("OK", null)
                    .show()
            }
        }

        val GooglePhotosToolkit = patch(
            name = "Google Photos toolkit",
            description = "Runtime toolkit status dialog on a long-press of Volume Up showing cache sizes and active runtime ports; the native Media Toolkit, Safe Offload, Storage Cleaner and Batch Export Queue are not reproduced.",
            use = true,
        ) {
            DexMethod("Landroid/app/Activity;->dispatchKeyEvent(Landroid/view/KeyEvent;)Z").hookMethod(object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val activity = param.thisObject as? Activity ?: return
                    val event = param.args.getOrNull(0) as? KeyEvent ?: return
                    if (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP && event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 3) {
                        MorpheToolkitDialog.show(activity)
                        param.result = true
                    }
                }
            })
        }
    """.trimIndent(),

    "Restore Made for You & creation downloads" to """
        import io.github.a092devs.nexfusion.compat.XC_MethodHook
        import io.github.a092devs.nexfusion.morphe.Fingerprint
        import io.github.a092devs.nexfusion.patch

        private object BackupEligibilityQuery : Fingerprint(
            returnType = "Ljava/lang/String;",
            strings = listOf(" OR backup_folders.bucket_id IS NOT NULL "),
        )

        val RestoreMadeForYouCreationDownloads = patch(
            name = "Restore Made for You & creation downloads",
            description = "Decouples backup-folder eligibility from the Camera query so Made for You / creation rows are not suppressed; the local creation export queue and downloader UI from Morphe are not bundled.",
            use = true,
        ) {
            BackupEligibilityQuery.hookMethod(object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val sql = param.result as? String ?: return
                    param.result = sql.replace(" OR backup_folders.bucket_id IS NOT NULL ", " ")
                }
            })
        }
    """.trimIndent(),

    "Timeline folder filter" to """
        import android.app.Activity
        import android.content.Context
        import io.github.a092devs.nexfusion.compat.XC_MethodHook
        import io.github.a092devs.nexfusion.morphe.Fingerprint
        import io.github.a092devs.nexfusion.patch
        import org.luckypray.dexkit.wrap.DexMethod

        private object MorpheTimelineFilter {
            @Volatile private var hideCamera = false
            @Volatile private var excludeMode = false
            @Volatile private var hiddenBuckets: Set<String> = emptySet()

            fun load(context: Context) {
                runCatching {
                    val prefs = context.getSharedPreferences("morphe_settings", Context.MODE_PRIVATE)
                    hideCamera = prefs.getBoolean("morphe_hide_camera_in_timeline", false)
                    excludeMode = prefs.getBoolean("morphe_timeline_exclude_mode", false)
                    hiddenBuckets = prefs.getStringSet("morphe_hidden_timeline_buckets", emptySet()) ?: emptySet()
                }
            }

            fun rewrite(sql: String): String {
                if (sql.isEmpty()) return sql
                if (sql.contains("bucket_id IN (") || sql.contains("bucket_id =")) return sql
                var out = sql
                if (hideCamera) {
                    out = out.replace("local_media.in_camera_folder = 1", "local_media.in_camera_folder = -1")
                    out = out.replace("local_media.in_camera_folder=1", "local_media.in_camera_folder=-1")
                    out = out.replace("+local_in_camera_folder = 1", "+local_in_camera_folder = -1")
                    out = out.replace("+local_in_camera_folder=1", "+local_in_camera_folder=-1")
                    out = out.replace("in_camera_folder = 0", "in_camera_folder = -1")
                    out = out.replace("in_camera_folder=0", "in_camera_folder=-1")
                }
                if (excludeMode && hiddenBuckets.isNotEmpty()) {
                    val csv = hiddenBuckets.joinToString(",") { "'" + it.replace("'", "''") + "'" }
                    out = out.replace(
                        "AND (media.trash_timestamp IS NULL OR media.trash_timestamp = 0)",
                        "AND (media.trash_timestamp IS NULL OR media.trash_timestamp = 0) AND media.dedup_key NOT IN (SELECT dedup_key FROM local_media WHERE bucket_id IN (${'$'}csv))",
                    )
                }
                return out
            }
        }

        private object TimelineQueryBuilder : Fingerprint(
            returnType = "Ljava/lang/String;",
            strings = listOf(" OR (has_local = 1 AND in_camera_folder = 0)"),
        )

        val TimelineFolderFilter = patch(
            name = "Timeline folder filter",
            description = "Intercepts the compiled timeline SQL and rewrites camera-folder clauses when morphe_hide_camera_in_timeline is set, and applies the Morphe blocklist (morphe_timeline_exclude_mode / morphe_hidden_timeline_buckets). The Morphe custom-folder picker UI is not reproduced.",
            use = true,
        ) {
            DexMethod("Landroid/app/Activity;->onCreate(Landroid/os/Bundle;)V").hookMethod(object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val activity = param.thisObject as? Activity ?: return
                    MorpheTimelineFilter.load(activity.applicationContext)
                }
            })
            DexMethod("Landroid/content/SharedPreferencesImpl;->getBoolean(Ljava/lang/String;Z)Z").hookMethod(object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    if (param.args.getOrNull(0) == "morphe_hide_camera_in_timeline") {
                        MorpheTimelineFilter.load(
                            runCatching {
                                Class.forName("android.app.ActivityThread").getMethod("currentApplication").invoke(null) as Context
                            }.getOrNull() ?: return,
                        )
                    }
                }
            })
            TimelineQueryBuilder.hookMethod(object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val sql = param.result as? String ?: return
                    param.result = MorpheTimelineFilter.rewrite(sql)
                }
            })
        }
    """.trimIndent(),
)
