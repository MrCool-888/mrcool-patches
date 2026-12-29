package app.mrcool.patches.smartlauncher.autolock

import app.morphe.patcher.patch.BytecodePatchContext
import app.mrcool.patches.smartlauncher.shared.addSettingsRow

internal fun BytecodePatchContext.addAutoLockSettingsRow() = addSettingsRow(
    AUTO_LOCK_EXTENSION, "Lfia;", "advanced1", "mrcool_auto_lock",
    "Auto-lock home screen editing", "0x7f08021c", "0x7023d108"
)
