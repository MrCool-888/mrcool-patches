package app.mrcool.patches.smartlauncher.autolock

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.booleanOption
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.intOption
import app.mrcool.patches.smartlauncher.shared.signature.disableSignatureCheckPatch
import app.mrcool.patches.smartlauncher.shared.smartLauncherExtensionPatch
import app.mrcool.patches.smartlauncher.smartLauncher
import com.android.tools.smali.dexlib2.Opcode

private object LauncherApplicationCreateFingerprint : Fingerprint(
    definingClass = "Lginlemon/flowerfree/SLApp;",
    name = "onCreate",
    parameters = emptyList(),
    returnType = "V"
)

@Suppress("unused")
val autoLockHomeScreenPatch = bytecodePatch(
    name = "Auto-lock home screen editing",
    description = "Re-locks home screen editing after a configurable timeout (15 minutes by default) or when the screen turns off.",
    default = false
) {
    compatibleWith(smartLauncher)
    dependsOn(smartLauncherExtensionPatch, disableSignatureCheckPatch)

    val timeoutMinutes by intOption(
        key = "timeoutMinutes",
        default = 15,
        title = "Re-lock after (minutes)",
        description = "Time after editing is unlocked. Set to 0 to turn off the timer.",
        validator = { it != null && it >= 0 }
    )
    val lockOnScreenOff by booleanOption(
        key = "lockOnScreenOff",
        default = true,
        title = "Re-lock when the screen turns off",
        description = "Automatically re-locks when the device goes to sleep, even if the timer is still running."
    )

    execute {
        val timeout = timeoutMinutes ?: 15
        val screenOff = lockOnScreenOff ?: true
        if (timeout == 0 && !screenOff) return@execute

        val method = LauncherApplicationCreateFingerprint.method
        val returnIndex = method.instructions.lastIndex
        if (method.instructions[returnIndex].opcode != Opcode.RETURN_VOID ||
            method.implementation!!.registerCount !in 3..16
        ) {
            throw PatchException("Unexpected Smart Launcher application onCreate instructions")
        }
        method.addInstructions(
            returnIndex,
            """
                const v0, $timeout
                const/4 v1, ${if (screenOff) 1 else 0}
                invoke-static {p0, v0, v1}, Lapp/mrcool/extension/smartlauncher/HomeScreenAutoLock;->install(Landroid/content/Context;IZ)V
            """.trimIndent()
        )
    }
}
