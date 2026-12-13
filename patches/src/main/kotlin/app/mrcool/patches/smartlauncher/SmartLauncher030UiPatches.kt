package app.mrcool.patches.smartlauncher

import app.mrcool.patches.smartlauncher.apphiding.hideHiddenAppsPatch
import app.mrcool.patches.smartlauncher.autolock.autoLockHomeScreenPatch
import app.mrcool.patches.smartlauncher.pro.enableProPatch
import app.mrcool.patches.smartlauncher.shared.signature.disableSignatureCheckPatch
import app.mrcool.patches.smartlauncher.widgets.fixBudsWidgetPatch

@Suppress("unused")
val autoLockHomeScreenPatch = autoLockHomeScreenPatch(false, disableSignatureCheckPatch)

@Suppress("unused")
val enableProPatch = enableProPatch(false, disableSignatureCheckPatch)

@Suppress("unused")
val fixBudsWidgetPatch = fixBudsWidgetPatch(false, disableSignatureCheckPatch)

@Suppress("unused")
val hideHiddenAppsPatch = hideHiddenAppsPatch(false, disableSignatureCheckPatch)
