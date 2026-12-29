package app.mrcool.patches.smartlauncher.shared

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.PatchException
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction

private const val LIST = "Ljava/util/List;"
private const val OBJECT = "Ljava/lang/Object;"

private class SettingsFingerprint(settingsClass: String, marker: String) : Fingerprint(
    definingClass = settingsClass,
    name = "invoke",
    parameters = emptyList(),
    returnType = OBJECT,
    strings = listOf(marker)
)

private data class SettingsSymbols(
    val listFactory: String,
    val row: String,
    val contentLambda: String,
    val rowFunction: String,
    val clickFunction: String,
    val composer: String,
    val contextLocal: String,
    val rowRenderer: String,
    val unit: String
)

private val settings = SettingsSymbols(
    listFactory = "Lik0;->I0([Ljava/lang/Object;)Ljava/util/List;",
    row = "Lh72;",
    contentLambda = "Ll72;",
    rowFunction = "Lu45;",
    clickFunction = "Lc45;",
    composer = "Lwa2;",
    contextLocal = "Lsw;->b:Laib;",
    rowRenderer = "Lko1;->a(Lfm7;Ljava/lang/String;Ljava/lang/String;Ljava/lang/Integer;Ldz1;ZZLc45;Lwa2;II)V",
    unit = "Lodc;"
)

internal fun BytecodePatchContext.addSettingsRow(
    extension: String,
    provider: String,
    marker: String,
    key: String,
    title: String,
    icon: String,
    composeKey: String,
) {
    val rowType = extension.dropLast(1) + "\$SettingsRow;"
    val actionType = extension.dropLast(1) + "\$SettingsAction;"
    val addRow = "$extension->addSettingsRow($LIST)$LIST"
    val symbols = settings
    SettingsFingerprint(provider, marker).apply {
        val advancedIndex = stringMatches.single().index
        val instructions = method.instructions
        val returnIndex = (advancedIndex + 1..instructions.lastIndex).firstOrNull {
            instructions[it].opcode == Opcode.RETURN_OBJECT
        } ?: throw PatchException("$provider settings list not found")
        // Several patches can wrap the same settings list. Validate the whole chain.
        var cursor = returnIndex
        while (cursor >= advancedIndex + 2 &&
            instructions[cursor - 1].opcode == Opcode.MOVE_RESULT_OBJECT
        ) {
            val call = instructions[cursor - 2]
            if (call.references(addRow)) return
            if (call.references(symbols.listFactory)) break
            if (listOf("MultipleApps", "AppPageBackground").none {
                call.references("Lapp/mrcool/extension/smartlauncher/$it;->addSettingsRow($LIST)$LIST")
            }) throw PatchException("Unexpected $provider settings wrapper")
            cursor -= 2
        }
        if (cursor < advancedIndex + 2 ||
            instructions[cursor - 1].opcode != Opcode.MOVE_RESULT_OBJECT ||
            !instructions[cursor - 2].references(symbols.listFactory)
        ) {
            throw PatchException("Unexpected $provider settings list")
        }
        val listRegister = (instructions[returnIndex] as OneRegisterInstruction).registerA
        method.addInstructions(
            returnIndex,
            """
                invoke-static/range {v$listRegister .. v$listRegister}, $addRow
                move-result-object v$listRegister
            """.trimIndent()
        )
    }

    // Wrap the custom row in the launcher's own settings model and Compose lambda.
    mutableClassDefBy(extension).addBridge(
        "addSettingsRow", listOf(LIST), LIST, 5,
        """
            new-instance v0, $rowType
            invoke-direct {v0}, $rowType-><init>()V
            new-instance v1, ${symbols.contentLambda}
            const/4 v2, 0x0
            const v3, $composeKey
            invoke-direct {v1, v0, v2, v3}, ${symbols.contentLambda}-><init>(Ljava/lang/Object;ZI)V
            new-instance v0, ${symbols.row}
            const-string v2, "$key"
            invoke-direct {v0, v2, v1}, ${symbols.row}-><init>(Ljava/lang/String;${symbols.contentLambda})V
            invoke-static {p0, v0}, $extension->insertSettingsRow($LIST$OBJECT)$LIST
            move-result-object v0
            return-object v0
        """.trimIndent(), isStatic = true
    )

    val row = mutableClassDefBy(rowType)
    row.interfaces.add(symbols.rowFunction)
    row.addBridge(
        "invoke", listOf(OBJECT, OBJECT, OBJECT), OBJECT, 15,
        """
            move-object v8, p2
            check-cast v8, ${symbols.composer}
            sget-object v0, ${symbols.contextLocal}
            invoke-virtual {v8, v0}, ${symbols.composer}->j(Landroidx/compose/runtime/f;)Ljava/lang/Object;
            move-result-object v0
            check-cast v0, Landroid/content/Context;
            new-instance v7, $actionType
            invoke-direct {v7, v0}, $actionType-><init>(Landroid/content/Context;)V

            const/4 v0, 0x0
            const-string v1, "$title"
            const/4 v2, 0x0
            const v3, $icon
            invoke-static {v3}, Ljava/lang/Integer;->valueOf(I)Ljava/lang/Integer;
            move-result-object v3
            const/4 v4, 0x0
            const/4 v5, 0x1
            const/4 v6, 0x1
            const/16 v9, 0x0
            const/16 v10, 0x11
            invoke-static/range {v0 .. v10}, ${symbols.rowRenderer}
            sget-object v0, ${symbols.unit}->a:${symbols.unit}
            return-object v0
        """.trimIndent()
    )

    val action = mutableClassDefBy(actionType)
    action.interfaces.add(symbols.clickFunction)
    action.addBridge(
        "invoke", emptyList(), OBJECT, 2,
        """
            invoke-virtual {p0}, $actionType->open()V
            sget-object v0, ${symbols.unit}->a:${symbols.unit}
            return-object v0
        """.trimIndent()
    )
}
