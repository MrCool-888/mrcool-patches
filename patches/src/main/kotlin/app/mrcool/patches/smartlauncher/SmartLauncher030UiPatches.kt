package app.mrcool.patches.smartlauncher

import app.mrcool.patches.smartlauncher.apphiding.hideHiddenAppsPatch
import app.mrcool.patches.smartlauncher.autolock.autoLockHomeScreenPatch
import app.mrcool.patches.smartlauncher.pro.enableProPatch
import app.mrcool.patches.smartlauncher.widgets.fixBudsWidgetPatch

@Suppress("unused")
val autoLockHomeScreenPatch = autoLockHomeScreenPatch(false)

@Suppress("unused")
val enableProPatch = enableProPatch(false)

@Suppress("unused")
val fixBudsWidgetPatch = fixBudsWidgetPatch(false)

@Suppress("unused")
val hideHiddenAppsPatch = hideHiddenAppsPatch(false)
