package app.mrcool.patches.smartlauncher.apphiding

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import app.mrcool.patches.smartlauncher.shared.signature.disableSignatureCheckPatch
import app.mrcool.patches.smartlauncher.shared.smartLauncherExtensionPatch
import app.mrcool.patches.smartlauncher.smartLauncher

private const val EXTENSION = "Lapp/mrcool/extension/smartlauncher/HiddenApps;"

@Suppress("unused")
val hideHiddenAppsPatch = bytecodePatch(
    name = "True app hiding",
    description = "Adds a Hidden apps toggle to the launcher settings. While enabled, the App page menu entry is removed and a 2-second hold on All apps opens it."
) {
    compatibleWith(smartLauncher)
    dependsOn(smartLauncherExtensionPatch, disableSignatureCheckPatch)

    execute {
        // Filter the finished menu list at runtime so the entry comes back as soon as
        // the settings toggle is turned off.
        AppPageMenuFingerprint.apply {
            val menuIndex = method.instructions.indexOfLast {
                it.opcode == Opcode.NEW_INSTANCE &&
                    (it as ReferenceInstruction).reference.toString() == "Lku8;"
            }
            if (menuIndex < 0) throw PatchException("App page menu not found")
            method.addInstructions(
                menuIndex,
                """
                    invoke-static {}, Lsz1;->y()Lginlemon/flower/App;
                    move-result-object v1
                    invoke-static {v1, v0}, $EXTENSION->filterMenu(Landroid/content/Context;Ljava/util/List;)V
                """.trimIndent()
            )
        }

        // Custom-drawn category bar: track the hold on the bar and only arm it over tab 0.
        CategoryBarFingerprint.apply {
            method.addInstructions(
                method.instructions.size - 1,
                "invoke-static {p0}, $EXTENSION->attachLongPress(Landroid/view/ViewGroup;)V"
            )
        }

        // Fallback for drawer styles without an All apps category tab: the page title.
        // Attach right after the super constructor; p0 is reused for strings later,
        // which would make the verifier reject the call if injected at the end.
        DrawerPanelFingerprint.apply {
            val superIndex = method.instructions.indexOfFirst {
                it.opcode == Opcode.INVOKE_DIRECT &&
                    (it as ReferenceInstruction).reference.toString().startsWith("Lt35;-><init>")
            }
            if (superIndex < 0) throw PatchException("DrawerPanel super constructor not found")
            method.addInstructions(
                superIndex + 1,
                "invoke-static {p0}, $EXTENSION->attachDrawer(Landroid/view/View;)V"
            )
        }

        // Labelled category tabs: give the stock touch listener a chance to see the hold.
        DrawerItemTouchFingerprint.apply {
            method.addInstructionsWithLabels(
                0,
                """
                    invoke-static/range {p1 .. p2}, $EXTENSION->handleItemTouch(Landroid/view/View;Landroid/view/MotionEvent;)Z
                    move-result v0
                    if-eqz v0, :stock
                    const/4 v0, 0x1
                    return v0
                """.trimIndent(),
                ExternalLabel("stock", method.instructions.first())
            )
        }

        // Add the persistent toggle to the Manage hidden apps screen.
        HiddenAppsActivityFingerprint.apply {
            method.addInstructions(
                method.instructions.size - 1,
                "invoke-static {p0}, $EXTENSION->installToggle(Landroid/app/Activity;)V"
            )
        }
    }
}
