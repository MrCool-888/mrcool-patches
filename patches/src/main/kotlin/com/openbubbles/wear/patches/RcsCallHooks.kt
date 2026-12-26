package com.openbubbles.wear.patches

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.util.smali.ExternalLabel
import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.PatchException
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction3rc

private const val CONVERSATION = "Lcom/localob/messaging/app/messaging/ConversationViewScreenKt;"
private const val COMPOSER = "Landroidx/compose/runtime/Composer;"
private const val CHAT = "Lcom/localob/messaging/backend/domain/Chat;"
private const val FUNCTION0 = "Lkotlin/jvm/functions/Function0;"
private const val FUNCTION1 = "Lkotlin/jvm/functions/Function1;"
private const val STRING = "Ljava/lang/String;"
private const val GROUP = "Lcom/localob/messaging/app/messaging/GroupMembersKt;"
private const val DETAILS = "Lcom/localob/messaging/app/messaging/ChatSettingsScreenKt;"
private const val CALLS = "Lcom/openbubbles/wear/patch/RcsCalls;"
private const val GROUP_MEET = "Lcom/openbubbles/wear/patch/RcsGroupMeet;"
private const val RCS_CHATS = "Lcom/openbubbles/wear/patch/RcsChats;"

/** Hooks the stock header call controls; RcsCalls delegates unchanged for non-RCS chats. */
internal fun BytecodePatchContext.addRcsCallHooks() {
    val screen = mutableClassDefBy(CONVERSATION)
    val controls = screen.methods.singleOrNull {
        it.name == "ConversationViewBody\$lambda\$92\$4\$0\$1\$1\$4\$0\$5"
    } ?: throw PatchException("Missing RCS call controls")
    val instructions = controls.implementation?.instructions ?: throw PatchException("Missing RCS call control body")
    val buttonCalls = instructions.indices.filter {
        (instructions[it] as? ReferenceInstruction)?.reference.toString().contains("IconButtonKt;->IconButton(")
    }
    val starts = buttonCalls.map {
        val call = instructions[it] as? Instruction3rc
        if (call?.opcode != Opcode.INVOKE_STATIC_RANGE || call.registerCount != 10)
            throw PatchException("Unexpected header icon arguments")
        call.startRegister
    }
    val capability = instructions.indices.singleOrNull {
        (instructions[it] as? ReferenceInstruction)?.reference.toString() ==
            "Lcom/localob/messaging/app/messaging/PlatformActions;->getCanPlaceFaceTimeCalls()Z"
    } ?: throw PatchException("Missing native call capability check")
    val result = instructions[capability + 1]
    if (starts != listOf(5, 0) || controls.implementation!!.registerCount != 25 ||
        controls.parameterTypes.takeLast(2) != listOf(COMPOSER, "I") || result.opcode != Opcode.MOVE_RESULT ||
        (result as? OneRegisterInstruction)?.registerA != 15 || capability >= buttonCalls.first()) {
        throw PatchException("Unexpected RCS call control layout")
    }

    // Jump to the host's empty phone slot for groups. Keep its native video button.
    val emptyPhone = instructions[capability + 6]
    if (instructions[capability + 2].opcode != Opcode.CONST_STRING ||
        instructions[capability + 3].opcode != Opcode.IF_NEZ ||
        instructions[capability + 4].opcode != Opcode.IF_EQZ ||
        emptyPhone.opcode != Opcode.CONST ||
        (instructions[capability + 7] as? ReferenceInstruction)?.reference.toString() !=
            "$COMPOSER->startReplaceGroup(I)V") {
        throw PatchException("Unexpected header phone visibility branch")
    }

    // The phone and video slots have different callback, enabled and scratch registers.
    // Use each slot's live Composer so independent windows never share a call target.
    controls.addInstructions(buttonCalls[1], """
        invoke-static {v7}, $RCS_CHATS->currentChat($COMPOSER)$CHAT
        move-result-object v10
        invoke-static {v0, v10, v7}, $GROUP_MEET->video($FUNCTION0$CHAT$COMPOSER)$FUNCTION0
        move-result-object v0
        invoke-static {v2, v10}, $GROUP_MEET->enabled(Z$CHAT)Z
        move-result v2
    """.trimIndent())
    controls.addInstructions(buttonCalls[0], """
        invoke-static {v12}, $RCS_CHATS->currentChat($COMPOSER)$CHAT
        move-result-object v1
        invoke-static {v5, v1}, $CALLS->phone($FUNCTION0$CHAT)$FUNCTION0
        move-result-object v5
        invoke-static {v7, v1}, $CALLS->enabled(Z$CHAT)Z
        move-result v7
    """.trimIndent())
    controls.addInstructionsWithLabels(capability + 3, """
        invoke-static {v7}, $RCS_CHATS->currentChat($COMPOSER)$CHAT
        move-result-object v14
        invoke-static {v15, v14}, $GROUP_MEET->enabled(Z$CHAT)Z
        move-result v15
        invoke-static {v14}, $GROUP_MEET->available($CHAT)Z
        move-result v13
        if-nez v13, :empty_phone
    """.trimIndent(), ExternalLabel("empty_phone", emptyPhone))

    val icons = mutableClassDefBy("Lcom/localob/messaging/app/messaging/ComposableSingletons\$ConversationViewScreenKt;")
    fun label(name: String, text: String, hook: String) {
        val icon = icons.methods.single { it.name == name }
        val body = icon.implementation!!
        val index = body.instructions.indexOfFirst { (it as? ReferenceInstruction)?.reference?.toString() == text }
        if (index < 0 || (body.instructions[index] as? OneRegisterInstruction)?.registerA != 4 ||
            body.registerCount != 13 || icon.parameterTypes != listOf(COMPOSER, "I")) {
            throw PatchException("Unexpected $text icon label")
        }
        icon.addInstructions(index + 1, """
            invoke-static {v4, v11}, $CALLS->$hook($STRING$COMPOSER)$STRING
            move-result-object v4
        """.trimIndent())
    }
    label("lambda_1246243395\$lambda\$0", "Call", "phoneLabel")
    label("lambda_488773626\$lambda\$0", "FaceTime", "videoLabel")
    addDetailsActions()
    addMemberPicker()
}

