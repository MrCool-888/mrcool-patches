package app.mrcool.patches.smartlauncher.apphiding

import app.morphe.patcher.Fingerprint

internal object AppPageMenuFingerprint : Fingerprint(
    parameters = listOf("Lzs9;", "Z", "Z", "Lqua;"),
    returnType = "Lku8;"
)

internal object CategoryBarFingerprint : Fingerprint(
    definingClass = "Lginlemon/flower/panels/drawer/category/CategoryLayout;",
    name = "t",
    parameters = listOf(),
    returnType = "V"
)

internal object DrawerItemTouchFingerprint : Fingerprint(
    definingClass = "Lxf3;",
    name = "onTouch",
    parameters = listOf("Landroid/view/View;", "Landroid/view/MotionEvent;"),
    returnType = "Z"
)

internal object HiddenAppsActivityFingerprint : Fingerprint(
    definingClass = "Lginlemon/flower/preferences/activities/HiddenAppsActivity;",
    name = "onCreate",
    parameters = listOf("Landroid/os/Bundle;"),
    returnType = "V"
)

internal object DrawerPanelFingerprint : Fingerprint(
    definingClass = "Lginlemon/flower/panels/drawer/DrawerPanel;",
    name = "<init>",
    parameters = listOf("Landroid/content/Context;", "Landroid/util/AttributeSet;"),
    returnType = "V"
)
