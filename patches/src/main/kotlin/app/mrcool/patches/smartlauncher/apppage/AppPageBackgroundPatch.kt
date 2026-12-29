package app.mrcool.patches.smartlauncher.apppage

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.PatchException
import app.mrcool.patches.smartlauncher.shared.addSettingsRow
import app.mrcool.patches.smartlauncher.shared.references
import app.mrcool.patches.smartlauncher.smartLauncherUiPatch
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction35c

private const val BACKGROUND = "Lapp/mrcool/extension/smartlauncher/AppPageBackground;"
private const val DRAW = "$BACKGROUND->draw(Landroid/graphics/Canvas;Landroid/graphics/Paint;Landroid/graphics/drawable/Drawable;Ljava/lang/Object;)V"

private object Panel : Fingerprint(
    definingClass = "Lml8;", name = "<init>",
    parameters = listOf("I", "Landroid/view/ViewGroup;", "Lcl8;"), returnType = "V"
)

private object Transition : Fingerprint(
    definingClass = "Lpi0;", name = "V",
    parameters = listOf("Lcl8;", "Lcl8;", "F"), returnType = "V"
)

private object Backdrop : Fingerprint(
    definingClass = "Lwp6;", name = "draw",
    parameters = listOf("Landroid/graphics/Canvas;"), returnType = "V"
)

@Suppress("unused")
val appPageBackgroundPatch = smartLauncherUiPatch(
    name = "App page background",
    description = "Adjust dim and blur independently of Home under Settings → App page → App page background."
) {
    execute {
        checkBackdrop()
        if (Backdrop.method.instructions.any { it.references(DRAW) }) return@execute
        val panel = Panel.method
        val transition = Transition.method
        val backdrop = Backdrop.method
        val code = backdrop.instructions
        val paint = code.indexOfFirst { it.references("Llw0;->c(Landroid/graphics/Canvas;)Landroid/graphics/Paint;") }
        val draw = code.getOrNull(paint + 2) as? Instruction35c
        val styleStore = panel.instructions.indexOfFirst { it.references("Lml8;->c:Lcl8;") }
        if (styleStore < 0 || panel.instructions[styleStore].opcode != Opcode.IPUT_OBJECT ||
            panel.instructions.getOrNull(styleStore + 1)?.opcode != Opcode.SGET_OBJECT ||
            transition.implementation!!.registerCount != 15 ||
            !transition.instructions[1].references("Lwp6;") ||
            backdrop.implementation!!.registerCount != 6 || paint < 0 ||
            draw?.registerC != 5 || draw.registerD != 0 ||
            !code[paint + 2].references("Landroid/graphics/Canvas;->drawPaint(Landroid/graphics/Paint;)V")
        ) throw PatchException("Unexpected panel background in Smart Launcher build 034")

        // ml8.<init> reuses the int parameter register v1 for its d field near the end.
        // Register the panel before that overwrite so the verifier still sees p1 as an int.
        panel.addInstructions(styleStore + 1,
            "invoke-static {p1, p2, p3}, $BACKGROUND->panel(ILandroid/view/View;Ljava/lang/Object;)V")
        transition.addInstructions(2,
            "invoke-static {v0, p1, p2, p3}, $BACKGROUND->transition(Landroid/graphics/drawable/Drawable;Ljava/lang/Object;Ljava/lang/Object;F)V")

        // Keep the stock home paint, dimensions and shader intact. Only intercept the
        // second paint, which is the panel layer. v1 and v3 remain live below it.
        backdrop.replaceInstruction(paint + 2, "invoke-static {v5, v0, v4, v2}, $DRAW")
        backdrop.addInstructions(paint + 2, "sget-object v2, Lginlemon/flower/HomeScreen;->M0:Lhta;")
        addSettingsRow(
            BACKGROUND, "Lt72;", "Ask auto app sorting", "mrcool_app_page_background",
            "App page background", "0x7f080178", "0x7023d109"
        )
    }
}
