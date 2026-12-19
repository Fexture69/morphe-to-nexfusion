package io.github.a092devs.morphe2nexfusion.generator

/**
 * Extension-backed ports for AI models, story fonts, backup and timeline patches.
 * Calls the bundled app.morphe.extension.* entry points directly; BundleBuilder generates
 * initMorpheExtension / markPatchIncluded / forceStaticReturn into the same patch package.
 */
internal val googlePhotosExtPorts3: Map<String, String> = mapOf(

    "Auto-download AI models" to """
        import android.content.Context
        import io.github.a092devs.nexfusion.compat.XC_MethodHook
        import io.github.a092devs.nexfusion.compat.XposedBridge
        import io.github.a092devs.nexfusion.morphe.Fingerprint
        import io.github.a092devs.nexfusion.patch
        import org.luckypray.dexkit.wrap.DexMethod

        private object MorpheAiModelDownloadManagerClinit : Fingerprint(
            name = "<clinit>",
            strings = listOf("ModelDownloadManager"),
        )

        private object MorpheAiMddCallback : Fingerprint(
            strings = listOf("%s: getOnDeviceUris called on file that doesn't exist. Key = %s!"),
            returnType = "Lcjqk;",
        )

        private object MorpheAiByteSizeFactory : Fingerprint(
            name = "a",
            parameters = listOf("I", "Ljava/lang/Object;"),
            returnType = "Lccly;",
            strings = listOf("byte_size"),
        )

        val AutoDownloadAiModels = patch(
            name = "Auto-download AI models",
            description = "Calls the bundled PhotosModelSeeder extension: marks PhotosModelSeeder included, forces isBypassAutoDownload to false and getDefaultAutoDownload to true (the upstream default option), initializes the extension on Application/HomeActivity start and runs PhotosModelSeeder.enableAndEnsureSeeded from HomeActivity.onCreate. On the ModelDownloadManager class discovered by clinit string, hooks the one-arg state-enum method to return enum constant e and the one-arg boolean gate to return true before the original body runs. Reproduces the ByteSizeFeatureFactory resilience as a runtime fallback: when the original model-property getter returns null because the byte_size column is missing or the size is negative, it re-runs the rky.c.h() size read and returns a Lapjt(long) value (the post-NOP result). Reproduces the MddSharedFileManagerCallback catch-path empty-future replacement by scoping a hook on cjqu.m(Throwable) to callback execution and returning the shared empty future field cjqg.a for new byxo exceptions (the missing-file and shared-prefs failure paths). Limitations: build-time instruction NOPs/rewrites (all if-* instructions in the byte-size factory and the two catch-path invoke-static calls in the MDD callback) are not performed; the ByteSize hook depends on obfuscated member names rky.c, rkw.h and Lapjt in this app version; the MDD hook depends on cjqg.a and cjqu.m; the bypass-auto-download option is fixed to its default false.",
            use = true,
        ) {
            markPatchIncluded("app.morphe.extension.shared.patches.PhotosModelSeeder")
            forceStaticReturn("app.morphe.extension.shared.patches.PhotosModelSeeder", "isBypassAutoDownload", false)
            forceStaticReturn("app.morphe.extension.shared.patches.PhotosModelSeeder", "getDefaultAutoDownload", true)

            runCatching {
                DexMethod("Lcom/google/android/apps/photos/PhotosRoot_Application;->onCreate()V").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val context = param.thisObject as? Context ?: return
                        initMorpheExtension(context)
                    }
                })
            }

            runCatching {
                DexMethod("Lcom/google/android/apps/photos/home/HomeActivity;->onCreate(Landroid/os/Bundle;)V").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val context = param.thisObject as? Context ?: return
                        initMorpheExtension(context)
                        runCatching { app.morphe.extension.shared.patches.PhotosModelSeeder.enableAndEnsureSeeded(context) }
                    }
                })
            }

            val modelDownloadManagerClass = runCatching { MorpheAiModelDownloadManagerClinit.declaredClass }.getOrNull()
            if (modelDownloadManagerClass != null) {
                val stateMethod = modelDownloadManagerClass.declaredMethods.firstOrNull { m ->
                    m.parameterCount == 1 &&
                        !m.parameterTypes[0].isPrimitive &&
                        !m.returnType.isPrimitive &&
                        m.returnType != m.parameterTypes[0] &&
                        m.returnType.isEnum &&
                        !m.returnType.name.startsWith("java.")
                }
                if (stateMethod != null) {
                    val readyEnumField = runCatching {
                        stateMethod.returnType.getDeclaredField("e").apply { isAccessible = true }
                    }.getOrNull()
                    if (readyEnumField != null) {
                        runCatching {
                            XposedBridge.hookMethod(stateMethod, object : XC_MethodHook() {
                                override fun beforeHookedMethod(param: MethodHookParam) {
                                    val ready = runCatching { readyEnumField.get(null) }.getOrNull() ?: return
                                    param.result = ready
                                }
                            })
                        }
                    }
                }

                val booleanGate = modelDownloadManagerClass.declaredMethods.firstOrNull { m ->
                    m.returnType == Boolean::class.javaPrimitiveType &&
                        m.parameterCount == 1 &&
                        !m.parameterTypes[0].isPrimitive
                }
                if (booleanGate != null) {
                    runCatching {
                        XposedBridge.hookMethod(booleanGate, object : XC_MethodHook() {
                            override fun beforeHookedMethod(param: MethodHookParam) {
                                param.result = true
                            }
                        })
                    }
                }
            }

            runCatching {
                MorpheAiByteSizeFactory.hookMethod(object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        if (param.hasThrowable()) return
                        if (param.result != null) return
                        val rky = param.args.getOrNull(1) ?: return
                        val fallback = runCatching {
                            val cField = rky.javaClass.getDeclaredField("c").apply { isAccessible = true }
                            val rkw = cField.get(rky) ?: return@runCatching null
                            val hMethod = rkw.javaClass.getDeclaredMethod("h").apply { isAccessible = true }
                            val size = hMethod.invoke(rkw) as? Long ?: return@runCatching null
                            val apjtClass = classLoader.loadClass("apjt")
                            val ctor = apjtClass.getConstructor(java.lang.Long.TYPE)
                            ctor.newInstance(size)
                        }.getOrNull()
                        if (fallback != null) param.result = fallback
                    }
                })
            }

            val aiMddActive = ThreadLocal<Boolean>()
            runCatching {
                MorpheAiMddCallback.hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        aiMddActive.set(true)
                    }

                    override fun afterHookedMethod(param: MethodHookParam) {
                        aiMddActive.remove()
                    }
                })
            }

            runCatching {
                DexMethod("Lcjqu;->m(Ljava/lang/Throwable;)Lcjqk;").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        if (aiMddActive.get() != true) return
                        val throwable = param.args.getOrNull(0) as? Throwable ?: return
                        if (throwable.javaClass.name != "byxo") return
                        val emptyFuture = runCatching {
                            val holderClass = classLoader.loadClass("cjqg")
                            val field = holderClass.getDeclaredField("a").apply { isAccessible = true }
                            field.get(null)
                        }.getOrNull() ?: return
                        param.result = emptyFuture
                    }
                })
            }
        }
    """.trimIndent(),

    "Story fonts & Memory carousel" to """
        import android.content.Context
        import android.net.Uri
        import io.github.a092devs.nexfusion.compat.XC_MethodHook
        import io.github.a092devs.nexfusion.compat.XposedBridge
        import io.github.a092devs.nexfusion.morphe.Fingerprint
        import io.github.a092devs.nexfusion.patch
        import org.luckypray.dexkit.wrap.DexMethod

        private object MorpheMemoryFeaturesClinit : Fingerprint(
            name = "<clinit>",
            strings = listOf("debug.photos.enable_new_shape_templates_in_fmc"),
        )

        private object MorpheStoryState {
            val renderTarget = ThreadLocal<Any?>()
            val cacheLookupActive = ThreadLocal<Boolean>()
            val memoryBindActive = ThreadLocal<Boolean>()
        }

        val StoryFontsMemoryCarousel = patch(
            name = "Story fonts & Memory carousel",
            description = "Calls the bundled StoryFontResolver extension: marks it included, binds the render-target enum getter and font descriptor fields, initializes the extension on Application/HomeActivity start and pre-warms fonts with ensureFontsAsync. Hooks the TextRenderingUtils font URI resolver (a) to return StoryFontResolver.resolveFontUri and the font byte reader (b) to return StoryFontResolver.readFontBytes. For the inlined 8.4 cache lookup, stages the render target from the parameters of its two callers in SkottieRenderGraphUtil, stages the font descriptor at the cache lookup, and rewrites the returned bytes through overridePendingFontBytes. Applies memory card fonts after MemoryViewBinder.e and scopes the two Laris predicate overrides to MemoryViewBinder.e execution, and forces the five Laqsx shape/template flags to true. Limitations: the upstream build-time injection at every safe RETURN_VOID of MemoryViewBinder.e is approximated by a single after-method hook on the argument passed to e; the Laris.d/Laris.k overrides apply throughout MemoryViewBinder.e execution rather than only at its direct call sites; the cache lookup override depends on the render target being staged synchronously by the d/l callers (other or asynchronous callers are not covered) and relies on the obfuscated method names of this app version; first-use story fonts still require the bundled/network font assets and no resources are added at runtime.",
            use = true,
        ) {
            val resolverClass = "app.morphe.extension.shared.patches.StoryFontResolver"
            markPatchIncluded(resolverClass)
            forceStaticReturn(resolverClass, "getBoundRenderTargetEnumMethod", "b")
            forceStaticReturn(resolverClass, "getBoundFontNameField", "a")
            forceStaticReturn(resolverClass, "getBoundFontWeightField", "b")
            forceStaticReturn(resolverClass, "getBoundFontItalicField", "c")

            runCatching {
                DexMethod("Lcom/google/android/apps/photos/PhotosRoot_Application;->onCreate()V").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val context = param.thisObject as? Context ?: return
                        initMorpheExtension(context)
                        runCatching { app.morphe.extension.shared.patches.StoryFontResolver.ensureFontsAsync(context) }
                    }
                })
            }

            runCatching {
                DexMethod("Lcom/google/android/apps/photos/home/HomeActivity;->onCreate(Landroid/os/Bundle;)V").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val context = param.thisObject as? Context ?: return
                        initMorpheExtension(context)
                        runCatching { app.morphe.extension.shared.patches.StoryFontResolver.ensureFontsAsync(context) }
                    }
                })
            }

            runCatching {
                DexMethod("Lbmym;->a(Ljava/lang/String;Landroid/os/CancellationSignal;)Landroid/net/Uri;").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val query = param.args.getOrNull(0) as? String ?: return
                        val resolved = runCatching {
                            app.morphe.extension.shared.patches.StoryFontResolver.resolveFontUri(query)
                        }
                        if (resolved.isSuccess) param.result = resolved.getOrNull()
                    }
                })
            }

            runCatching {
                DexMethod("Lbmym;->b(Landroid/net/Uri;)[B").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val uri = param.args.getOrNull(0) as? Uri ?: return
                        val resolved = runCatching {
                            app.morphe.extension.shared.patches.StoryFontResolver.readFontBytes(uri)
                        }
                        if (resolved.isSuccess) param.result = resolved.getOrNull()
                    }
                })
            }

            runCatching {
                DexMethod("Lbmuy;->l(Landroid/content/Context;Lmuz;Lbmyj;Laqsx;Lbmyg;Lbmva;Lbmsx;)V").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        MorpheStoryState.renderTarget.set(param.args.getOrNull(6))
                    }

                    override fun afterHookedMethod(param: MethodHookParam) {
                        MorpheStoryState.renderTarget.remove()
                    }
                })
            }

            runCatching {
                DexMethod("Lbmuy;->d(Landroid/content/Context;Ljava/util/Map;Lcjpt;Lj${'$'}/util/concurrent/ConcurrentHashMap;Lmuz;Lbmsx;Lbmva;Ljava/util/concurrent/Executor;Laqsx;Lcxjq;)Ljava/lang/Object;").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        MorpheStoryState.renderTarget.set(param.args.getOrNull(5))
                    }

                    override fun afterHookedMethod(param: MethodHookParam) {
                        MorpheStoryState.renderTarget.remove()
                    }
                })
            }

            runCatching {
                DexMethod("Lbmuy;->o(Laqsx;Lbmyg;Lbmyj;Lbmyk;Lj${'$'}/util/concurrent/ConcurrentHashMap;)[B").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val target = MorpheStoryState.renderTarget.get() ?: return
                        val staged = runCatching {
                            app.morphe.extension.shared.patches.StoryFontResolver.setPendingRenderTarget(target)
                            app.morphe.extension.shared.patches.StoryFontResolver.setPendingFontDescriptor(param.args.getOrNull(2))
                        }
                        MorpheStoryState.cacheLookupActive.set(staged.isSuccess)
                    }

                    override fun afterHookedMethod(param: MethodHookParam) {
                        if (MorpheStoryState.cacheLookupActive.get() != true) return
                        MorpheStoryState.cacheLookupActive.set(false)
                        val cached = param.result as? ByteArray
                        val overridden = runCatching {
                            app.morphe.extension.shared.patches.StoryFontResolver.overridePendingFontBytes(cached)
                        }
                        if (overridden.isSuccess) param.result = overridden.getOrNull()
                    }
                })
            }

            runCatching {
                DexMethod("Lapzl;->e(Lbfdf;)V").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        MorpheStoryState.memoryBindActive.set(true)
                    }

                    override fun afterHookedMethod(param: MethodHookParam) {
                        MorpheStoryState.memoryBindActive.remove()
                        runCatching {
                            app.morphe.extension.shared.patches.StoryFontResolver.applyMemoryCardFonts(param.args.getOrNull(0))
                        }
                    }
                })
            }

            runCatching {
                DexMethod("Laris;->d(Lcpca;Laqha;)Z").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        if (MorpheStoryState.memoryBindActive.get() != true) return
                        param.result = false
                    }
                })
            }

            runCatching {
                DexMethod("Laris;->k(Lcpca;Laqha;)Z").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        if (MorpheStoryState.memoryBindActive.get() != true) return
                        param.result = true
                    }
                })
            }

            val memoryFeaturesClass = runCatching { MorpheMemoryFeaturesClinit.declaredClass }.getOrNull()
            memoryFeaturesClass?.declaredMethods?.forEach { method ->
                if (method.parameterCount == 0 &&
                    method.returnType == Boolean::class.javaPrimitiveType &&
                    method.name in setOf("n", "m", "A", "G", "v")
                ) {
                    runCatching {
                        XposedBridge.hookMethod(method, object : XC_MethodHook() {
                            override fun beforeHookedMethod(param: MethodHookParam) {
                                param.result = true
                            }
                        })
                    }
                }
            }
        }
    """.trimIndent(),

    "Restore Made for You & creation downloads" to """
        import android.content.Context
        import io.github.a092devs.nexfusion.compat.XC_MethodHook
        import io.github.a092devs.nexfusion.morphe.Fingerprint
        import io.github.a092devs.nexfusion.patch
        import org.luckypray.dexkit.wrap.DexMethod

        private object MorpheSaveCreationClinit : Fingerprint(
            strings = listOf("SaveCreationMixin"),
        )

        private object MorpheSaveCreationMethod : Fingerprint(
            classFingerprint = MorpheSaveCreationClinit,
            returnType = "Z",
            parameters = listOf("L", "L"),
            strings = listOf("SavePendingItemsOptimisticTask"),
        )

        private object MorpheSaveCreationIsSaved : Fingerprint(
            classFingerprint = MorpheSaveCreationClinit,
            returnType = "Z",
            parameters = listOf("L"),
        )

        private object MorpheMfyCreationClinit : Fingerprint(
            strings = listOf("MFYCreationMixin"),
        )

        private object MorpheMfySaveMethod : Fingerprint(
            classFingerprint = MorpheMfyCreationClinit,
            returnType = "V",
            parameters = listOf("L", "Ljava/lang/String;", "Z"),
        )

        private object MorpheMfyBindMethod : Fingerprint(
            classFingerprint = MorpheMfyCreationClinit,
            returnType = "V",
            parameters = listOf("Landroid/content/Context;", "L", "Landroid/os/Bundle;"),
        )

        private object MorpheMfyDelegateClinit : Fingerprint(
            strings = listOf("MFYSectionDelegate"),
        )

        private object MorpheMfyCardMethod : Fingerprint(
            classFingerprint = MorpheMfyDelegateClinit,
            parameters = listOf("Ljava/lang/String;", "L"),
        )

        val RestoreMadeForYouCreationDownloads = patch(
            name = "Restore Made for You & creation downloads",
            description = "Calls the bundled LocalCreationDownloader extension: marks it included, forces isDcimControlIncluded to true and getDefaultDcimDecoupling to true, binds its dynamic status/state-flow/presenter/URI-provider/quality symbols to the names resolved in the analyzed app dex, and hooks the SaveCreationMixin save-execution method to return true when onSaveRequested handles the request, its is-saved checker through isCreationSaved, the MFYCreationMixin save method through onMfySaveRequested (short-circuiting void on true), its bind method through onMfyMixinBound, and the MFYSectionDelegate card method through shouldFilterMfyCard (returning null when filtered). Forces the first no-arg boolean feature method read by MFYSectionDelegate.l (Lszk.m) to true. Limitations: the build-time CreateItemUpdate rewrites (removing the first CHECK_CAST and replacing the second CHECK_CAST plus IGET_OBJECT with safeSlm) and the triple NOP of the NoWhenBranchMatchedException throw in the create-item button-text renderer cannot be reproduced at runtime and remain unpatched, so an unexpected tile status type can still raise ClassCastException and an unmatched status branch can still throw; the extension bound-symbol getters are forced to the obfuscated names resolved for this app version instead of being derived per launch; all upstream behavior is otherwise implemented through runtime hooks.",
            use = true,
        ) {
            val downloader = "app.morphe.extension.shared.patches.LocalCreationDownloader"
            markPatchIncluded(downloader)
            forceStaticReturn(downloader, "isDcimControlIncluded", true)
            forceStaticReturn(downloader, "getDefaultDcimDecoupling", true)
            forceStaticReturn(downloader, "getBoundStatusInterfaceClass", "teh")
            forceStaticReturn(downloader, "getBoundSavedStatusClass", "teg")
            forceStaticReturn(downloader, "getBoundSavedStatusField", "a")
            forceStaticReturn(downloader, "getBoundSavingStatusClass", "tef")
            forceStaticReturn(downloader, "getBoundSavingStatusField", "a")
            forceStaticReturn(downloader, "getBoundTileStatusField", "f")
            forceStaticReturn(downloader, "getBoundTileCtorFields", "a,b,c,h,d,e,f,g")
            forceStaticReturn(downloader, "getBoundStateWrapperCtorFields", "d,a,b,c")
            forceStaticReturn(downloader, "getBoundMfyMixinStateFlowField", "b")
            forceStaticReturn(downloader, "getBoundMfyMixinPendingMapField", "d")
            forceStaticReturn(downloader, "getBoundStateFlowGetMethod", "e")
            forceStaticReturn(downloader, "getBoundStateFlowSetMethod", "f")
            forceStaticReturn(downloader, "getBoundPresenterStateFlowField", "m")
            forceStaticReturn(downloader, "getBoundPresenterRefreshMethod", "l")
            forceStaticReturn(downloader, "getBoundPresenterPendingSetField", "E")
            forceStaticReturn(downloader, "getBoundPresenterSavedSetField", "j")
            forceStaticReturn(downloader, "getBoundPresenterMediaMapField", "k")
            forceStaticReturn(downloader, "getBoundMediaUriProviderClass", "zeh")
            forceStaticReturn(downloader, "getBoundQualityEnumClass", "zeg")
            forceStaticReturn(downloader, "getBoundQualityOriginalField", "d")

            runCatching {
                DexMethod("Lcom/google/android/apps/photos/PhotosRoot_Application;->onCreate()V").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val context = param.thisObject as? Context ?: return
                        initMorpheExtension(context)
                    }
                })
            }

            runCatching {
                DexMethod("Lcom/google/android/apps/photos/home/HomeActivity;->onCreate(Landroid/os/Bundle;)V").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val context = param.thisObject as? Context ?: return
                        initMorpheExtension(context)
                    }
                })
            }

            runCatching {
                MorpheSaveCreationMethod.hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val handled = runCatching {
                            app.morphe.extension.shared.patches.LocalCreationDownloader.onSaveRequested(
                                param.thisObject,
                                param.args.getOrNull(0),
                            )
                        }.getOrDefault(false)
                        if (handled) param.result = true
                    }
                })
            }

            runCatching {
                MorpheSaveCreationIsSaved.hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val saved = runCatching {
                            app.morphe.extension.shared.patches.LocalCreationDownloader.isCreationSaved(param.args.getOrNull(0))
                        }.getOrDefault(false)
                        if (saved) param.result = true
                    }
                })
            }

            runCatching {
                MorpheMfySaveMethod.hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val handled = runCatching {
                            app.morphe.extension.shared.patches.LocalCreationDownloader.onMfySaveRequested(
                                param.thisObject,
                                param.args.getOrNull(0),
                                param.args.getOrNull(1) as? String,
                            )
                        }.getOrDefault(false)
                        if (handled) param.result = null
                    }
                })
            }

            runCatching {
                MorpheMfyBindMethod.hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        runCatching {
                            app.morphe.extension.shared.patches.LocalCreationDownloader.onMfyMixinBound(param.thisObject)
                        }
                    }
                })
            }

            runCatching {
                MorpheMfyCardMethod.hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val filtered = runCatching {
                            app.morphe.extension.shared.patches.LocalCreationDownloader.shouldFilterMfyCard(
                                param.thisObject,
                                param.args.getOrNull(0) as? String,
                                param.args.getOrNull(1),
                            )
                        }.getOrDefault(false)
                        if (filtered) param.result = null
                    }
                })
            }

            runCatching {
                DexMethod("Lszk;->m()Z").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        param.result = true
                    }
                })
            }
        }
    """.trimIndent(),

    "DCIM & backup folder control" to """
        import android.content.Context
        import android.util.Log
        import io.github.a092devs.nexfusion.compat.XC_MethodHook
        import io.github.a092devs.nexfusion.compat.XposedBridge
        import io.github.a092devs.nexfusion.compat.XposedHelpers
        import io.github.a092devs.nexfusion.morphe.Fingerprint
        import io.github.a092devs.nexfusion.patch
        import org.luckypray.dexkit.wrap.DexMethod

        private object MorpheDcimPaths {
            fun matches(path: String?): Boolean {
                val raw = path ?: return false
                val lower = raw.lowercase(java.util.Locale.US)
                return lower.contains("/dcim/") &&
                    lower.contains("/camera") &&
                    lower.contains("/100") &&
                    lower.endsWith("/dcim")
            }

            fun shouldZero(path: String?): Boolean {
                if (!matches(path)) return false
                return runCatching {
                    app.morphe.extension.shared.patches.LocalCreationDownloader.isDcimDecouplingEnabled()
                }.getOrDefault(true)
            }

            fun optionalString(value: Any?): String? {
                if (value == null) return null
                if (value is String) return value
                return runCatching {
                    val getMethod = value.javaClass.getMethod("get")
                    getMethod.invoke(value) as? String
                }.getOrNull()
            }

            fun fieldValue(target: Any, name: String): Any? {
                var type: Class<*>? = target.javaClass
                while (type != null) {
                    val field = runCatching { type!!.getDeclaredField(name) }.getOrNull()
                    if (field != null) {
                        return runCatching {
                            field.isAccessible = true
                            field.get(target)
                        }.getOrNull()
                    }
                    type = type.superclass
                }
                return null
            }
        }

        private object MorpheDcimState {
            val inDeviceFoldersQuery = ThreadLocal<Boolean>()
        }

        private object MorpheBackupNotifySchedule : Fingerprint(
            returnType = "V",
            parameters = listOf("L"),
            strings = listOf("Account no longer available"),
        )

        private object MorpheBackupQuery : Fingerprint(
            returnType = "Ljava/lang/String;",
            strings = listOf(" OR backup_folders.bucket_id IS NOT NULL "),
        )

        private object MorpheLegacyDcim : Fingerprint(
            returnType = "Z",
            parameters = listOf("Ljava/lang/String;"),
            strings = listOf("/mars_files/"),
        )

        private object MorpheUploadStatusClinit : Fingerprint(
            strings = listOf("UploadStatusModelViewModel"),
        )

        val DcimBackupFolderControl = patch(
            name = "DCIM & backup folder control",
            description = "Calls the bundled LocalCreationDownloader and PhotosOnlyBackupFilter extensions: marks both included, forces isDcimControlIncluded to true and getDefaultDcimDecoupling to true, forces PhotosOnlyBackupFilter.getDefaultEnabled to false (the upstream toggle-off default), and hooks the backup eligibility query through onBackupQueryStart at entry and by removing the literal camera-folder OR clause then passing the clause through applyPhotosOnlyFilter at exit. Hooks the legacy DCIM check to return false for /dcim/ paths containing /camera and /100 and ending in /dcim when decoupling is enabled, and reproduces the modern InCameraFolder setter injection on the 8.4 builder method Labga.j(Z)V by forcing its boolean argument to false when the builder's filepath field d matches the same criteria. Wraps the backup notification scheduling method by logging and clearing any throwable in an after-hook, so crashes are guarded while notifications still run. Approximates the upload-status badge SGET rewrite by replacing a returned QUEUED Lavul status with NOT_UPLOADED, scopes the device-folders builder k(false) suppression to the device-folders query method with a thread-local, and hooks InCameraFolderFeature constructors and bucketId to apply resolveBucketId, resolveDecoupledCameraFlag and resolveBucketIdInt. Limitations: the modern setter hook is bound to the resolved 8.4 class/method Labga.j(Z)V and field d rather than discovered by the upstream literal-32 fingerprint; the Parcelable constructor flag rewrite is applied after construction instead of before the iput; the upload-badge rewrite is a post-return replacement of QUEUED rather than a call-site SGET replacement; the device-folders rewrite is a scoped runtime skip of Laaoj.k(false) rather than NOP bytecode; the option values are fixed to their upstream defaults (decouple enabled, photos-only toggle-off) and the settings UI toggles depend on the shared Morphe settings screen; the notification guard clears any throwable from the whole scheduling method, matching the upstream whole-body try/catch.",
            use = true,
        ) {
            markPatchIncluded("app.morphe.extension.shared.patches.LocalCreationDownloader")
            forceStaticReturn("app.morphe.extension.shared.patches.LocalCreationDownloader", "isDcimControlIncluded", true)
            forceStaticReturn("app.morphe.extension.shared.patches.LocalCreationDownloader", "getDefaultDcimDecoupling", true)
            markPatchIncluded("app.morphe.extension.shared.patches.PhotosOnlyBackupFilter")
            forceStaticReturn("app.morphe.extension.shared.patches.PhotosOnlyBackupFilter", "getDefaultEnabled", false)

            runCatching {
                DexMethod("Lcom/google/android/apps/photos/PhotosRoot_Application;->onCreate()V").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val context = param.thisObject as? Context ?: return
                        initMorpheExtension(context)
                    }
                })
            }

            runCatching {
                DexMethod("Lcom/google/android/apps/photos/home/HomeActivity;->onCreate(Landroid/os/Bundle;)V").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val context = param.thisObject as? Context ?: return
                        initMorpheExtension(context)
                    }
                })
            }

            runCatching {
                MorpheBackupQuery.hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        runCatching {
                            app.morphe.extension.shared.patches.PhotosOnlyBackupFilter.onBackupQueryStart(param.args.getOrNull(0))
                        }
                    }

                    override fun afterHookedMethod(param: MethodHookParam) {
                        val raw = param.result as? String ?: return
                        val stripped = raw.replace(" OR backup_folders.bucket_id IS NOT NULL ", " ")
                        val filtered = runCatching {
                            app.morphe.extension.shared.patches.PhotosOnlyBackupFilter.applyPhotosOnlyFilter(stripped)
                        }.getOrNull()
                        param.result = filtered ?: stripped
                    }
                })
            }

            runCatching {
                MorpheLegacyDcim.hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val path = param.args.getOrNull(0) as? String ?: return
                        if (MorpheDcimPaths.shouldZero(path)) param.result = false
                    }
                })
            }

            runCatching {
                DexMethod("Labga;->j(Z)V").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val builder = param.thisObject ?: return
                        val path = MorpheDcimPaths.optionalString(MorpheDcimPaths.fieldValue(builder, "d"))
                        if (MorpheDcimPaths.shouldZero(path)) param.args[0] = false
                    }
                })
            }

            runCatching {
                MorpheBackupNotifySchedule.hookMethod(object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val failure = param.throwable ?: return
                        runCatching { Log.w("BackupNotificationMgr", "Guarded notification scheduling failure", failure) }
                        param.throwable = null
                    }
                })
            }

            val uploadStatusClass = runCatching { MorpheUploadStatusClinit.declaredClass }.getOrNull()
            val badgeMethod = uploadStatusClass?.declaredMethods?.firstOrNull { m ->
                m.parameterCount == 3 && m.parameterTypes.getOrNull(1) == Boolean::class.javaPrimitiveType
            }
            if (badgeMethod != null) {
                runCatching {
                    XposedBridge.hookMethod(badgeMethod, object : XC_MethodHook() {
                        override fun afterHookedMethod(param: MethodHookParam) {
                            val model = param.result ?: return
                            runCatching {
                                val status = MorpheDcimPaths.fieldValue(model, "a") ?: return
                                val enumName = (status as? Enum<*>)?.name ?: return
                                if (enumName != "QUEUED") return
                                val enumClass = status.javaClass
                                val notUploaded = enumClass.enumConstants?.firstOrNull {
                                    (it as? Enum<*>)?.name == "NOT_UPLOADED"
                                } ?: return
                                val duration = MorpheDcimPaths.fieldValue(model, "b") as? Double ?: 0.0
                                val ctor = model.javaClass.getConstructor(enumClass, java.lang.Double.TYPE)
                                param.result = ctor.newInstance(notUploaded, duration)
                            }
                        }
                    })
                }
            }

            runCatching {
                DexMethod("Lapkr;->a(I)Landroid/database/Cursor;").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        MorpheDcimState.inDeviceFoldersQuery.set(true)
                    }

                    override fun afterHookedMethod(param: MethodHookParam) {
                        MorpheDcimState.inDeviceFoldersQuery.remove()
                    }
                })
            }

            runCatching {
                DexMethod("Laaoj;->k(Z)V").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        if (MorpheDcimState.inDeviceFoldersQuery.get() != true) return
                        val enabled = param.args.getOrNull(0) as? Boolean ?: return
                        if (!enabled) param.result = null
                    }
                })
            }

            val inCameraFolderClass = runCatching { classLoader.loadClass("anjt") }.getOrNull()
            if (inCameraFolderClass != null) {
                val intBoolCtor = inCameraFolderClass.declaredConstructors.firstOrNull { c ->
                    c.parameterCount == 2 &&
                        c.parameterTypes[0] == java.lang.Integer::class.java &&
                        c.parameterTypes[1] == Boolean::class.javaPrimitiveType
                }
                if (intBoolCtor != null) {
                    runCatching {
                        XposedBridge.hookMethod(intBoolCtor, object : XC_MethodHook() {
                            override fun beforeHookedMethod(param: MethodHookParam) {
                                if (param.args.size >= 2) {
                                    runCatching {
                                        param.args[0] = app.morphe.extension.shared.patches.LocalCreationDownloader.resolveBucketId(
                                            (param.args[0] as? Number)?.toInt() ?: -1739773001,
                                        )
                                    }
                                    runCatching {
                                        param.args[1] = app.morphe.extension.shared.patches.LocalCreationDownloader.resolveDecoupledCameraFlag(
                                            param.args[1] as? Boolean ?: false,
                                        )
                                    }
                                }
                            }
                        })
                    }
                }

                val parcelCtor = inCameraFolderClass.declaredConstructors.firstOrNull { c ->
                    c.parameterCount == 1 && c.parameterTypes[0] == android.os.Parcel::class.java
                }
                if (parcelCtor != null) {
                    runCatching {
                        XposedBridge.hookMethod(parcelCtor, object : XC_MethodHook() {
                            override fun afterHookedMethod(param: MethodHookParam) {
                                val instance = param.thisObject ?: return
                                runCatching {
                                    val current = MorpheDcimPaths.fieldValue(instance, "a") as? Boolean ?: false
                                    val resolved = app.morphe.extension.shared.patches.LocalCreationDownloader.resolveDecoupledCameraFlag(current)
                                    XposedHelpers.setBooleanField(instance, "a", resolved)
                                }
                            }
                        })
                    }
                }

                val bucketIdMethod = inCameraFolderClass.declaredMethods.firstOrNull { m ->
                    m.name == "a" && m.parameterCount == 0 && m.returnType == Int::class.javaPrimitiveType
                }
                if (bucketIdMethod != null) {
                    runCatching {
                        XposedBridge.hookMethod(bucketIdMethod, object : XC_MethodHook() {
                            override fun beforeHookedMethod(param: MethodHookParam) {
                                val instance = param.thisObject ?: return
                                val bucket = MorpheDcimPaths.fieldValue(instance, "b") as? Number
                                val resolved = runCatching {
                                    app.morphe.extension.shared.patches.LocalCreationDownloader.resolveBucketIdInt(bucket?.toInt() ?: -1739773001)
                                }.getOrDefault(-1739773001)
                                param.result = resolved
                            }
                        })
                    }
                }
            }
        }
    """.trimIndent(),

    "Timeline folder filter" to """
        import android.content.Context
        import io.github.a092devs.nexfusion.compat.XC_MethodHook
        import io.github.a092devs.nexfusion.morphe.Fingerprint
        import io.github.a092devs.nexfusion.patch
        import org.luckypray.dexkit.wrap.DexMethod

        private object MorpheTimelineQueryBuilder : Fingerprint(
            returnType = "Ljava/lang/String;",
            strings = listOf(" OR (has_local = 1 AND in_camera_folder = 0)"),
        )

        val TimelineFolderFilter = patch(
            name = "Timeline folder filter",
            description = "Calls the bundled PhotosTimelineFilter extension: marks it included, initializes the extension context on Application/HomeActivity start, and wraps the compiled timeline SQL query builder result through PhotosTimelineFilter.filterTimelineSqlQuery, covering tiles, date headers and counts built by that method. Limitations: the build-time Compose settings integration and folder-picker UI (showFolderPickerDialog / saveTimelineConfig wiring in Morphe Settings) are not reproduced by this patch because they are injected under the shared settings patch, so the filter settings must be configured through the bundled Morphe settings extension or existing preferences; the hook depends on the query builder method containing the exact SQL anchor string in this app version and applies to the final returned SQL rather than editing instructions at each return site.",
            use = true,
        ) {
            markPatchIncluded("app.morphe.extension.shared.patches.PhotosTimelineFilter")

            runCatching {
                DexMethod("Lcom/google/android/apps/photos/PhotosRoot_Application;->onCreate()V").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val context = param.thisObject as? Context ?: return
                        initMorpheExtension(context)
                    }
                })
            }

            runCatching {
                DexMethod("Lcom/google/android/apps/photos/home/HomeActivity;->onCreate(Landroid/os/Bundle;)V").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val context = param.thisObject as? Context ?: return
                        initMorpheExtension(context)
                    }
                })
            }

            runCatching {
                MorpheTimelineQueryBuilder.hookMethod(object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val sql = param.result as? String ?: return
                        val filtered = runCatching {
                            app.morphe.extension.shared.patches.PhotosTimelineFilter.filterTimelineSqlQuery(sql)
                        }.getOrNull()
                        if (filtered != null) param.result = filtered
                    }
                })
            }
        }
    """.trimIndent(),
)
