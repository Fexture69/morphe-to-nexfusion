package io.github.a092devs.morphe2nexfusion.generator

/**
 * Extension-backed ports for privacy, spoof and USB storage patches.
 * Calls the bundled app.morphe.extension.* entry points directly; BundleBuilder generates
 * initMorpheExtension / markPatchIncluded / forceStaticReturn into the same patch package.
 */
internal val googlePhotosExtPorts2: Map<String, String> = mapOf(

    "Share privacy & EXIF scrubber" to """
        import android.app.Activity
        import android.content.ClipData
        import android.content.ClipboardManager
        import android.content.Context
        import android.content.ContextWrapper
        import android.content.Intent
        import android.content.IntentSender
        import android.os.Bundle
        import io.github.a092devs.nexfusion.compat.XC_MethodHook
        import io.github.a092devs.nexfusion.compat.XposedHelpers
        import io.github.a092devs.nexfusion.patch
        import org.luckypray.dexkit.wrap.DexMethod

        private object MorphePrivacyState {
            val inClipboard = ThreadLocal<Boolean>()
            private val gpsTags = listOf(
                "TAG_GPS_LATITUDE", "TAG_GPS_LATITUDE_REF", "TAG_GPS_LONGITUDE", "TAG_GPS_LONGITUDE_REF",
                "TAG_GPS_ALTITUDE", "TAG_GPS_ALTITUDE_REF", "TAG_GPS_TIMESTAMP", "TAG_GPS_DATESTAMP",
                "TAG_GPS_PROCESSING_METHOD", "TAG_GPS_SPEED", "TAG_GPS_SPEED_REF", "TAG_GPS_IMG_DIRECTION",
                "TAG_GPS_IMG_DIRECTION_REF", "TAG_GPS_STATUS", "TAG_GPS_MEASURE_MODE", "TAG_GPS_DOP",
                "TAG_GPS_TRACK_REF", "TAG_GPS_TRACK", "TAG_GPS_DEST_LATITUDE", "TAG_GPS_DEST_LATITUDE_REF",
                "TAG_GPS_DEST_LONGITUDE", "TAG_GPS_DEST_LONGITUDE_REF", "TAG_GPS_DEST_BEARING",
                "TAG_GPS_DEST_BEARING_REF", "TAG_GPS_DEST_DISTANCE", "TAG_GPS_DEST_DISTANCE_REF",
            )

            fun scrubExif(exif: Any) {
                val cls = exif.javaClass
                for (name in gpsTags) {
                    runCatching {
                        val tag = cls.getField(name).get(null) as String
                        XposedHelpers.callMethod(exif, "setAttribute", tag, null)
                    }
                }
            }
        }

        val SharePrivacyExifScrubber = patch(
            name = "Share privacy & EXIF scrubber",
            description = "Calls the bundled SharePrivacyHook/PrivacyShieldHelper extension: forces the patch-included override, initializes the extension on Application/HomeActivity start, registers PrivacyShieldHelper lifecycle and window shield hooks on HomeActivity, routes Intent.createChooser and Activity/ContextWrapper.startActivity/startActivityForResult through SharePrivacyHook.sanitizeOutgoingIntent/sanitizeIntentInPlace, routes ClipboardManager.setPrimaryClip through SharePrivacyHook.setPrimaryClip/sanitizeClipData (link stripping + content-URI EXIF scrubbing via CleanShareScrubber.scrubJpeg), and clears GPS Exif tags before ExifInterface.saveAttributes. Limitations: the build-time manifest entries (USE_BIOMETRIC permission and the app.morphe.extension.shared.patches.privacy.CleanShareProvider provider) cannot be added at runtime, so scrubbed content:// share URIs cannot be resolved by receiving apps and biometric app-lock permission checks may fail; the build-time callsite rewrite that injects the hooks into every app call site is approximated by framework hooks (other startActivity overloads, custom link-copy helpers and sanitizeSharedUrl callsites are not covered).",
            use = true,
        ) {
            runCatching { app.morphe.extension.shared.patches.privacy.SharePrivacyHook.setTestPatchIncludedOverride(true) }
            markPatchIncluded("app.morphe.extension.shared.patches.privacy.SharePrivacyHook")

            runCatching {
                DexMethod("Lcom/google/android/apps/photos/PhotosRoot_Application;->onCreate()V").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val context = param.thisObject as? Context ?: return
                        initMorpheExtension(context)
                        runCatching { app.morphe.extension.shared.patches.privacy.SharePrivacyHook.setTestPatchIncludedOverride(true) }
                    }
                })
            }

            runCatching {
                DexMethod("Lcom/google/android/apps/photos/home/HomeActivity;->onCreate(Landroid/os/Bundle;)V").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val activity = param.thisObject as? Activity ?: return
                        initMorpheExtension(activity.applicationContext)
                        runCatching {
                            app.morphe.extension.shared.patches.privacy.SharePrivacyHook.setTestPatchIncludedOverride(true)
                        }
                        runCatching {
                            app.morphe.extension.shared.patches.privacy.PrivacyShieldHelper.ensureLifecycleRegistered(activity)
                        }
                        runCatching {
                            app.morphe.extension.shared.patches.privacy.PrivacyShieldHelper.onHomeCreated(activity)
                        }
                    }
                })
            }

            runCatching {
                DexMethod("Lcom/google/android/apps/photos/home/HomeActivity;->onResume()V").hookMethod(object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val activity = param.thisObject as? Activity ?: return
                        runCatching {
                            app.morphe.extension.shared.patches.privacy.PrivacyShieldHelper.onHomeResumed(activity)
                        }
                    }
                })
            }

            runCatching {
                DexMethod("Lcom/google/android/apps/photos/home/HomeActivity;->onPause()V").hookMethod(object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        runCatching {
                            app.morphe.extension.shared.patches.privacy.PrivacyShieldHelper.onHomePaused()
                        }
                    }
                })
            }

            val chooserHook = object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val intent = param.args.getOrNull(0) as? Intent ?: return
                    runCatching {
                        app.morphe.extension.shared.patches.privacy.SharePrivacyHook.sanitizeOutgoingIntent(null, intent)
                    }
                }
            }
            runCatching {
                DexMethod("Landroid/content/Intent;->createChooser(Landroid/content/Intent;Ljava/lang/CharSequence;)Landroid/content/Intent;").hookMethod(chooserHook)
            }
            runCatching {
                DexMethod("Landroid/content/Intent;->createChooser(Landroid/content/Intent;Ljava/lang/CharSequence;Landroid/content/IntentSender;)Landroid/content/Intent;").hookMethod(chooserHook)
            }

            runCatching {
                DexMethod("Landroid/content/ClipboardManager;->setPrimaryClip(Landroid/content/ClipData;)V").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        if (MorphePrivacyState.inClipboard.get() == true) return
                        val mgr = param.thisObject as? ClipboardManager ?: return
                        val clip = param.args.getOrNull(0) as? ClipData ?: return
                        MorphePrivacyState.inClipboard.set(true)
                        try {
                            app.morphe.extension.shared.patches.privacy.SharePrivacyHook.setPrimaryClip(mgr, clip)
                            param.result = null
                        } catch (_: Throwable) {
                            // Let the stock clipboard call proceed if scrubbing failed.
                        } finally {
                            MorphePrivacyState.inClipboard.remove()
                        }
                    }
                })
            }
            runCatching {
                DexMethod("Landroid/content/ClipboardManager;->setPrimaryClip(Landroid/content/ClipData;I)V").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val clip = param.args.getOrNull(0) as? ClipData ?: return
                        val sanitized = runCatching {
                            app.morphe.extension.shared.patches.privacy.SharePrivacyHook.sanitizeClipData(clip)
                        }.getOrNull() ?: return
                        param.args[0] = sanitized
                    }
                })
            }

            val startActivityHook = object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val intent = param.args.getOrNull(0) as? Intent ?: return
                    runCatching {
                        app.morphe.extension.shared.patches.privacy.SharePrivacyHook.sanitizeIntentInPlace(intent)
                    }
                }
            }
            for (signature in listOf(
                "Landroid/app/Activity;->startActivity(Landroid/content/Intent;)V",
                "Landroid/app/Activity;->startActivity(Landroid/content/Intent;Landroid/os/Bundle;)V",
                "Landroid/app/Activity;->startActivityForResult(Landroid/content/Intent;I)V",
                "Landroid/app/Activity;->startActivityForResult(Landroid/content/Intent;ILandroid/os/Bundle;)V",
                "Landroid/content/ContextWrapper;->startActivity(Landroid/content/Intent;)V",
                "Landroid/content/ContextWrapper;->startActivity(Landroid/content/Intent;Landroid/os/Bundle;)V",
            )) {
                runCatching { DexMethod(signature).hookMethod(startActivityHook) }
            }

            runCatching {
                DexMethod("Landroid/media/ExifInterface;->saveAttributes()V").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val exif = param.thisObject ?: return
                        MorphePrivacyState.scrubExif(exif)
                    }
                })
            }
        }
    """.trimIndent(),

    "Spoof features" to """
        import android.app.Activity
        import android.content.Context
        import android.os.Build
        import io.github.a092devs.nexfusion.compat.XC_MethodHook
        import io.github.a092devs.nexfusion.compat.XposedHelpers
        import io.github.a092devs.nexfusion.patch
        import org.luckypray.dexkit.wrap.DexMethod
        import java.lang.reflect.Field

        private object MorpheSpoofState {
            private val inExynosSetInteger = ThreadLocal<Boolean>()

            val spoofedPropertyKeys = setOf(
                "ro.product.model",
                "ro.product.model_for_attestation",
                "ro.product.device",
                "ro.product.device_for_attestation",
                "ro.product.name",
                "ro.product.name_for_attestation",
                "ro.product.brand",
                "ro.product.manufacturer",
                "ro.build.fingerprint",
            )

            private val aiCallerMarkers = listOf(
                "/photoeditor", "/editing/", "/eraser/", "/sky/", "/fondue/", "/udon/", "/nixie/",
            )

            fun isPixelFeatureString(feature: String): Boolean =
                feature.equals("com.google.android.apps.photos.NEXUS_PRELOAD", ignoreCase = true) ||
                    feature.startsWith("com.google.android.feature.PIXEL_") ||
                    feature.startsWith("com.google.android.apps.photos.PIXEL_")

            fun isAiCaller(): Boolean {
                val frames = runCatching { Thread.currentThread().stackTrace }.getOrDefault(emptyArray())
                for (frame in frames) {
                    val raw = frame.className ?: continue
                    if (!raw.startsWith("com.google.android.apps.photos")) continue
                    val type = raw.replace('.', '/')
                    if (type.contains("/backup/") || type.contains("/upload/") || type.contains("/quota/")) continue
                    if (aiCallerMarkers.any { type.contains(it) }) return true
                }
                return false
            }

            fun resolveFeature(feature: String): String =
                if (isAiCaller()) {
                    app.morphe.extension.shared.patches.DeviceSpoofHelper.resolveAiSystemFeature(feature)
                } else {
                    app.morphe.extension.shared.patches.DeviceSpoofHelper.resolveSystemFeature(feature)
                }

            fun enterExynos() {
                inExynosSetInteger.set(true)
            }

            fun exitExynos() {
                inExynosSetInteger.remove()
            }

            fun isInExynos(): Boolean = inExynosSetInteger.get() == true

            fun applyBuildFields() {
                runCatching { app.morphe.extension.shared.patches.DeviceSpoofHelper.applyBuildSpoof() }
                val values = mapOf(
                    "BRAND" to app.morphe.extension.shared.patches.DeviceSpoofHelper.getBrand(),
                    "MANUFACTURER" to app.morphe.extension.shared.patches.DeviceSpoofHelper.getManufacturer(),
                    "DEVICE" to app.morphe.extension.shared.patches.DeviceSpoofHelper.getDevice(),
                    "PRODUCT" to app.morphe.extension.shared.patches.DeviceSpoofHelper.getProduct(),
                    "MODEL" to app.morphe.extension.shared.patches.DeviceSpoofHelper.getModel(),
                    "FINGERPRINT" to app.morphe.extension.shared.patches.DeviceSpoofHelper.getFingerprint(),
                )
                val buildClass = Build::class.java
                val unsafeTriple = runCatching {
                    val unsafeClass = Class.forName("sun.misc.Unsafe")
                    val unsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
                    val staticFieldBase = unsafeClass.getMethod("staticFieldBase", Field::class.java)
                    val staticFieldOffset = unsafeClass.getMethod("staticFieldOffset", Field::class.java)
                    val putObject = unsafeClass.getMethod("putObject", Any::class.java, Long::class.javaPrimitiveType, Any::class.java)
                    Triple(unsafe, Triple(staticFieldBase, staticFieldOffset, putObject), true)
                }.getOrNull()

                for ((key, value) in values) {
                    val fieldValue = value ?: continue
                    if (unsafeTriple != null) {
                        runCatching {
                            val (unsafe, methods, _) = unsafeTriple
                            val (staticFieldBase, staticFieldOffset, putObject) = methods
                            val field = buildClass.getDeclaredField(key)
                            val base = staticFieldBase.invoke(unsafe, field)
                            val offset = staticFieldOffset.invoke(unsafe, field) as Long
                            putObject.invoke(unsafe, base, offset, fieldValue)
                        }.onFailure {
                            runCatching { XposedHelpers.setStaticObjectField(buildClass, key, fieldValue) }
                        }
                    } else {
                        runCatching { XposedHelpers.setStaticObjectField(buildClass, key, fieldValue) }
                    }
                }
            }
        }

        val SpoofFeatures = patch(
            name = "Spoof features",
            description = "Calls the bundled DeviceSpoofHelper/ExynosVideoFix extension: forces the patch-included override, initializes the extension and DeviceSpoofHelper on Application/HomeActivity start, applies Build field spoofs from DeviceSpoofHelper getters through DeviceSpoofHelper.applyBuildSpoof plus a sun.misc.Unsafe/XposedHelpers fallback, routes SystemProperties.get for the nine spoofed Pixel keys through DeviceSpoofHelper.getSystemProperty, routes AndroidPackageManager.hasSystemFeature(hardware.telephony) through DeviceSpoofHelper.shouldShowQualitySelector, resolves dynamic NEXUS_PRELOAD/PIXEL_* feature strings through resolveSystemFeature/resolveAiSystemFeature (AI caller chosen from the runtime stack trace), appends DeviceSpoofHelper.getEnhancedQualityDescriptions to the three Backup Quality description resources, and redirects MediaFormat.setInteger through ExynosVideoFix.setInteger. Limitations: the build-time smali SGET->getter replacement in API 31+ cannot be reproduced (Unsafe field writes are best-effort and may not affect inlined/readonly reads), the per-callsite Composer quality-option card insertion cannot be reproduced so DeviceSpoofHelper.isQualityOptionEnabled is not enforced and option cards are not disabled/labeled, ConfirmReuploadDialogFragment suppression and per-callsite SystemProperties/AI bytecode transforms are approximated by the global hooks above, and the upstream default-profile patch option is fixed to the extension default (auto).",
            use = true,
        ) {
            runCatching { app.morphe.extension.shared.patches.DeviceSpoofHelper.setTestPatchIncludedOverride(true) }
            markPatchIncluded("app.morphe.extension.shared.patches.DeviceSpoofHelper")
            runCatching { MorpheSpoofState.applyBuildFields() }

            runCatching {
                DexMethod("Lcom/google/android/apps/photos/PhotosRoot_Application;->onCreate()V").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val context = param.thisObject as? Context ?: return
                        initMorpheExtension(context)
                        runCatching { app.morphe.extension.shared.patches.DeviceSpoofHelper.setTestPatchIncludedOverride(true) }
                        runCatching { app.morphe.extension.shared.patches.DeviceSpoofHelper.init(context) }
                        MorpheSpoofState.applyBuildFields()
                    }
                })
            }

            runCatching {
                DexMethod("Lcom/google/android/apps/photos/home/HomeActivity;->onCreate(Landroid/os/Bundle;)V").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val activity = param.thisObject as? Activity ?: return
                        initMorpheExtension(activity.applicationContext)
                        runCatching { app.morphe.extension.shared.patches.DeviceSpoofHelper.init(activity.applicationContext) }
                        MorpheSpoofState.applyBuildFields()
                    }
                })
            }

            runCatching {
                DexMethod("Lcom/google/android/apps/photos/home/HomeActivity;->onResume()V").hookMethod(object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        MorpheSpoofState.applyBuildFields()
                    }
                })
            }

            runCatching {
                DexMethod("Landroid/os/SystemProperties;->get(Ljava/lang/String;)Ljava/lang/String;").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val key = param.args.getOrNull(0) as? String ?: return
                        if (key !in MorpheSpoofState.spoofedPropertyKeys) return
                        val resolved = runCatching {
                            app.morphe.extension.shared.patches.DeviceSpoofHelper.getSystemProperty(key)
                        }.getOrNull()
                        if (resolved != null) param.result = resolved
                    }
                })
            }
            runCatching {
                DexMethod("Landroid/os/SystemProperties;->get(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val key = param.args.getOrNull(0) as? String ?: return
                        if (key !in MorpheSpoofState.spoofedPropertyKeys) return
                        val original = param.args.getOrNull(1) as? String ?: ""
                        val resolved = runCatching {
                            app.morphe.extension.shared.patches.DeviceSpoofHelper.getSystemProperty(key, original)
                        }.getOrNull()
                        if (resolved != null) param.result = resolved
                    }
                })
            }

            val featureHook = object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val feature = param.args.getOrNull(0) as? String ?: return
                    if (!MorpheSpoofState.isPixelFeatureString(feature)) return
                    val resolved = runCatching { MorpheSpoofState.resolveFeature(feature) }.getOrNull() ?: return
                    param.args[0] = resolved
                }

                override fun afterHookedMethod(param: MethodHookParam) {
                    val feature = param.args.getOrNull(0) as? String ?: return
                    if (feature != "android.hardware.telephony") return
                    val original = param.result as? Boolean ?: return
                    val resolved = runCatching {
                        app.morphe.extension.shared.patches.DeviceSpoofHelper.shouldShowQualitySelector(original)
                    }.getOrNull() ?: return
                    param.result = resolved
                }
            }
            runCatching {
                DexMethod("Landroid/app/ApplicationPackageManager;->hasSystemFeature(Ljava/lang/String;)Z").hookMethod(featureHook)
            }
            runCatching {
                DexMethod("Landroid/app/ApplicationPackageManager;->hasSystemFeature(Ljava/lang/String;I)Z").hookMethod(featureHook)
            }

            val qualityResourceTypes = mapOf(
                "photos_backup_settings_quality_oq_desc" to 0,
                "photos_devicesetup_basicstoragepolicy_impl_high_quality_photo_resolution" to 1,
                "photos_devicesetup_basicstoragepolicy_impl_basic_quality_photo_resolution" to 2,
            )
            runCatching {
                DexMethod("Landroid/content/res/Resources;->getString(I)Ljava/lang/String;").hookMethod(object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val res = param.thisObject as? android.content.res.Resources ?: return
                        val id = param.args.getOrNull(0) as? Int ?: return
                        val entry = runCatching { res.getResourceEntryName(id) }.getOrNull() ?: return
                        val qualityType = qualityResourceTypes[entry] ?: return
                        val original = param.result as? String ?: return
                        val enhanced = runCatching {
                            app.morphe.extension.shared.patches.DeviceSpoofHelper.getEnhancedQualityDescriptions(qualityType, listOf(original))
                        }.getOrNull() ?: return
                        if (enhanced.isNotEmpty()) param.result = enhanced.joinToString("\n")
                    }
                })
            }

            runCatching {
                DexMethod("Landroid/media/MediaFormat;->setInteger(Ljava/lang/String;I)V").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        if (MorpheSpoofState.isInExynos()) return
                        val format = param.thisObject as? android.media.MediaFormat ?: return
                        val key = param.args.getOrNull(0) as? String ?: return
                        val value = param.args.getOrNull(1) as? Int ?: return
                        MorpheSpoofState.enterExynos()
                        try {
                            app.morphe.extension.shared.patches.ExynosVideoFix.setInteger(format, key, value)
                            param.result = null
                        } finally {
                            MorpheSpoofState.exitExynos()
                        }
                    }
                })
            }
        }
    """.trimIndent(),

    "External storage & USB media scanner" to """
        import android.app.Activity
        import android.content.ContentResolver
        import android.content.Context
        import android.content.ContextWrapper
        import android.net.Uri
        import android.os.Bundle
        import android.os.CancellationSignal
        import io.github.a092devs.nexfusion.compat.XC_MethodHook
        import io.github.a092devs.nexfusion.morphe.Fingerprint
        import io.github.a092devs.nexfusion.patch
        import org.luckypray.dexkit.query.enums.StringMatchType
        import org.luckypray.dexkit.wrap.DexMethod

        private object MorpheUsbGuard {
            fun <T> callInternal(block: () -> T): T {
                app.morphe.extension.gphotos.usbscanner.UsbMediaStoreBridge.enterInternalQuery()
                return try {
                    block()
                } finally {
                    app.morphe.extension.gphotos.usbscanner.UsbMediaStoreBridge.exitInternalQuery()
                }
            }
        }

        private object MorpheDeviceFoldersSql : Fingerprint(
            returnType = "Ljava/lang/String;",
            custom = { usingStrings(listOf("JOIN local_media LatestItem"), StringMatchType.Contains) },
        )

        private object MorpheFingerprintScannerA : Fingerprint(
            returnType = "V",
            parameters = listOf("Landroid/net/Uri;", "L", "Landroid/content/ContentValues;"),
            strings = listOf("Failed to open input stream for fingerprinting, uri=%s"),
        )

        private object MorpheFingerprintScannerB : Fingerprint(
            returnType = "V",
            parameters = listOf("Landroid/net/Uri;", "L", "Landroid/content/ContentValues;"),
            strings = listOf("0-byte file found"),
        )

        private object MorpheOnDemandFingerprint : Fingerprint(
            strings = listOf("Rescanning %s because of null fingerprint requested."),
        )

        val ExternalStorageUsbMediaScanner = patch(
            name = "External storage & USB media scanner",
            description = "Calls the bundled UsbMediaStoreBridge/UsbScannerConfig extension: forces the patch-included config override, initializes the extension and UsbMediaStoreBridge.init on Application/HomeActivity start, calls UsbMediaStoreBridge.onActivityStarted on HomeActivity.onStart, redirects ContentResolver query (5/6-arg and Bundle), openInputStream, openFileDescriptor, openAssetFileDescriptor, openTypedAssetFileDescriptor and getType through the bridge with its enterInternalQuery/exitInternalQuery guard, routes media checkSelfPermission results through UsbMediaStoreBridge.checkMediaReadPermission, rewrites the device-folders SQL return through UsbMediaStoreBridge.optimizeDeviceFoldersSql, wraps the FingerprintScanner method with tryPopulateCachedFingerprint/onFingerprintComputed, and wraps the on-demand rescan method with enterOnDemandFingerprint/exitOnDemandFingerprint. Limitations: the build-time manifest entries (MANAGE_EXTERNAL_STORAGE permission and the UsbScannerActivity declaration) cannot be added at runtime, so the SAF folder picker UI is unavailable and filesystem scans outside SAF grants may be limited; build-time callsite transforms for resolveFingerprintPath (TextUtils.isEmpty path rewrite), resolveFileLength (File.length rewrite in AllPhotosScan), the 200MB (209715200L) literal bypass (option defaults stay at isBypass200MbLimitDefault=true in the extension, but DEX constants are unchanged), supplied customScanRoots/alwaysMirror options (runtime prefs in morphe_usb_media_scanner_prefs still apply), and the private ContentResolverWrapper read-permission method rewrite (approximated via ContextWrapper.checkSelfPermission) are not reproduced.",
            use = true,
        ) {
            runCatching {
                markPatchIncluded("app.morphe.extension.gphotos.usbscanner.UsbScannerConfig")
            }

            runCatching {
                DexMethod("Lcom/google/android/apps/photos/PhotosRoot_Application;->onCreate()V").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val context = param.thisObject as? Context ?: return
                        initMorpheExtension(context)
                        runCatching { app.morphe.extension.gphotos.usbscanner.UsbMediaStoreBridge.init(context) }
                    }
                })
            }

            runCatching {
                DexMethod("Lcom/google/android/apps/photos/home/HomeActivity;->onCreate(Landroid/os/Bundle;)V").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val activity = param.thisObject as? Activity ?: return
                        initMorpheExtension(activity.applicationContext)
                        runCatching { app.morphe.extension.gphotos.usbscanner.UsbMediaStoreBridge.init(activity.applicationContext) }
                    }
                })
            }

            val onStartHook = object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val activity = param.thisObject as? Activity ?: return
                    runCatching { app.morphe.extension.gphotos.usbscanner.UsbMediaStoreBridge.onActivityStarted(activity) }
                }
            }
            val onStartHooked = runCatching {
                DexMethod("Lcom/google/android/apps/photos/home/HomeActivity;->onStart()V").hookMethod(onStartHook)
            }.isSuccess
            if (!onStartHooked) {
                runCatching {
                    DexMethod("Lcom/google/android/apps/photos/home/HomeActivity;->onResume()V").hookMethod(onStartHook)
                }
            }

            runCatching {
                DexMethod("Landroid/content/ContextWrapper;->checkSelfPermission(Ljava/lang/String;)I").hookMethod(object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val perm = param.args.getOrNull(0) as? String ?: return
                        if (perm != "android.permission.READ_MEDIA_IMAGES" &&
                            perm != "android.permission.READ_MEDIA_VIDEO" &&
                            perm != "android.permission.READ_MEDIA_VISUAL_USER_SELECTED" &&
                            perm != "android.permission.READ_EXTERNAL_STORAGE"
                        ) return
                        val original = param.result as? Int ?: return
                        if (original == 0) return
                        val granted = runCatching {
                            app.morphe.extension.gphotos.usbscanner.UsbMediaStoreBridge.checkMediaReadPermission(false)
                        }.getOrDefault(false)
                        if (granted) param.result = 0
                    }
                })
            }

            fun hookResolver(signature: String, handler: (XC_MethodHook.MethodHookParam) -> Unit) {
                runCatching {
                    DexMethod(signature).hookMethod(object : XC_MethodHook() {
                        override fun beforeHookedMethod(param: MethodHookParam) {
                            if (app.morphe.extension.gphotos.usbscanner.UsbMediaStoreBridge.isInInternalQuery()) return
                            handler(param)
                        }
                    })
                }
            }

            hookResolver("Landroid/content/ContentResolver;->query(Landroid/net/Uri;[Ljava/lang/String;Ljava/lang/String;[Ljava/lang/String;Ljava/lang/String;)Landroid/database/Cursor;") { param ->
                val resolver = param.thisObject as? ContentResolver ?: return@hookResolver
                val uri = param.args.getOrNull(0) as? Uri ?: return@hookResolver
                try {
                    val cursor = MorpheUsbGuard.callInternal {
                        app.morphe.extension.gphotos.usbscanner.UsbMediaStoreBridge.query(
                            resolver,
                            uri,
                            param.args.getOrNull(1) as? Array<String>,
                            param.args.getOrNull(2) as? String,
                            param.args.getOrNull(3) as? Array<String>,
                            param.args.getOrNull(4) as? String,
                        )
                    }
                    if (cursor != null) param.result = cursor
                } catch (t: Throwable) {
                    param.throwable = t
                }
            }

            hookResolver("Landroid/content/ContentResolver;->query(Landroid/net/Uri;[Ljava/lang/String;Ljava/lang/String;[Ljava/lang/String;Ljava/lang/String;Landroid/os/CancellationSignal;)Landroid/database/Cursor;") { param ->
                val resolver = param.thisObject as? ContentResolver ?: return@hookResolver
                val uri = param.args.getOrNull(0) as? Uri ?: return@hookResolver
                try {
                    val cursor = MorpheUsbGuard.callInternal {
                        app.morphe.extension.gphotos.usbscanner.UsbMediaStoreBridge.query(
                            resolver,
                            uri,
                            param.args.getOrNull(1) as? Array<String>,
                            param.args.getOrNull(2) as? String,
                            param.args.getOrNull(3) as? Array<String>,
                            param.args.getOrNull(4) as? String,
                            param.args.getOrNull(5) as? CancellationSignal,
                        )
                    }
                    if (cursor != null) param.result = cursor
                } catch (t: Throwable) {
                    param.throwable = t
                }
            }

            hookResolver("Landroid/content/ContentResolver;->query(Landroid/net/Uri;[Ljava/lang/String;Landroid/os/Bundle;Landroid/os/CancellationSignal;)Landroid/database/Cursor;") { param ->
                val resolver = param.thisObject as? ContentResolver ?: return@hookResolver
                val uri = param.args.getOrNull(0) as? Uri ?: return@hookResolver
                try {
                    val cursor = MorpheUsbGuard.callInternal {
                        app.morphe.extension.gphotos.usbscanner.UsbMediaStoreBridge.query(
                            resolver,
                            uri,
                            param.args.getOrNull(1) as? Array<String>,
                            param.args.getOrNull(2) as? Bundle,
                            param.args.getOrNull(3) as? CancellationSignal,
                        )
                    }
                    if (cursor != null) param.result = cursor
                } catch (t: Throwable) {
                    param.throwable = t
                }
            }

            hookResolver("Landroid/content/ContentResolver;->openInputStream(Landroid/net/Uri;)Ljava/io/InputStream;") { param ->
                val resolver = param.thisObject as? ContentResolver ?: return@hookResolver
                val uri = param.args.getOrNull(0) as? Uri ?: return@hookResolver
                try {
                    val stream = MorpheUsbGuard.callInternal {
                        app.morphe.extension.gphotos.usbscanner.UsbMediaStoreBridge.openInputStream(resolver, uri)
                    }
                    if (stream != null) param.result = stream
                } catch (t: Throwable) {
                    param.throwable = t
                }
            }

            hookResolver("Landroid/content/ContentResolver;->openFileDescriptor(Landroid/net/Uri;Ljava/lang/String;)Landroid/os/ParcelFileDescriptor;") { param ->
                val resolver = param.thisObject as? ContentResolver ?: return@hookResolver
                val uri = param.args.getOrNull(0) as? Uri ?: return@hookResolver
                val mode = param.args.getOrNull(1) as? String ?: "r"
                try {
                    val pfd = MorpheUsbGuard.callInternal {
                        app.morphe.extension.gphotos.usbscanner.UsbMediaStoreBridge.openFileDescriptor(resolver, uri, mode)
                    }
                    if (pfd != null) param.result = pfd
                } catch (t: Throwable) {
                    param.throwable = t
                }
            }

            hookResolver("Landroid/content/ContentResolver;->openFileDescriptor(Landroid/net/Uri;Ljava/lang/String;Landroid/os/CancellationSignal;)Landroid/os/ParcelFileDescriptor;") { param ->
                val resolver = param.thisObject as? ContentResolver ?: return@hookResolver
                val uri = param.args.getOrNull(0) as? Uri ?: return@hookResolver
                val mode = param.args.getOrNull(1) as? String ?: "r"
                try {
                    val pfd = MorpheUsbGuard.callInternal {
                        app.morphe.extension.gphotos.usbscanner.UsbMediaStoreBridge.openFileDescriptor(resolver, uri, mode, param.args.getOrNull(2) as? CancellationSignal)
                    }
                    if (pfd != null) param.result = pfd
                } catch (t: Throwable) {
                    param.throwable = t
                }
            }

            hookResolver("Landroid/content/ContentResolver;->openAssetFileDescriptor(Landroid/net/Uri;Ljava/lang/String;)Landroid/content/res/AssetFileDescriptor;") { param ->
                val resolver = param.thisObject as? ContentResolver ?: return@hookResolver
                val uri = param.args.getOrNull(0) as? Uri ?: return@hookResolver
                val mode = param.args.getOrNull(1) as? String ?: "r"
                try {
                    val afd = MorpheUsbGuard.callInternal {
                        app.morphe.extension.gphotos.usbscanner.UsbMediaStoreBridge.openAssetFileDescriptor(resolver, uri, mode)
                    }
                    if (afd != null) param.result = afd
                } catch (t: Throwable) {
                    param.throwable = t
                }
            }

            hookResolver("Landroid/content/ContentResolver;->openAssetFileDescriptor(Landroid/net/Uri;Ljava/lang/String;Landroid/os/CancellationSignal;)Landroid/content/res/AssetFileDescriptor;") { param ->
                val resolver = param.thisObject as? ContentResolver ?: return@hookResolver
                val uri = param.args.getOrNull(0) as? Uri ?: return@hookResolver
                val mode = param.args.getOrNull(1) as? String ?: "r"
                try {
                    val afd = MorpheUsbGuard.callInternal {
                        app.morphe.extension.gphotos.usbscanner.UsbMediaStoreBridge.openAssetFileDescriptor(resolver, uri, mode, param.args.getOrNull(2) as? CancellationSignal)
                    }
                    if (afd != null) param.result = afd
                } catch (t: Throwable) {
                    param.throwable = t
                }
            }

            hookResolver("Landroid/content/ContentResolver;->openTypedAssetFileDescriptor(Landroid/net/Uri;Ljava/lang/String;Landroid/os/Bundle;)Landroid/content/res/AssetFileDescriptor;") { param ->
                val resolver = param.thisObject as? ContentResolver ?: return@hookResolver
                val uri = param.args.getOrNull(0) as? Uri ?: return@hookResolver
                val mime = param.args.getOrNull(1) as? String
                val opts = param.args.getOrNull(2) as? Bundle
                try {
                    val afd = MorpheUsbGuard.callInternal {
                        app.morphe.extension.gphotos.usbscanner.UsbMediaStoreBridge.openTypedAssetFileDescriptor(resolver, uri, mime, opts)
                    }
                    if (afd != null) param.result = afd
                } catch (t: Throwable) {
                    param.throwable = t
                }
            }

            hookResolver("Landroid/content/ContentResolver;->openTypedAssetFileDescriptor(Landroid/net/Uri;Ljava/lang/String;Landroid/os/Bundle;Landroid/os/CancellationSignal;)Landroid/content/res/AssetFileDescriptor;") { param ->
                val resolver = param.thisObject as? ContentResolver ?: return@hookResolver
                val uri = param.args.getOrNull(0) as? Uri ?: return@hookResolver
                val mime = param.args.getOrNull(1) as? String
                val opts = param.args.getOrNull(2) as? Bundle
                try {
                    val afd = MorpheUsbGuard.callInternal {
                        app.morphe.extension.gphotos.usbscanner.UsbMediaStoreBridge.openTypedAssetFileDescriptor(resolver, uri, mime, opts, param.args.getOrNull(3) as? CancellationSignal)
                    }
                    if (afd != null) param.result = afd
                } catch (t: Throwable) {
                    param.throwable = t
                }
            }

            hookResolver("Landroid/content/ContentResolver;->getType(Landroid/net/Uri;)Ljava/lang/String;") { param ->
                val resolver = param.thisObject as? ContentResolver ?: return@hookResolver
                val uri = param.args.getOrNull(0) as? Uri ?: return@hookResolver
                try {
                    val type = MorpheUsbGuard.callInternal {
                        app.morphe.extension.gphotos.usbscanner.UsbMediaStoreBridge.getType(resolver, uri)
                    }
                    if (type != null) param.result = type
                } catch (t: Throwable) {
                    param.throwable = t
                }
            }

            runCatching {
                MorpheDeviceFoldersSql.hookMethod(object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val sql = param.result as? String ?: return
                        val optimized = app.morphe.extension.gphotos.usbscanner.UsbMediaStoreBridge.optimizeDeviceFoldersSql(sql)
                        if (optimized != null) param.result = optimized
                    }
                })
            }

            val fingerprintHook = object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val uri = param.args.getOrNull(0) as? Uri ?: return
                    val cv = param.args.getOrNull(2) as? android.content.ContentValues ?: return
                    val cached = runCatching {
                        app.morphe.extension.gphotos.usbscanner.UsbMediaStoreBridge.tryPopulateCachedFingerprint(uri, cv)
                    }.getOrDefault(false)
                    if (cached) param.result = null
                }

                override fun afterHookedMethod(param: MethodHookParam) {
                    val uri = param.args.getOrNull(0) as? Uri ?: return
                    val cv = param.args.getOrNull(2) as? android.content.ContentValues ?: return
                    runCatching {
                        app.morphe.extension.gphotos.usbscanner.UsbMediaStoreBridge.onFingerprintComputed(uri, cv)
                    }
                }
            }
            runCatching { MorpheFingerprintScannerA.hookMethod(fingerprintHook) }
            runCatching { MorpheFingerprintScannerB.hookMethod(fingerprintHook) }

            runCatching {
                MorpheOnDemandFingerprint.hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        runCatching { app.morphe.extension.gphotos.usbscanner.UsbMediaStoreBridge.enterOnDemandFingerprint() }
                    }

                    override fun afterHookedMethod(param: MethodHookParam) {
                        runCatching { app.morphe.extension.gphotos.usbscanner.UsbMediaStoreBridge.exitOnDemandFingerprint() }
                    }
                })
            }
        }
    """.trimIndent(),
)
