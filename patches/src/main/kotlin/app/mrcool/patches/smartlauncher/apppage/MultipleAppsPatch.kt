package app.mrcool.patches.smartlauncher.apppage

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.util.smali.ExternalLabel
import app.mrcool.patches.smartlauncher.shared.addBridge
import app.mrcool.patches.smartlauncher.shared.addSettingsRow
import app.mrcool.patches.smartlauncher.shared.references
import app.mrcool.patches.smartlauncher.smartLauncherUiPatch
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction35c

private const val ACTION = "Lapp/mrcool/extension/smartlauncher/MultipleApps;"
private const val DRAWER = "Lginlemon/flower/panels/drawer/view/Drawer;"
private const val VIEW = "Landroid/view/View;"

private const val CALLBACK = "Lapp/mrcool/extension/smartlauncher/MultipleApps\$MenuAction;"
private const val LIST = "Ljava/util/List;"
private const val ITEM = "Lkf7;"
private const val ADD = "$ACTION->append(${LIST}Lqc0;Lgm3;Lik5;)$LIST"
private const val TEXT = "Ljava/lang/String;"

private object Popup : Fingerprint(
    definingClass = "Lcs1;", name = "M", returnType = "V",
    parameters = listOf(
        "Lkotlinx/coroutines/CoroutineScope;", "Landroid/content/Context;", "Landroid/view/View;",
        "Lgm3;", "Lik5;", "Lwc0;"
    )
)

private class MenuLabel(owner: String, method: String, args: List<String>) : Fingerprint(
    definingClass = owner, name = method, parameters = listOf(ITEM) + args, returnType = "V"
)

