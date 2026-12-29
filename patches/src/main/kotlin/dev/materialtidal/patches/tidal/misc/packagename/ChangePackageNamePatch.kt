package dev.materialtidal.patches.tidal.misc.packagename

import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.document
import app.morphe.patcher.patch.mutableClassDefByOrNull
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.stringOption
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import dev.materialtidal.patches.shared.COMPATIBILITY_TIDAL
import org.w3c.dom.Element

private const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
private const val ORIGINAL_PACKAGE = "com.aspiro.tidal"

/**
 * Installs the patched app under its own package name and label, so it sits next to the official
 * TIDAL app instead of replacing it. Class names in the manifest are already fully qualified, so only
 * the package attribute, provider authorities, app-scoped permissions and labels change. The resource
 * table keeps "com.aspiro.tidal"; extension code resolves resources through ResPkg for that reason.
 */
@Suppress("unused")
val changePackageNamePatch = patch(
    name = "Change package and app name",
    description = "Installs as its own app (default: dev.memehammad.cider, named Cider) next to the official TIDAL app.",
    default = true,
) {
    category("Misc")
    compatibleWith(COMPATIBILITY_TIDAL)

    val packageNameOption by stringOption(
        key = "packageName",
        default = "dev.memehammad.cider",
        title = "Package name",
        description = "Android package name of the patched app. Use com.aspiro.tidal to replace the official app instead.",
        required = true,
    )

    val appNameOption by stringOption(
        key = "appName",
        default = "Cider",
        title = "App name",
        description = "Name shown under the launcher icon.",
        required = true,
    )

    execute {
        val newPackage = (packageNameOption ?: "dev.memehammad.cider").trim()
        rewritePackageLiterals(newPackage)
        val appName = (appNameOption ?: "Cider").trim()
        if (!Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$").matches(newPackage)) {
            throw PatchException("Invalid package name: $newPackage")
        }

        document("AndroidManifest.xml").use { doc ->
            val manifest = doc.documentElement
            val oldPackage = manifest.getAttribute("package").ifEmpty { ORIGINAL_PACKAGE }

            fun rename(value: String): String =
                if (value == oldPackage || value.startsWith("$oldPackage.")) newPackage + value.removePrefix(oldPackage) else value

            if (newPackage != oldPackage) {
                manifest.setAttribute("package", newPackage)

                val providers = doc.getElementsByTagName("provider")
                for (i in 0 until providers.length) {
                    val p = providers.item(i) as Element
                    val auth = p.getAttributeNS(ANDROID_NS, "authorities")
                    if (auth.isNotEmpty()) {
                        p.setAttributeNS(ANDROID_NS, "android:authorities", auth.split(';').joinToString(";") { rename(it) })
                    }
                }

                for (tag in listOf("permission", "uses-permission", "permission-tree", "permission-group")) {
                    val nodes = doc.getElementsByTagName(tag)
                    for (i in 0 until nodes.length) {
                        val n = nodes.item(i) as Element
                        val name = n.getAttributeNS(ANDROID_NS, "name")
                        if (name.startsWith("$oldPackage.")) n.setAttributeNS(ANDROID_NS, "android:name", rename(name))
                    }
                }

                for (tag in listOf("activity", "activity-alias", "service", "receiver", "provider")) {
                    val nodes = doc.getElementsByTagName(tag)
                    for (i in 0 until nodes.length) {
                        val n = nodes.item(i) as Element
                        val perm = n.getAttributeNS(ANDROID_NS, "permission")
                        if (perm.startsWith("$oldPackage.")) n.setAttributeNS(ANDROID_NS, "android:permission", rename(perm))
                        val affinity = n.getAttributeNS(ANDROID_NS, "taskAffinity")
                        if (affinity.isNotEmpty()) n.setAttributeNS(ANDROID_NS, "android:taskAffinity", rename(affinity))
                    }
                }
            }

            if (appName.isNotEmpty()) {
                val app = doc.getElementsByTagName("application").item(0) as Element
                val appLabel = app.getAttributeNS(ANDROID_NS, "label")
                app.setAttributeNS(ANDROID_NS, "android:label", appName)
                for (tag in listOf("activity", "activity-alias")) {
                    val nodes = doc.getElementsByTagName(tag)
                    for (i in 0 until nodes.length) {
                        val n = nodes.item(i) as Element
                        val label = n.getAttributeNS(ANDROID_NS, "label")
                        if (label.isNotEmpty() && label == appLabel) n.setAttributeNS(ANDROID_NS, "android:label", appName)
                    }
                }
            }
        }
    }
}

/** Classes that compare the process name with the literal package name at startup. */
private val PACKAGE_LITERAL_CLASSES = listOf(
    "Lcom/tidal/android/application/TidalApp;",
)

private fun rewritePackageLiterals(newPackage: String) {
    if (newPackage == ORIGINAL_PACKAGE) return
    for (type in PACKAGE_LITERAL_CLASSES) {
        val cls = mutableClassDefByOrNull(type) ?: continue
        for (m in cls.methods) {
            if (m.implementation == null) continue
            val hits = m.instructions.withIndex().filter { (_, insn) ->
                (insn.opcode == Opcode.CONST_STRING || insn.opcode == Opcode.CONST_STRING_JUMBO) &&
                    ((insn as ReferenceInstruction).reference as? StringReference)?.string == ORIGINAL_PACKAGE
            }.map { it.index }
            for (idx in hits) {
                val reg = (m.getInstruction(idx) as OneRegisterInstruction).registerA
                m.replaceInstruction(idx, "const-string v$reg, \"$newPackage\"")
            }
        }
    }
}
