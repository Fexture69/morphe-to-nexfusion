package io.github.a092devs.morphe2nexfusion.generator

/**
 * Extension-backed ports for Google Photos settings, phenotype flags, floating tab bar and toolkit.
 * Calls the bundled app.morphe.extension.* entry points directly; BundleBuilder generates
 * initMorpheExtension / markPatchIncluded / forceStaticReturn into the same patch package.
 */
internal val googlePhotosExtPorts1: Map<String, String> = mapOf(

    "Morphe settings" to """
        import io.github.a092devs.nexfusion.compat.XC_MethodHook
        import io.github.a092devs.nexfusion.patch
        import org.luckypray.dexkit.wrap.DexMethod

        private object MorpheSettingsLabels {
            @Volatile private var internalLabelId = 0

            fun bind(context: android.content.Context) {
                if (internalLabelId != 0) return
                internalLabelId = runCatching {
                    context.resources.getIdentifier("photos_settings_internal", "string", context.packageName)
                }.getOrDefault(0)
            }

            fun labelFor(id: Int): String? =
                if (internalLabelId != 0 && id == internalLabelId) "Morphe" else null
        }

        val MorpheSettings = patch(
            name = "Morphe settings",
            description = "Adds the in-app Morphe Settings hub through the bundled extension: initializes the extension context/assets on Application and HomeActivity start, runs PhenotypeFlagManager.injectSettingsCardBoth on SettingsActivityV2.onCreate, labels the photos_settings_internal string as Morphe, replaces InternalActivity content with MorpheSettingsScreen via hookInternalActivity, attaches the About easter egg via hookAboutActivity, and opens the hub on long-press Volume Down as a fallback. Not reproduced: the build-time patch that removes the Internal settings item gate in the Compose settings menu builder, the InternalActivity manifest theme override, and the compile-time binding of resource IDs into PhenotypeFlagManager (the extension resolves those IDs at runtime instead).",
            use = true,
        ) {
            runCatching {
                DexMethod("Lcom/google/android/apps/photos/PhotosRoot_Application;->onCreate()V").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val context = param.thisObject as? android.content.Context ?: return
                        initMorpheExtension(context)
                        MorpheSettingsLabels.bind(context)
                    }
                })
            }
            runCatching {
                DexMethod("Lcom/google/android/apps/photos/home/HomeActivity;->onCreate(Landroid/os/Bundle;)V").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val context = param.thisObject as? android.content.Context ?: return
                        initMorpheExtension(context)
                        MorpheSettingsLabels.bind(context)
                    }
                })
            }

            markPatchIncluded("app.morphe.extension.shared.patches.PhenotypeFlagManager")

            runCatching {
                DexMethod("Lcom/google/android/apps/photos/settings/SettingsActivityV2;->onCreate(Landroid/os/Bundle;)V").hookMethod(object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val activity = param.thisObject as? android.app.Activity ?: return
                        runCatching { app.morphe.extension.shared.patches.PhenotypeFlagManager.injectSettingsCardBoth(activity) }
                    }
                })
            }

            runCatching {
                DexMethod("Landroid/content/res/Resources;->getString(I)Ljava/lang/String;").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val id = param.args.getOrNull(0) as? Int ?: return
                        val label = MorpheSettingsLabels.labelFor(id) ?: return
                        param.result = label
                    }
                })
            }

            runCatching {
                DexMethod("Lcom/google/android/apps/photos/settings/InternalActivity;->onCreate(Landroid/os/Bundle;)V").hookMethod(object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val activity = param.thisObject as? android.app.Activity ?: return
                        runCatching { app.morphe.extension.shared.patches.PhenotypeFlagManager.hookInternalActivity(activity) }
                    }
                })
            }

            runCatching {
                DexMethod("Lcom/google/android/apps/photos/settings/PhotosAboutSettingsActivityV2;->onCreate(Landroid/os/Bundle;)V").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val activity = param.thisObject as? android.app.Activity ?: return
                        runCatching { app.morphe.extension.shared.patches.PhenotypeFlagManager.hookAboutActivity(activity) }
                    }
                })
            }

            runCatching {
                DexMethod("Landroid/app/Activity;->dispatchKeyEvent(Landroid/view/KeyEvent;)Z").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val activity = param.thisObject as? android.app.Activity ?: return
                        val event = param.args.getOrNull(0) as? android.view.KeyEvent ?: return
                        if (event.keyCode == android.view.KeyEvent.KEYCODE_VOLUME_DOWN && event.action == android.view.KeyEvent.ACTION_DOWN && event.repeatCount == 3) {
                            runCatching { app.morphe.extension.shared.settings.MorpheSettingsScreen.show(activity) }
                            param.result = true
                        }
                    }
                })
            }
        }
    """.trimIndent(),

    "Phenotype flag manager" to """
        import io.github.a092devs.nexfusion.compat.XC_MethodHook
        import io.github.a092devs.nexfusion.patch
        import org.luckypray.dexkit.wrap.DexMethod

        private object MorphePhenotypeLabels {
            @Volatile private var internalLabelId = 0

            fun bind(context: android.content.Context) {
                if (internalLabelId != 0) return
                internalLabelId = runCatching {
                    context.resources.getIdentifier("photos_settings_internal", "string", context.packageName)
                }.getOrDefault(0)
            }

            fun labelFor(id: Int): String? =
                if (internalLabelId != 0 && id == internalLabelId) "Morphe" else null
        }

        val PhenotypeFlagManager = patch(
            name = "Phenotype flag manager",
            description = "Enables the bundled Phenotype Flag Manager: initializes the extension context/assets (which seeds the official phenotype flags from the bundled seed asset and, with curated presets enabled, applies the curated UI/AI Search/Editor presets), marks PhenotypeFlagManager included, forces shouldApplyCuratedPresets to true, injects the settings integration on SettingsActivityV2/InternalActivity/PhotosAboutSettingsActivityV2 and labels photos_settings_internal as Morphe. The hub UI is shared with the Morphe settings patch, which also owns the Volume Down long-press fallback shortcut, so select it too when the stock Settings entry stays gated. Not reproduced: compile-time binding of resource IDs (resolved at runtime by the extension) and the build-time removal of the Internal settings menu gate.",
            use = true,
        ) {
            runCatching {
                DexMethod("Lcom/google/android/apps/photos/PhotosRoot_Application;->onCreate()V").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val context = param.thisObject as? android.content.Context ?: return
                        initMorpheExtension(context)
                        MorphePhenotypeLabels.bind(context)
                    }
                })
            }
            runCatching {
                DexMethod("Lcom/google/android/apps/photos/home/HomeActivity;->onCreate(Landroid/os/Bundle;)V").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val context = param.thisObject as? android.content.Context ?: return
                        initMorpheExtension(context)
                        MorphePhenotypeLabels.bind(context)
                    }
                })
            }

            markPatchIncluded("app.morphe.extension.shared.patches.PhenotypeFlagManager")
            forceStaticReturn("app.morphe.extension.shared.patches.PhenotypeFlagManager", "shouldApplyCuratedPresets", true)

            runCatching {
                DexMethod("Lcom/google/android/apps/photos/settings/SettingsActivityV2;->onCreate(Landroid/os/Bundle;)V").hookMethod(object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val activity = param.thisObject as? android.app.Activity ?: return
                        runCatching { app.morphe.extension.shared.patches.PhenotypeFlagManager.injectSettingsCardBoth(activity) }
                    }
                })
            }

            runCatching {
                DexMethod("Landroid/content/res/Resources;->getString(I)Ljava/lang/String;").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val id = param.args.getOrNull(0) as? Int ?: return
                        val label = MorphePhenotypeLabels.labelFor(id) ?: return
                        param.result = label
                    }
                })
            }

            runCatching {
                DexMethod("Lcom/google/android/apps/photos/settings/InternalActivity;->onCreate(Landroid/os/Bundle;)V").hookMethod(object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val activity = param.thisObject as? android.app.Activity ?: return
                        runCatching { app.morphe.extension.shared.patches.PhenotypeFlagManager.hookInternalActivity(activity) }
                    }
                })
            }

            runCatching {
                DexMethod("Lcom/google/android/apps/photos/settings/PhotosAboutSettingsActivityV2;->onCreate(Landroid/os/Bundle;)V").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val activity = param.thisObject as? android.app.Activity ?: return
                        runCatching { app.morphe.extension.shared.patches.PhenotypeFlagManager.hookAboutActivity(activity) }
                    }
                })
            }
        }
    """.trimIndent(),

    "Floating tab bar" to """
        import io.github.a092devs.nexfusion.compat.XC_MethodHook
        import io.github.a092devs.nexfusion.patch
        import org.luckypray.dexkit.wrap.DexMethod

        val FloatingTabBar = patch(
            name = "Floating tab bar",
            description = "Enables Floating Menu Bar style switching (Stock / Compact / Minimal) through the bundled FloatingTabBarHelper: initializes the extension, marks the helper included, forces getDefaultMode to the stock default, and hooks FloatingTabBarLayout.a(TabBarDisplayMode) so the initial EXPANDED mode is replaced by FloatingTabBarHelper.getInitialMode, which reads morphe_floating_bar_mode from the phenotype preferences. The stock COMPACT/ICON_ONLY overflow fallbacks inside onMeasure are left unchanged, and the patch-time default-mode option is fixed to stock.",
            use = true,
        ) {
            runCatching {
                DexMethod("Lcom/google/android/apps/photos/PhotosRoot_Application;->onCreate()V").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val context = param.thisObject as? android.content.Context ?: return
                        initMorpheExtension(context)
                    }
                })
            }
            runCatching {
                DexMethod("Lcom/google/android/apps/photos/home/HomeActivity;->onCreate(Landroid/os/Bundle;)V").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val context = param.thisObject as? android.content.Context ?: return
                        initMorpheExtension(context)
                    }
                })
            }

            markPatchIncluded("app.morphe.extension.shared.patches.FloatingTabBarHelper")
            forceStaticReturn("app.morphe.extension.shared.patches.FloatingTabBarHelper", "getDefaultMode", "stock")

            runCatching {
                DexMethod("Lcom/google/android/apps/photos/tabbar/FloatingTabBarLayout;->a(Lboef;)V").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val stock = param.args.getOrNull(0) as? Enum<*> ?: return
                        if (!stock.name.equals("EXPANDED", ignoreCase = true)) return
                        val view = param.thisObject as? android.view.View ?: return
                        val resolved = runCatching {
                            app.morphe.extension.shared.patches.FloatingTabBarHelper.getInitialMode(stock, view)
                        }.getOrNull()
                        if (resolved != null) param.args[0] = resolved
                    }
                })
            }
        }
    """.trimIndent(),

    "Google Photos toolkit" to """
        import io.github.a092devs.nexfusion.compat.XC_MethodHook
        import io.github.a092devs.nexfusion.patch
        import org.luckypray.dexkit.wrap.DexMethod

        val GooglePhotosToolkit = patch(
            name = "Google Photos toolkit",
            description = "Enables the bundled Native Media Toolkit, Storage Cleaner and Batch Export Queue UI from Morphe Settings: initializes extension context/assets, marks ToolkitBindings included so MorpheSettingsScreen shows the Toolkit hub, and opens the hub on long-press Volume Up as a fallback. The hub UI itself is shared with the Morphe settings patch. Limitation: the patch-time ToolkitBindingsPatch symbol resolution (the 52 ToolkitBindings class/method string getters) is not reproduced at runtime, so those getters stay empty and toolkit operations fall back to the extension's legacy ToolkitMappings tables and StructuralSymbolResolver runtime discovery, which may not cover every symbol on 8.4; the ExportForegroundService, SafeOffloadJobService and DiagnosticProvider manifest components, the diagnostic provider, and its manifest permissions from the upstream shared extension patch are also not registered, so background export/Safe Offload paths may not work.",
            use = true,
        ) {
            runCatching {
                DexMethod("Lcom/google/android/apps/photos/PhotosRoot_Application;->onCreate()V").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val context = param.thisObject as? android.content.Context ?: return
                        initMorpheExtension(context)
                    }
                })
            }
            runCatching {
                DexMethod("Lcom/google/android/apps/photos/home/HomeActivity;->onCreate(Landroid/os/Bundle;)V").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val context = param.thisObject as? android.content.Context ?: return
                        initMorpheExtension(context)
                    }
                })
            }

            markPatchIncluded("app.morphe.extension.shared.patches.toolkit.ToolkitBindings")

            runCatching {
                DexMethod("Landroid/app/Activity;->dispatchKeyEvent(Landroid/view/KeyEvent;)Z").hookMethod(object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val activity = param.thisObject as? android.app.Activity ?: return
                        val event = param.args.getOrNull(0) as? android.view.KeyEvent ?: return
                        if (event.keyCode == android.view.KeyEvent.KEYCODE_VOLUME_UP && event.action == android.view.KeyEvent.ACTION_DOWN && event.repeatCount == 3) {
                            runCatching { app.morphe.extension.shared.settings.MorpheSettingsScreen.show(activity) }
                            param.result = true
                        }
                    }
                })
            }
        }
    """.trimIndent(),
)
