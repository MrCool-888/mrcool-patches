package com.openbubbles.wear.patches

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.resourcePatch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction35c
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction3rc
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction22x

private const val UI = "Lcom/localob/messaging/app/messaging/"
private const val SCREEN = "Lcom/localob/messaging/app/messaging/ConversationViewScreenKt;"
private const val CHAT = "Lcom/localob/messaging/backend/domain/Chat;"
private const val MESSAGE = "Lcom/localob/messaging/backend/domain/Message;"
private const val RCS = "Lcom/openbubbles/wear/patch/RcsChats;"
private const val FLOW = "Lkotlinx/coroutines/flow/StateFlow;"
private const val COMPOSER = "Landroidx/compose/runtime/Composer;"
private const val LOCAL = "Landroidx/compose/runtime/ProvidableCompositionLocal;"
private const val VALUE = "Landroidx/compose/runtime/ProvidedValue;"
private const val PROVIDER = "Landroidx/compose/runtime/CompositionLocalKt;->CompositionLocalProvider"
private const val THEME = "Lcom/localob/messaging/app/theme/MessagingThemeKt;"
private const val CONTENT = "Lkotlin/jvm/functions/Function2;"

private val rcsManifest = resourcePatch {
    execute {
        document("AndroidManifest.xml").use { addPatchMarker(it, "com.openbubbles.wear.patch.RCS_CHATS") }
    }
}

@Suppress("unused")
val rcsChatsPatch = bytecodePatch(
    name = "RCS chat controls",
    description = "Shows direct RCS chats as DMs, opens Phone and Google Meet, and adds outgoing bubble colors to Morphe patches.",
) {
    compatibleWith(openBubblesCompatibility)
    dependsOn(sharedSettingsPatch, rcsManifest)
    execute {
        val app = mutableClassDefBy("Lcom/localob/messaging/app/LocalObApplication;")
        val startup = app.methods.single { it.name == "onCreate" && it.parameterTypes.isEmpty() }
        startup.addInstructions(1, "invoke-static/range {p0 .. p0}, $RCS->initialize(Landroid/content/Context;)V")
        addRcsIdentityHooks()
        addRcsColorHooks()
        addRcsCallHooks()
    }
}

private fun MutableMethod.refs(target: String) = implementation!!.instructions.mapIndexedNotNull { index, ins ->
    index.takeIf { (ins as? ReferenceInstruction)?.reference?.toString() == target }
}

private fun MutableMethod.call(index: Int, opcode: Opcode, vararg registers: Int): Instruction35c {
    val call = implementation!!.instructions[index] as? Instruction35c
    if (call?.opcode != opcode || call.registerCount != registers.size ||
        listOf(call.registerC, call.registerD, call.registerE, call.registerF, call.registerG)
            .take(registers.size) != registers.toList()) {
        throw PatchException("Unexpected RCS invocation at $name index $index")
    }
    return call
}

private fun BytecodePatchContext.addRcsIdentityHooks() {
    // Only replace view reads. Never mutate GoogleChat, merge chats or change a send target.
    fun views(type: String, name: String, participants: Int, group: Int = 0, handles: Int = 0) {
        val method = mutableClassDefBy(UI + type + ";").methods.single { it.name == name }
        fun redirect(from: String, to: String, result: String, count: Int) {
            val sites = method.refs("$CHAT->$from()$result")
            if (sites.size != count) throw PatchException("Unexpected $from site count in $name")
            for (index in sites) {
                val ins = method.implementation!!.instructions[index]
                val reg = when {
                    ins is Instruction35c && ins.opcode == Opcode.INVOKE_INTERFACE && ins.registerCount == 1 ->
                        ins.registerC
                    ins is Instruction3rc && ins.opcode == Opcode.INVOKE_INTERFACE_RANGE && ins.registerCount == 1 ->
                        ins.startRegister
                    else -> throw PatchException("Unexpected $from instruction in $name")
                }
                method.replaceInstruction(index, "invoke-static/range {v$reg .. v$reg}, $RCS->$to($CHAT)$result")
            }
        }
        redirect("getParticipantsFlow", "participants", FLOW, participants)
        redirect("isGroup", "isGroup", "Z", group)
        redirect("getHandlesFlow", "handles", FLOW, handles)
    }
    views("ChatAvatarKt", "ChatAvatar--jt2gSs", 1, 1)
    views("ChatTitleKt", "rememberChatIdentity", 1, 1, 1)
    views("ChatTitleKt", "rememberChatContact", 0, handles = 1)
    views("ChatSettingsScreenKt", "ChatSettingsScreen", 1, 1)
    views("ChatSettingsScreenKt", "ChatSettingsScreen\$lambda\$43", 0, handles = 1)
    views("ChatListScreenKt", "PinnedChatTile-jfnsLPA", 1, 1)
    views("ConversationViewScreenKt", "ConversationViewBody", 1, 1)
    views("ConversationViewScreenKt", "MessageList", 2)
    views("ConversationViewScreenKt", "ThreadOverlay", 1)
    views("ConversationViewScreenKt", "ReactionOverlayBubble", 1)
}

