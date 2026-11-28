/**
 * Copyright 2026 Hoo-dles
 * https://github.com/hoo-dles/morphe-patches
 */

package app.mrcool.patches.smartlauncher.pro

import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.smali.ExternalLabel
import app.mrcool.patches.smartlauncher.shared.signature.disableSignatureCheckPatch
import app.mrcool.patches.smartlauncher.smartLauncher

@Suppress("unused")
val enableProPatch = bytecodePatch(
    name = "Enable Pro",
    description = "Enables app features locked behind the subscription paywall."
) {
    compatibleWith(smartLauncher)

    dependsOn(disableSignatureCheckPatch)

    execute {
        // Play Billing has no purchases for a sideloaded app, so the lifetime entitlement
        // always reads false. Make that one item report enabled; purchased subscriptions
        // and feature packs keep their stored state.
        LifetimePurchasableItemGetFingerprint.apply {
            val activationField = classDef.fields.first { it.name == "a" && it.type == "Ljava/lang/String;" }
            method.addInstructionsWithLabels(
                0,
                """
                    iget-object v0, p0, ${classDef.type}->${activationField.name}:Ljava/lang/String;
                    const-string v1, "lifetime"
                    invoke-virtual {v0, v1}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
                    move-result v0
                    if-eqz v0, :stock
                    const/4 v0, 0x1
                    return v0
                """.trimIndent(),
                ExternalLabel("stock", method.instructions.first())
            )
        }
    }
}
