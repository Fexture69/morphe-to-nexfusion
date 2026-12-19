package io.github.a092devs.morphe2nexfusion.generator

/**
 * Hand-ported NexFusion runtime implementations for Morphe patches whose build-time
 * bytecode/resource logic cannot be reproduced by the heuristic generator.
 *
 * Keys are exact Morphe patch names. Values are complete Kotlin patch sources:
 * imports followed by the `val <symbol> = patch(...)` definition that matches the
 * symbol name the generator derives from the patch name.
 */
object ManualPorts {

    private val ports: Map<String, String> = mapOf(
        "Spoof features" to """
            import android.os.Build
            import io.github.a092devs.nexfusion.compat.XC_MethodHook
            import io.github.a092devs.nexfusion.compat.XposedHelpers
            import io.github.a092devs.nexfusion.patch
            import org.luckypray.dexkit.wrap.DexMethod
            import java.lang.reflect.Field

            val SpoofFeatures = patch(
                name = "Spoof features",
                description = "Spoofs a Pixel XL device identity for unlimited Google Photos backup and Pixel-exclusive features.",
                use = true,
            ) {
                val buildInfo = mapOf(
                    "BRAND" to "google",
                    "MANUFACTURER" to "Google",
                    "DEVICE" to "marlin",
                    "PRODUCT" to "marlin",
                    "MODEL" to "Pixel XL",
                    "FINGERPRINT" to "google/marlin/marlin:10/QP1A.191005.007.A3/5972272:user/release-keys",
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

                for ((key, value) in buildInfo) {
                    if (unsafeTriple != null) {
                        runCatching {
                            val (unsafe, methods, _) = unsafeTriple
                            val (staticFieldBase, staticFieldOffset, putObject) = methods
                            val field = buildClass.getDeclaredField(key)
                            val base = staticFieldBase.invoke(unsafe, field)
                            val offset = staticFieldOffset.invoke(unsafe, field) as Long
                            putObject.invoke(unsafe, base, offset, value)
                        }.onFailure {
                            runCatching { XposedHelpers.setStaticObjectField(buildClass, key, value) }
                        }
                    } else {
                        runCatching { XposedHelpers.setStaticObjectField(buildClass, key, value) }
                    }
                }

                val spoofedProperties = mapOf(
                    "ro.product.model" to "Pixel XL",
                    "ro.product.model_for_attestation" to "Pixel XL",
                    "ro.product.device" to "marlin",
                    "ro.product.device_for_attestation" to "marlin",
                    "ro.product.name" to "marlin",
                    "ro.product.name_for_attestation" to "marlin",
                    "ro.product.brand" to "google",
                    "ro.product.manufacturer" to "Google",
                    "ro.build.fingerprint" to "google/marlin/marlin:10/QP1A.191005.007.A3/5972272:user/release-keys",
                )
                val propertyHook = object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val key = param.args[0] as? String ?: return
                        val value = spoofedProperties[key] ?: return
                        param.result = value
                    }
                }
                runCatching {
                    DexMethod("Landroid/os/SystemProperties;->get(Ljava/lang/String;)Ljava/lang/String;").hookMethod(propertyHook)
                }
                runCatching {
                    DexMethod("Landroid/os/SystemProperties;->get(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;").hookMethod(propertyHook)
                }

                val featuresToEnable = setOf(
                    "com.google.android.apps.photos.NEXUS_PRELOAD",
                    "com.google.android.apps.photos.nexus_preload",
                )
                val featuresToDisable = setOf(
                    "com.google.android.apps.photos.PIXEL_2017_PRELOAD",
                    "com.google.android.apps.photos.PIXEL_2018_PRELOAD",
                    "com.google.android.apps.photos.PIXEL_2019_MIDYEAR_PRELOAD",
                    "com.google.android.apps.photos.PIXEL_2019_PRELOAD",
                    "com.google.android.feature.PIXEL_2020_MIDYEAR_EXPERIENCE",
                    "com.google.android.feature.PIXEL_2020_EXPERIENCE",
                    "com.google.android.feature.PIXEL_2021_MIDYEAR_EXPERIENCE",
                    "com.google.android.feature.PIXEL_2021_EXPERIENCE",
                    "com.google.android.feature.PIXEL_2022_MIDYEAR_EXPERIENCE",
                    "com.google.android.feature.PIXEL_2022_EXPERIENCE",
                    "com.google.android.feature.PIXEL_2023_MIDYEAR_EXPERIENCE",
                    "com.google.android.feature.PIXEL_2023_EXPERIENCE",
                    "com.google.android.feature.PIXEL_2024_MIDYEAR_EXPERIENCE",
                    "com.google.android.feature.PIXEL_2024_EXPERIENCE",
                    "com.google.android.feature.PIXEL_2025_MIDYEAR_EXPERIENCE",
                    "com.google.android.feature.PIXEL_2025_EXPERIENCE",
                    "com.google.android.feature.PIXEL_2026_EXPERIENCE",
                )
                val featureHook = object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val feature = param.args[0] as? String ?: return
                        param.result = when (feature) {
                            in featuresToEnable -> true
                            in featuresToDisable -> false
                            else -> return
                        }
                    }
                }
                DexMethod("Landroid/app/ApplicationPackageManager;->hasSystemFeature(Ljava/lang/String;)Z").hookMethod(featureHook)
                DexMethod("Landroid/app/ApplicationPackageManager;->hasSystemFeature(Ljava/lang/String;I)Z").hookMethod(featureHook)
            }
        """.trimIndent(),

        "DCIM & backup folder control" to """
            import io.github.a092devs.nexfusion.compat.XC_MethodReplacement
            import io.github.a092devs.nexfusion.morphe.Fingerprint
            import io.github.a092devs.nexfusion.patch

            private object DcimFolderBackupControlMethod : Fingerprint(
                strings = listOf("/dcim", "/mars_files/"),
                parameters = listOf("Ljava/lang/String;"),
                returnType = "Z",
            )

            val DcimBackupFolderControl = patch(
                name = "DCIM & backup folder control",
                description = "Prevents Camera/DCIM folders from auto-backing up by default so each folder can be controlled individually.",
                use = true,
            ) {
                DcimFolderBackupControlMethod.hookMethod(XC_MethodReplacement.returnConstant(false))
            }
        """.trimIndent(),
    )

    private val allPorts: Map<String, String> =
        ports + googlePhotosRuntimePorts + googlePhotosExtPorts1 + googlePhotosExtPorts2 + googlePhotosExtPorts3

    fun sourceFor(patchName: String): String? = allPorts[patchName]
}