private fun BytecodePatchContext.addRcsColorHooks() {
    val screen = mutableClassDefBy(SCREEN)
    val root = screen.methods.single { it.name == "ConversationViewBody\$lambda\$92" }
    val provide = root.refs("$PROVIDER([$VALUE$CONTENT$COMPOSER" + "I)V").single()
    root.call(provide, Opcode.INVOKE_STATIC, 2, 0, 3, 1)
    val body = root.implementation!!
    val move = body.instructions[provide - 1] as? Instruction22x
    if (move?.opcode != Opcode.MOVE_OBJECT_FROM16 || move.registerA != 2 || move.registerB != 45 ||
        body.registerCount - root.parameterTypes.size != 46 || root.parameterTypes.first() != CHAT) {
        throw PatchException("Unexpected conversation CompositionLocal registers")
    }
    // v45 is the native locals array, immediately followed by p0 (the current chat).
    root.replaceInstruction(provide - 1, "invoke-static/range {v45 .. v46}, $RCS->withChat([$VALUE$CHAT)[$VALUE")
    root.addInstructions(provide, "move-result-object v2")

    fun row(name: String, message: Int, local: Int, flag: Int, value: Int, content: Int, composer: Int, flags: Int) {
        val method = screen.methods.single { it.name == name }
        val start = method.refs("$THEME->getLocalIsSms()$LOCAL").single()
        val getGuid = method.refs("$MESSAGE->getChatGuid()Ljava/lang/String;").single { it in start..start + 10 }
        method.call(getGuid, Opcode.INVOKE_INTERFACE, message)
        val creates = method.refs("$LOCAL->provides(Ljava/lang/Object;)$VALUE").single { it == start + 11 }
        method.call(creates, Opcode.INVOKE_VIRTUAL, local, flag)
        val provider = method.refs("$PROVIDER($VALUE$CONTENT$COMPOSER" + "I)V").single { it > creates }
        method.call(provider, Opcode.INVOKE_STATIC, value, content, composer, flags)
        method.replaceInstruction(creates, "invoke-static {v$local, v$flag, v$message}, " +
            "$RCS->messageValues($LOCAL" + "Ljava/lang/Boolean;$MESSAGE)[$VALUE")
        method.replaceInstruction(provider, "invoke-static {v$value, v$content, v$composer, v$flags}, " +
            "$PROVIDER([$VALUE$CONTENT$COMPOSER" + "I)V")
    }
    row("MessageList\$lambda\$72\$0\$3\$0\$6", 7, 9, 10, 2, 0, 3, 1)
    row("ThreadOverlay\$lambda\$39\$1\$1\$0\$1", 11, 0, 1, 0, 1, 4, 2)

    val fill = mutableClassDefBy(THEME).methods.single { it.name == "bubbleFillColor" }
    val color = fill.refs("$THEME->getSmsAccentColor($COMPOSER" + "I)J").single()
    fill.call(color, Opcode.INVOKE_STATIC, 5, 6)
    val result = fill.implementation!!.instructions[color + 1]
    if (result.opcode != Opcode.MOVE_RESULT_WIDE ||
        (result as? com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction)?.registerA != 3) {
        throw PatchException("Unexpected native SMS accent result")
    }
    fill.addInstructions(color + 2, """
        invoke-static {v3, v4, v5}, $RCS->bubbleColor(J$COMPOSER)J
        move-result-wide v3
    """.trimIndent())
}
