package app.mrcool.patches.smartlauncher.apppage

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.util.smali.ExternalLabel
import app.mrcool.patches.smartlauncher.shared.addSettingsRow
import app.mrcool.patches.smartlauncher.shared.references
import app.mrcool.patches.smartlauncher.smartLauncherUiPatch
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction

private const val ACTION = "Lapp/mrcool/extension/smartlauncher/MultipleApps;"
private const val DRAWER = "Lginlemon/flower/panels/drawer/view/Drawer;"
private const val VIEW = "Landroid/view/View;"

private class DrawerGesture(method: String) : Fingerprint(
    definingClass = DRAWER, name = method, parameters = listOf("I", VIEW), returnType = "V"
)

private object BindIcon : Fingerprint(
    definingClass = "Lcs3;", name = "s", returnType = "V",
    parameters = listOf("Ldp3;", "Z", "Lnm3;", "Lsh3;", "Lsh3;", "La5;", "Lo92;")
)

private object DrawerProgress : Fingerprint(
    definingClass = DRAWER, name = "W", parameters = listOf("F"), returnType = "V"
)

@Suppress("unused")
val multipleAppsPatch = smartLauncherUiPatch(
    name = "Select multiple apps",
    description = "Long-press an app, then tap more icons in the App page or a folder to act on them together."
) {
    execute {
        checkDrawer()
        val bind = BindIcon.method
        val mark = "$ACTION->bind(${VIEW}I)V"
        if (bind.instructions.any { it.references(mark) }) return@execute
        // ued.D copies the database ID from gm3.j() to pm3.a. Rebind the marker
        // whenever RecyclerView reuses an icon, even after a folder or sort change.
        val end = bind.instructions.lastIndex
        if (bind.instructions[end].opcode != Opcode.RETURN_VOID ||
            !bind.instructions[end - 1].references("Landroid/view/View;->setOnTouchListener(Landroid/view/View\$OnTouchListener;)V") ||
            bind.instructions.none { it.references("Lginlemon/flower/panels/drawer/view/DrawerItemView;->e:Lpm3;") }
        ) throw PatchException("Unexpected drawer icon binding")
        bind.addInstructions(end, """
            iget v3, v4, Lpm3;->a:I
            invoke-static {v9, v3}, $mark
        """.trimIndent())

        // Both gestures resolve the current row before branching by item type.
        // Only intercept actual apps. Keep folder navigation and shortcuts intact.
        for ((name, handler) in listOf("V" to "hold", "U" to "tap")) {
            val method = DrawerGesture(name).method
            val code = method.instructions
            val test = code.indexOfFirst { it.opcode == Opcode.INSTANCE_OF && it.references("Ly90;") }
            val row = code.getOrNull(test) as? TwoRegisterInstruction
            if (test < 2 || !code[test - 2].references("Lss3;->E(I)Lgm3;") ||
                code[test + 1].opcode != Opcode.IF_EQZ || row == null ||
                row.registerB != method.implementation!!.registerCount - 2
            ) throw PatchException("Unexpected drawer gesture $name")
            val result = row.registerA
            method.addInstructionsWithLabels(test + 2, """
                invoke-virtual {p1}, Lgm3;->j()I
                move-result v$result
                invoke-static {p0, v$result}, $ACTION->$handler(${VIEW}I)Z
                move-result v$result
                if-eqz v$result, :stock
                return-void
            """.trimIndent(), ExternalLabel("stock", code[test + 2]))
        }
        DrawerProgress.method.addInstructions(0, "invoke-static {p0, p1}, $ACTION->progress(${VIEW}F)V")
        addSettingsRow(
            ACTION, "Lt72;", "Ask auto app sorting", "mrcool_multiple_apps",
            "Select multiple apps", "0x7f08018c", "0x7023d10a"
        )
    }
}
