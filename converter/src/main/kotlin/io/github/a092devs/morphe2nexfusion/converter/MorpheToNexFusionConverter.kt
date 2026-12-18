package io.github.a092devs.morphe2nexfusion.converter

import io.github.a092devs.morphe2nexfusion.builder.BundleBuilder
import io.github.a092devs.morphe2nexfusion.generator.NexFusionGenerator
import io.github.a092devs.morphe2nexfusion.model.ConversionConfig
import io.github.a092devs.morphe2nexfusion.model.ConversionResult
import io.github.a092devs.morphe2nexfusion.parser.MorpheParser

/** Main converter orchestrator */
class MorpheToNexFusionConverter(private val config: ConversionConfig) {

    private val parser = MorpheParser()
    private val generator = NexFusionGenerator()
    private val builder = BundleBuilder(config)

    fun convert(): ConversionResult {
        println("📥 Parsing Morphe patches...")
        val morphePatches = parser.parseDirectory(config.inputDir, config.packageName)
        println("  Found ${morphePatches.size} patches")

        if (morphePatches.isEmpty()) {
            return ConversionResult(
                success = false,
                errors = listOf("No patches found for package: ${config.packageName}")
            )
        }

        val upstreamExperimental = parser.extractExperimentalTargetVersions(config.inputDir, config.packageName)
        val upstreamSupportedExperimental = upstreamExperimental - config.pinnedSupportedVersions.toSet()
        val effectiveConfig = if (config.targetVersions.isEmpty()) {
            val detected = parser.extractTargetVersions(config.inputDir, config.packageName)
            if (detected.isNotEmpty()) {
                println("  Auto-detected target versions: ${detected.joinToString(", ")}")
                config.copy(targetVersions = detected, experimentalVersions = upstreamSupportedExperimental)
            } else {
                config.copy(experimentalVersions = upstreamSupportedExperimental)
            }
        } else {
            config.copy(experimentalVersions = upstreamSupportedExperimental)
        }

        println("🔄 Converting to NexFusion format...")
        val basePatches = generator.convert(morphePatches)
        val aiPorter = AiPorter()
        val workingPatches = basePatches.toMutableList()
        if (aiPorter.isEnabled) {
            println("🤖 AI-assisted porting enabled (multi-provider fallback)...")
            for (i in workingPatches.indices) {
                if (!workingPatches[i].hasRuntimeHook) {
                    println("  Porting '${morphePatches[i].name}'...")
                    aiPorter.portPatch(morphePatches[i], workingPatches[i])?.let { ported ->
                        workingPatches[i] = ported
                    }
                }
            }
        }
        println("  Prepared ${workingPatches.size} patches")

        println("🏗️ Building .nxb bundle...")
        val builder = BundleBuilder(effectiveConfig)
        var result = builder.build(workingPatches)
        if (!result.success && builder.lastErrorOutput.contains("compileReleaseKotlin")) {
            val failedNames = workingPatches.filter { p ->
                p.aiPorted && builder.lastErrorOutput.contains("${p.name}.kt")
            }.map { it.name }.toSet()
            if (failedNames.isNotEmpty()) {
                println("  ⚠️ Compile error in AI-ported patches (${failedNames.joinToString()}), attempting 1 self-heal...")
                for (i in workingPatches.indices) {
                    val p = workingPatches[i]
                    if (p.name in failedNames) {
                        val healed = aiPorter.fixCompileError(p, builder.lastErrorOutput.takeLast(2500))
                        workingPatches[i] = healed ?: basePatches[i]
                    }
                }
                result = builder.build(workingPatches)
                if (!result.success) {
                    println("  ⚠️ Self-heal failed, reverting failing AI patches to safe stubs...")
                    for (i in workingPatches.indices) {
                        if (workingPatches[i].aiPorted && builder.lastErrorOutput.contains("${workingPatches[i].name}.kt")) {
                            workingPatches[i] = basePatches[i]
                        }
                    }
                    result = builder.build(workingPatches)
                }
            }
        }

        if (result.success) {
            val detHooked = workingPatches.filter { it.hasRuntimeHook && !it.aiPorted }
            val aiHooked = workingPatches.filter { it.hasRuntimeHook && it.aiPorted }
            val manual = workingPatches.filter { !it.hasRuntimeHook }
            val report = buildString {
                appendLine("### Conversion Report")
                appendLine("- **Total patches:** ${workingPatches.size}")
                appendLine("- **Deterministic runtime hooks:** ${detHooked.size}")
                appendLine("- **AI-ported runtime hooks:** ${aiHooked.size}")
                appendLine("- **Stubbed (needs manual porting):** ${manual.size}")
                if (manual.isNotEmpty()) {
                    appendLine()
                    appendLine("Patches requiring manual runtime porting:")
                    manual.forEach { appendLine("- ${it.description.ifBlank { it.name }}") }
                }
            }
            java.io.File(effectiveConfig.outputDir, "conversion-report.md").writeText(report)
        }

        return result
    }
}