private object DrawerTap : Fingerprint(
    definingClass = DRAWER, name = "U", parameters = listOf("I", VIEW), returnType = "V"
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
    description = "Choose Select multiple from an app’s long-press menu, then tap more icons in the App page or a folder to act on them together."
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

        // Intercept taps on apps only while a selection is active.
        val tap = DrawerTap.method
        val code = tap.instructions
        val test = code.indexOfFirst { it.opcode == Opcode.INSTANCE_OF && it.references("Ly90;") }
        val row = code.getOrNull(test) as? TwoRegisterInstruction
        if (test < 2 || !code[test - 2].references("Lss3;->E(I)Lgm3;") ||
            code[test + 1].opcode != Opcode.IF_EQZ || row == null ||
            row.registerB != tap.implementation!!.registerCount - 2
        ) throw PatchException("Unexpected drawer tap")
        val result = row.registerA
        tap.addInstructionsWithLabels(test + 2, """
            invoke-virtual {p1}, Lgm3;->j()I
            move-result v$result
            invoke-static {p0, v$result}, $ACTION->tap(${VIEW}I)Z
            move-result v$result
            if-eqz v$result, :stock
            return-void
        """.trimIndent(), ExternalLabel("stock", code[test + 2]))
        DrawerProgress.method.addInstructions(0, "invoke-static {p0, p1}, $ACTION->progress(${VIEW}F)V")
        val popup = Popup.method
        val popupCode = popup.instructions
        if (popupCode.any { it.references(ADD) }) return@execute
        val divider = popupCode.indexOfFirst { it.references("Ljpa;") && it.opcode == Opcode.NEW_INSTANCE }
        val publish = popupCode.indexOfFirst { it.references("Lqc0;->e(${LIST})V") }
        val setter = popupCode.getOrNull(publish) as? Instruction35c
        if (popup.implementation!!.registerCount != 26 || divider < 0 || publish <= divider ||
            setter?.registerC != 2 || setter.registerD != 0 ||
            !popupCode[publish - 2].references("Lik0;->I0([Ljava/lang/Object;)$LIST") ||
            !popupCode[divider + 1].references("Ljava/lang/Object;-><init>()V") ||
            popupCode[divider + 2].opcode != Opcode.IF_EQZ
        ) throw PatchException("Unexpected Smart Launcher drawer actions")

        // Both long-press paths converge here. The last stock action reuses p3 and p4.
        // Preserve the actual model and Home repository across both branches.
        popup.addInstructions(publish, """
            move-object/from16 v10, v16
            invoke-static {v0, v2, v15, v10}, $ADD
            move-result-object v0
        """.trimIndent())
        popup.addInstructions(divider + 2, """
            move-object/from16 v15, p3
            move-object/from16 v16, p4
        """.trimIndent())

        addSettingsRow(
            ACTION, "Lt72;", "Ask auto app sorting", "mrcool_multiple_apps",
            "Select multiple apps", "0x7f08018c", "0x7023d10a"
        )
        val action = mutableClassDefBy(ACTION)
        val callback = mutableClassDefBy(CALLBACK)
        callback.interfaces.add("Lc45;")
        action.addBridge("append", listOf(LIST, "Lqc0;", "Lgm3;", "Lik5;"), LIST, 11, """
            instance-of v0, p2, Ly90;
            if-eqz v0, :skip
            iget-boolean v0, p1, Lqc0;->q:Z
            if-eqz v0, :skip
            iget-object v0, p1, Lqc0;->n:Landroid/content/Context;
            invoke-static {v0}, $ACTION->enabled(Landroid/content/Context;)Z
            move-result v1
            if-eqz v1, :skip
            invoke-static {v0}, Lgd7;->z(Landroid/content/Context;)Lginlemon/flower/HomeScreen;
            move-result-object v0
            invoke-virtual {p2}, Lgm3;->j()I
            move-result v1
            new-instance v4, $CALLBACK
            invoke-direct {v4, v0, p1, p3, v1}, $CALLBACK-><init>(Landroid/app/Activity;Ljava/lang/Object;Ljava/lang/Object;I)V
            new-instance v0, Lkf7;
            const v1, 0x7f08018c
            const v2, 0x7f120710
            const/16 v3, 0x1c
            const/4 v5, 0x0
            invoke-direct/range {v0 .. v5}, Lkf7;-><init>(IIILc45;Ljava/lang/String;)V
            new-instance v6, Ljava/util/ArrayList;
            invoke-direct {v6, p0}, Ljava/util/ArrayList;-><init>(Ljava/util/Collection;)V
            const/4 v1, 0x0
            invoke-virtual {v6, v1, v0}, Ljava/util/ArrayList;->add(ILjava/lang/Object;)V
            return-object v6
            :skip
            return-object p0
        """.trimIndent(), isStatic = true)
        callback.addBridge("invoke", emptyList(), "Ljava/lang/Object;", 2, """
            iget-object v0, p0, $CALLBACK->popup:Ljava/lang/Object;
            check-cast v0, Lqc0;
            invoke-virtual {v0}, Li39;->a()V
            invoke-virtual {p0}, $CALLBACK->open()V
            sget-object v0, Lodc;->a:Lodc;
            return-object v0
        """.trimIndent())

        // The stock model only accepts resource IDs. Replace the resolved title
        // solely for our callback, including compact and accessible menu layouts.
        action.addBridge("title", listOf(ITEM, TEXT), TEXT, 3, """
            iget-object v0, p0, Lkf7;->f:Lc45;
            instance-of v0, v0, $CALLBACK
            if-eqz v0, :stock
            const-string p1, "Select multiple"
            :stock
            return-object p1
        """.trimIndent(), isStatic = true)
        listOf(
            MenuLabel("Lal0;", "k", listOf("Lc45;", "Lwa2;", "I")),
            MenuLabel("Lal0;", "l", listOf("J", "J", "Lfm7;", "Lwa2;", "I")),
            MenuLabel("Lv78;", "d", listOf("Lwa2;", "I"))
        ).forEach { fingerprint ->
            val method = fingerprint.method
            val body = method.instructions
            val index = body.indexOfFirst { it.references("Lkf7;->b:I") }
            val item = (body.getOrNull(index) as? TwoRegisterInstruction)?.registerB
            val load = (index + 1..index + 2).firstOrNull {
                body.getOrNull(it)?.references("Lxi8;->H(ILwa2;)$TEXT") == true
            } ?: throw PatchException("Menu title resolver not found")
            val result = (body[load + 1] as OneRegisterInstruction).registerA
            if (item == null || result == item || result > 15) throw PatchException("Unexpected menu title registers")
            method.addInstructions(load + 2, """
                invoke-static {v$item, v$result}, $ACTION->title($ITEM$TEXT)$TEXT
                move-result-object v$result
            """.trimIndent())
        }
    }
}
