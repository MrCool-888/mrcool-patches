package app.mrcool.patches.smartlauncher.apphiding

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction35c
import app.mrcool.patches.smartlauncher.shared.signature.disableSignatureCheckPatch
import app.mrcool.patches.smartlauncher.shared.smartLauncherExtensionPatch
import app.mrcool.patches.smartlauncher.smartLauncher

private const val HIDDEN_APPS_MENU_ID = 0x7f13035a

@Suppress("unused")
val hideHiddenAppsPatch = bytecodePatch(
    name = "True app hiding",
    description = "Removes the Hidden apps entry from the App page menu and opens it with a 2-second long-press on the All apps tab."
) {
    compatibleWith(smartLauncher)
    dependsOn(smartLauncherExtensionPatch, disableSignatureCheckPatch)

    execute {
        // The menu list already contains the Hidden apps item; drop it from the array
        // passed to listOf while keeping the preceding Private space/Settings item.
        AppPageMenuFingerprint.apply {
            val hiddenIndex = method.instructions.indexOfFirst {
                it is NarrowLiteralInstruction && it.narrowLiteral == HIDDEN_APPS_MENU_ID
            }
            if (hiddenIndex < 0) throw PatchException("Hidden apps menu item not found")

            val arrayIndex = (hiddenIndex until method.instructions.size).firstOrNull {
                method.instructions[it].opcode == Opcode.FILLED_NEW_ARRAY
            } ?: throw PatchException("Hidden apps menu group not found")
            val array = method.instructions[arrayIndex] as? Instruction35c
            if (array == null || array.registerCount != 2) {
                throw PatchException("Unexpected Hidden apps menu group")
            }
            method.replaceInstruction(
                arrayIndex,
                "filled-new-array {v${array.registerC}}, [Lmu8;"
            )
        }

        // The first category tab is the All apps tab. Give it a hold gesture while
        // leaving normal taps to the stock category switching code.
        CategoryBarFingerprint.apply {
            method.addInstructions(
                method.instructions.size - 1,
                "invoke-static {p0}, Lapp/mrcool/extension/smartlauncher/HiddenApps;" +
                    "->attachLongPress(Landroid/view/ViewGroup;)V"
            )
        }
    }
}
