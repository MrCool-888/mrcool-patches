package com.openbubbles.wear.patches

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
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
private const val CALLS = "Lcom/openbubbles/wear/patch/RcsCalls;"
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

    // The phone and video slots have different callback, enabled and scratch registers.
    // Use each slot's live Composer so independent windows never share a call target.
    controls.addInstructions(buttonCalls[1], """
        invoke-static {v7}, $RCS_CHATS->currentChat($COMPOSER)$CHAT
        move-result-object v10
        invoke-static {v0, v10}, $CALLS->video($FUNCTION0$CHAT)$FUNCTION0
        move-result-object v0
        invoke-static {v2, v10}, $CALLS->enabled(Z$CHAT)Z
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
    controls.addInstructions(capability + 2, """
        invoke-static {v7}, $RCS_CHATS->currentChat($COMPOSER)$CHAT
        move-result-object v14
        invoke-static {v15, v14}, $CALLS->enabled(Z$CHAT)Z
        move-result v15
    """.trimIndent())

    val icons = mutableClassDefBy("Lcom/localob/messaging/app/messaging/ComposableSingletons\$ConversationViewScreenKt;")
    val video = icons.methods.single { it.name == "lambda_488773626\$lambda\$0" }
    val body = video.implementation!!
    val label = body.instructions.indexOfFirst {
        (it as? ReferenceInstruction)?.reference?.toString() == "FaceTime"
    }
    if (label < 0 || (body.instructions[label] as? OneRegisterInstruction)?.registerA != 4 ||
        body.registerCount != 13 || video.parameterTypes != listOf(COMPOSER, "I")) {
        throw PatchException("Unexpected video icon label")
    }
    video.addInstructions(label + 1, """
        invoke-static {v4, v11}, $CALLS->videoLabel(Ljava/lang/String;$COMPOSER)Ljava/lang/String;
        move-result-object v4
    """.trimIndent())
}
