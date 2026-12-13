package app.mrcool.patches.smartlauncher

import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.BytecodePatchBuilder
import app.morphe.patcher.patch.Compatibility
import app.morphe.patcher.patch.Patch
import app.morphe.patcher.patch.bytecodePatch
import app.mrcool.patches.smartlauncher.shared.smartLauncherExtensionPatch

internal val smartLauncher = Compatibility(
    name = "Smart Launcher",
    packageName = "ginlemon.flowerfree",
    targets = listOf(AppTarget("6.6 build 030"))
)

private val smartLauncher031 = Compatibility(
    name = "Smart Launcher",
    packageName = "ginlemon.flowerfree",
    targets = listOf(
        AppTarget(
            "6.6 build 031",
            versionCode = 660310,
            isExperimental = true,
            description = "Bytecode-verified. Launch requires a signing certificate accepted by Smart Launcher."
        )
    )
)

internal fun smartLauncherUiPatch(
    name: String,
    description: String,
    build031: Boolean,
    default: Boolean = true,
    vararg extraDependencies: Patch<*>,
    block: BytecodePatchBuilder.() -> Unit
) = bytecodePatch(
    name = if (build031) "$name (build 031)" else name,
    description = description,
    default = default && !build031
) {
    compatibleWith(if (build031) smartLauncher031 else smartLauncher)
    dependsOn(smartLauncherExtensionPatch, *extraDependencies)
    block()
}
