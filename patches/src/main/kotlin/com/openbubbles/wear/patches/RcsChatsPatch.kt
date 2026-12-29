package com.openbubbles.wear.patches

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.util.smali.ExternalLabel
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.resourcePatch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction35c
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction3rc
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction22x

private const val UI = "Lcom/localob/messaging/app/messaging/"
private const val SCREEN = "Lcom/localob/messaging/app/messaging/ConversationViewScreenKt;"
private const val CHAT = "Lcom/localob/messaging/backend/domain/Chat;"
private const val MERGED = "Lcom/localob/messaging/backend/domain/MergedChat;"
private const val OUTBOUND = "Lcom/localob/messaging/backend/domain/MergedChat\$Outbound;"
private const val ADAPTER = "Lcom/localob/messaging/backend/domain/MorpheRcsRoute;"
private const val PICKER = "Lcom/localob/messaging/app/messaging/ContactPickerState;"
private const val STATE = "Lcom/localob/messaging/app/messaging/composer/MessageComposerState;"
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
    description = "Shows direct RCS chats as DMs, opens Phone and Meet, and adds message type and bubble color options to Morphe settings.",
) {
    compatibleWith(openBubblesCompatibility)
    dependsOn(sharedSettingsPatch, rcsManifest)
    execute {
        val app = mutableClassDefBy("Lcom/localob/messaging/app/LocalObApplication;")
        val startup = app.methods.single { it.name == "onCreate" && it.parameterTypes.isEmpty() }
        startup.addInstructions(1, "invoke-static/range {p0 .. p0}, $RCS->initialize(Landroid/content/Context;)V")
        val sync = mutableClassDefBy("Lcom/localob/messaging/backend/gmessages/GoogleSync;")
        val conversation = "Lcom/localob/messaging/backend/rust/GmConversation;"
        val describeLinked = sync.methods.single {
            it.name == "describe" && it.parameterTypes.map { type -> type.toString() } ==
                listOf("Lcom/localob/messaging/backend/db/GoogleChat;", conversation)
        }
        describeLinked.addInstructions(0, "invoke-static/range {p2 .. p2}, " +
            "Lcom/openbubbles/wear/patch/ImportedPairs;->observe($conversation)V")
        linkRcsThread()
        addTransportPlaceholder()
        addRcsIdentityHooks()
        filterRcsInbox()
        addArchiveRow()
        val notifications = mutableClassDefBy("Lcom/localob/messaging/app/notifications/ChatNotifications;")
        val avatar = notifications.methods.single { it.name == "groupAvatar" }
        val fill = avatar.refs("Landroid/graphics/Canvas;->drawColor(I)V").single()
        val paint = avatar.implementation!!.instructions[fill] as Instruction35c
        if (paint.opcode != Opcode.INVOKE_VIRTUAL || paint.registerCount != 2) {
            throw PatchException("Unexpected group avatar background")
        }
        avatar.replaceInstruction(fill, "invoke-static {v${paint.registerC}, v${paint.registerD}}, " +
            "Lcom/openbubbles/wear/patch/RcsNotification;->background(Landroid/graphics/Canvas;I)V")
        val describe = notifications.methods.single { it.name == "describe" }
        for (index in describe.refs("$CHAT->getParticipantsFlow()$FLOW")) {
            val ins = describe.implementation!!.instructions[index]
            val reg = if (ins is Instruction3rc) ins.startRegister else (ins as Instruction35c).registerC
            describe.replaceInstruction(index, "invoke-static/range {v$reg .. v$reg}, $RCS->participants($CHAT)$FLOW")
        }
        addRcsColorHooks()
        addRcsCallHooks()
        addRcsRecovery()
    }
}

// Keep the original notification and its cancellation path. Only the positive
// InUseElsewhere emission can schedule a retry, never an arbitrary Apple push.
private fun BytecodePatchContext.addRcsRecovery() {
    val notification = "Lcom/localob/messaging/app/notifications/GoogleMessagesNotification"
    val signature = "($notification;Landroid/content/Context;)V"
    val show = "$notification;->access\$show$signature"
    val recovery = "Lcom/openbubbles/wear/patch/RcsRecovery;"
    val state = "Lcom/localob/messaging/backend/gmessages/GoogleMessages\$State;"
    val mapper = mutableClassDefBy("$notification\$follow\$\$inlined\$map\$1\$2;")
        .methods.single { it.name == "emit" }
    val cast = mapper.refs(state).single { mapper.implementation!!.instructions[it].opcode == Opcode.CHECK_CAST }
    val reg = (mapper.implementation!!.instructions[cast] as OneRegisterInstruction).registerA
    mapper.addInstructions(cast + 1, "invoke-static/range {v$reg .. v$reg}, $recovery->onState($state)V")
    val collector = mutableClassDefBy("$notification\$follow\$3;").methods.single {
        it.name == "emit" && it.parameterTypes.firstOrNull()?.toString() == "Z"
    }
    val index = collector.refs(show).single()
    val call = collector.implementation!!.instructions[index] as? Instruction35c
        ?: throw PatchException("Unexpected Google Messages warning call")
    if (call.opcode != Opcode.INVOKE_STATIC || call.registerCount != 2)
        throw PatchException("Unexpected Google Messages warning parameters")
    val original = mutableClassDefBy(recovery).methods.single { it.name == "showOriginal" }
    original.addInstructions(0, """
        invoke-static/range {p0 .. p1}, $show
        return-void
    """.trimIndent())
    collector.replaceInstruction(index, "invoke-static {v${call.registerC}, v${call.registerD}}, " +
        "$recovery->onConflict$signature")
}