private fun BytecodePatchContext.addDetailsActions() {
    val actions = mutableClassDefBy(DETAILS).methods.single { it.name == "ChatActions" }
    val body = actions.implementation!!
    fun ref(index: Int) = (body.instructions[index] as? ReferenceInstruction)?.reference.toString()
    if (body.registerCount != 40 || actions.parameterTypes.first() != CHAT ||
        ref(344) != "Call" || ref(490) != "Video" ||
        !ref(312).endsWith("->getCanPlaceCarrierCalls()Z") || !ref(429).endsWith("->getCanPlaceFaceTimeCalls()Z") ||
        listOf(356, 493).any { !ref(it).startsWith("$DETAILS->ChatAction-") ||
            (body.instructions[it] as? Instruction3rc)?.startRegister != 9 }) {
        throw PatchException("Unexpected chat details call actions")
    }

    // v29 is free after Color.copy and immediately precedes p0 (the current Chat).
    fun enable(reg: Int) = """
        move/from16 v29, v$reg
        invoke-static/range {v29 .. v30}, $CALLS->enabled(Z$CHAT)Z
        move-result v$reg
    """.trimIndent()
    fun action(hook: String) = """
        move-object/from16 v29, v10
        invoke-static/range {v29 .. v30}, $CALLS->actionLabel($STRING$CHAT)$STRING
        move-result-object v10
        move-object/from16 v29, v16
        invoke-static/range {v29 .. v30}, $CALLS->$hook($FUNCTION0$CHAT)$FUNCTION0
        move-result-object v16
    """.trimIndent()
    actions.addInstructions(493, action("video") + "\n" + enable(15))
    actions.addInstructions(431, enable(4))
    actions.addInstructions(356, action("phone"))
    actions.addInstructions(314, enable(8))
}

private fun BytecodePatchContext.addMemberPicker() {
    val details = mutableClassDefBy(DETAILS).methods.single { it.name == "ChatSettingsScreen\$lambda\$43" }
    val members = mutableClassDefBy(GROUP)
    val list = members.methods.single { it.name == "GroupMemberList" }
    val wrapper = classDefBy(CALLS).methods.single { it.name == "groupMembers" }
    val index = details.implementation!!.instructions.indexOfFirst {
        (it as? ReferenceInstruction)?.reference?.toString() == list.toString()
    }
    if (index < 0 || list.parameterTypes != wrapper.parameterTypes ||
        (details.implementation!!.instructions[index] as? Instruction3rc)?.startRegister != 0) {
        throw PatchException("Unexpected group member list")
    }
    details.replaceInstruction(index, "invoke-static/range {v0 .. v10}, $wrapper")

    val row = members.methods.single { it.name == "GroupMemberRow\$lambda\$8" }
    val body = row.implementation!!
    val picker = body.instructions[780] as? Instruction3rc
    val button = body.instructions[712] as? Instruction3rc
    if (body.registerCount != 57 || row.parameterTypes[3] != STRING ||
        picker?.startRegister != 0 || !picker.reference.toString().startsWith("$GROUP->MemberCallPicker(") ||
        button?.startRegister != 0 || !button.reference.toString().contains("IconButtonKt;->IconButton(")) {
        throw PatchException("Unexpected member call button")
    }
    // Keep the stock picker and dismissal callback. Drop its redundant third phone
    // option only when the two Google actions are available for this member.
    row.addInstructionsWithLabels(780, """
        move-object/from16 v8, v45
        invoke-static {v8, v5, v6}, $CALLS->memberCalls($STRING$FUNCTION0$COMPOSER)$FUNCTION1
        move-result-object v8
        if-eqz v8, :show_picker
        move-object v3, v8
        const/4 v1, 0x1
        const/4 v2, 0x0
    """.trimIndent(), ExternalLabel("show_picker", body.instructions[780]))
    row.addInstructions(712, """
        move-object/from16 v3, v45
        invoke-static {v0, v3, v11, v7}, $CALLS->memberMenu($FUNCTION0${STRING}Landroidx/compose/runtime/MutableState;$COMPOSER)$FUNCTION0
        move-result-object v0
        const/4 v3, 0x0
    """.trimIndent())

    val choices = members.methods.single { it.name == "MemberCallPicker\$lambda\$2" }
    val choiceBody = choices.implementation!!
    for (text in listOf("FaceTime Audio", "FaceTime Video")) {
        val label = choiceBody.instructions.indexOfFirst { (it as? ReferenceInstruction)?.reference?.toString() == text }
        if (label < 0 || choiceBody.registerCount != 17 || choices.parameterTypes[1] != FUNCTION1 ||
            (choiceBody.instructions[label] as? OneRegisterInstruction)?.registerA != 4) {
            throw PatchException("Unexpected member call label")
        }
        choices.addInstructions(label + 1, """
            invoke-static {v4, v12}, $CALLS->memberLabel($STRING$FUNCTION1)$STRING
            move-result-object v4
        """.trimIndent())
    }
}