// Filter only the inbox's local sibling list. The original list also serves message routing.
private fun BytecodePatchContext.filterRcsInbox() {
    val helper = "Lcom/openbubbles/wear/patch/RcsInbox;"
    val stored = "Lcom/localob/messaging/backend/db/StoredChat;"
    val filter = mutableClassDefBy("Lcom/localob/messaging/backend/db/CanonicalChatFilter;")
    val canonical = filter.methods.single { it.name == "isCanonical" && it.parameterTypes.first().toString() == stored }
    val body = canonical.implementation!!
    val first = body.instructions.first()
    val cast = canonical.refs("Ljava/util/List;").single { body.instructions[it].opcode == Opcode.CHECK_CAST }
    val rows = (body.instructions[cast] as OneRegisterInstruction).registerA
    fun MutableMethod.filterList(index: Int, register: Int, name: String) {
        addInstructions(index, """
            invoke-static/range {v$register .. v$register}, $helper->$name(Ljava/util/List;)Ljava/util/List;
            move-result-object v$register
        """.trimIndent())
    }
    canonical.filterList(cast + 1, rows, "visible")
    canonical.addInstructionsWithLabels(0, """
        invoke-static/range {p1 .. p1}, $helper->hidden($stored)Z
        move-result v0
        if-eqz v0, :original
        sget-object v0, Ljava/lang/Boolean;->FALSE:Ljava/lang/Boolean;
        return-object v0
    """.trimIndent(), ExternalLabel("original", first))

    val service = "Lcom/localob/messaging/backend/merge/MergedBackendService;"
    val pins = mutableClassDefBy(service).methods.single { it.name == "computePinnedChats" }
    val result = pins.refs("$service->pinnedRows()Ljava/util/List;").single() + 1
    val instruction = pins.implementation!!.instructions[result]
    if (instruction.opcode != Opcode.MOVE_RESULT_OBJECT) throw PatchException("Unexpected pinned chat list")
    pins.filterList(result + 1, (instruction as OneRegisterInstruction).registerA, "pinned")

    val archive = "Lcom/openbubbles/wear/patch/InboxArchive;"
    val pager = mutableClassDefBy(service).methods.single { it.name == "chatPager\$lambda\$2" }
    val pinnedList = mutableClassDefBy(UI + "ChatListScreenKt;").methods.single {
        it.name == "ChatListScreen\$lambda\$8"
    }
    for (method in listOf(pager, pinnedList)) {
        val body = method.implementation!!
        val end = body.instructions.indices.single { body.instructions[it].opcode == Opcode.RETURN_OBJECT }
        val reg = (body.instructions[end] as OneRegisterInstruction).registerA
        val range = "{v$reg .. v$reg}"
        if (method == pager) {
            method.addInstructions(end, "invoke-static/range $range, $archive->track(Landroidx/paging/PagingSource;)V")
        } else {
            method.addInstructions(end, """
                invoke-static/range $range, $archive->pins(Ljava/util/List;)Ljava/util/List;
                move-result-object v$reg
            """.trimIndent())
        }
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

// MergedBackendService wraps even a single GoogleChat when opening it. Read the same
// route as the native composer. Never call threadForNextMessage, which can create a chat.
private fun BytecodePatchContext.linkRcsThread() {
    val route = classDefBy(MERGED).methods.single { it.name == "access\$outbound" }
    // getThread is nullable during a service switch. getAt is the host's
    // existing member for presentation and must never drive the send route.
    for ((method, getter) in listOf("thread" to "getThread", "displayMember" to "getAt")) {
        val thread = classDefBy(OUTBOUND).methods.single { it.name == getter }
        val adapter = mutableClassDefBy(ADAPTER).methods.single { it.name == method }
        val original = adapter.implementation!!.instructions.singleOrNull()
        if (route.parameterTypes != listOf(MERGED) || route.returnType != OUTBOUND ||
            thread.parameterTypes.isNotEmpty() || thread.returnType != CHAT ||
            adapter.parameterTypes != listOf(MERGED) || adapter.returnType != CHAT ||
            adapter.implementation!!.registerCount != 1 || original?.opcode != Opcode.RETURN_OBJECT) {
            throw PatchException("Unexpected merged chat route")
        }
        adapter.addInstructions(0, """
            invoke-static {v0}, $route
            move-result-object v0
            invoke-virtual {v0}, $thread
            move-result-object v0
        """.trimIndent())
    }
}

private fun BytecodePatchContext.addTransportPlaceholder() {
    // Only replace the default string. Keep explicit placeholders such as inline edits.
    val field = mutableClassDefBy(UI + "composer/MessageComposerBarKt;").methods.single {
        it.name == "StyledMessageTextField-GHTll3U"
    }
    val body = field.implementation!!
    val label = field.refs("Message").single()
    val state = body.instructions.first() as? Instruction22x
    val composer = field.refs("$COMPOSER->startRestartGroup(I)$COMPOSER").single()
    if (field.parameterTypes.first() != STATE || state?.registerA != 1 || state.registerB != 64 ||
        (body.instructions[composer + 1] as? OneRegisterInstruction)?.registerA != 12 ||
        (body.instructions[label] as? OneRegisterInstruction)?.registerA != 3 ||
        body.instructions[label - 1].opcode != Opcode.IF_EQZ) {
        throw PatchException("Unexpected message placeholder registers")
    }
    field.addInstructions(label + 1, """
        invoke-static {v1, v12}, $RCS->placeholder($STATE$COMPOSER)Ljava/lang/String;
        move-result-object v3
    """.trimIndent())

    // The new-conversation composer has a separate provider and may have no chat yet.
    val draft = mutableClassDefBy(UI + "NewChatScreenKt;").methods.single {
        it.name == "NewChatScreen\$lambda\$47\$0\$1"
    }
    val provider = draft.refs("$PROVIDER($VALUE$CONTENT$COMPOSER" + "I)V").single()
    draft.call(provider, Opcode.INVOKE_STATIC, 1, 2, 0, 3)
    if (draft.parameterTypes.first() != PICKER || draft.parameterTypes[5] != CHAT ||
        draft.implementation!!.registerCount - draft.parameterTypes.size != 26) {
        throw PatchException("Unexpected recipient picker registers")
    }
    draft.replaceInstruction(provider, "invoke-static {v1, v2, v0, v3}, $PROVIDER([$VALUE$CONTENT$COMPOSER" + "I)V")
    draft.addInstructions(provider, """
        move-object/from16 v4, p0
        move-object/from16 v5, p5
        invoke-static {v1, v4, v5}, $RCS->draftValues($VALUE$PICKER$CHAT)[$VALUE
        move-result-object v1
    """.trimIndent())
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
    views("GroupMembersKt", "GroupMemberList", 1)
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
        body.registerCount - root.parameterTypes.size != 46 || root.parameterTypes.first() != CHAT ||
        root.parameterTypes[4] != STATE) {
        throw PatchException("Unexpected conversation CompositionLocal registers")
    }
    // v4..v6 are free once the content lambda has captured its arguments.
    // Keep the invite tied to this conversation's composer, including in split screen.
    root.replaceInstruction(provide - 1, "move-object/from16 v4, v45")
    root.addInstructions(provide, """
        move-object/from16 v5, p0
        move-object/from16 v6, p4
        invoke-static {v4, v5, v6}, Lcom/openbubbles/wear/patch/RcsGroupMeet;->conversation([$VALUE$CHAT$STATE)[$VALUE
        move-result-object v2
    """.trimIndent())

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

    fun reactionAccent(name: String, composer: Int, flags: Int) {
        val method = screen.methods.single { it.name == name }
        val accent = method.refs("$THEME->getOwnAccentColor($COMPOSER" + "I)J").single()
        method.call(accent, Opcode.INVOKE_STATIC, composer, flags)
        method.replaceInstruction(accent, "invoke-static {v$composer, v$flags}, " +
            "$RCS->reactionAccent($COMPOSER" + "I)J")
    }
    reactionAccent("ReactionBadges", 5, 2)
    reactionAccent("ReactionOverlay\$lambda\$62\$21", 10, 14)

    val fill = mutableClassDefBy(THEME).methods.single { it.name == "bubbleFillColor" }
    val color = fill.refs("$THEME->getSmsAccentColor($COMPOSER" + "I)J").single()
    fill.call(color, Opcode.INVOKE_STATIC, 5, 6)
    val result = fill.implementation!!.instructions[color + 1]
    if (result.opcode != Opcode.MOVE_RESULT_WIDE ||
        (result as? OneRegisterInstruction)?.registerA != 3) {
        throw PatchException("Unexpected native SMS accent result")
    }
    fill.addInstructions(color + 2, """
        invoke-static {v3, v4, v5}, $RCS->bubbleColor(J$COMPOSER)J
        move-result-wide v3
    """.trimIndent())
    // Keep LocalIsSms intact for routing and the composer. Only branch around the green fill.
    val sms = fill.refs("Ljava/lang/Boolean;->booleanValue()Z").single()
    fill.call(sms, Opcode.INVOKE_VIRTUAL, 3)
    val branch = fill.implementation!!.instructions[sms + 2]
    if (branch.opcode != Opcode.IF_EQZ || (branch as? OneRegisterInstruction)?.registerA != 3 || sms >= color) {
        throw PatchException("Unexpected native outgoing bubble branch")
    }
    fill.addInstructions(sms + 2, """
        invoke-static {v3}, $RCS->useSmsAccent(Z)Z
        move-result v3
    """.trimIndent())
}
