package app.mrcool.patches.smartlauncher.apphiding

import app.morphe.patcher.Fingerprint

internal class AppPageQuickSettingsFingerprint(build031: Boolean) : Fingerprint(
    definingClass = if (build031) "Lx19;" else "Lku8;",
    name = "d",
    parameters = listOf("I", "Z"),
    returnType = "Ljava/util/LinkedList;"
)

internal class ComposePopupFingerprint(build031: Boolean) : Fingerprint(
    definingClass = if (build031) "Lpmd;" else "Lww0;",
    name = if (build031) "j" else "o",
    parameters = if (build031) {
        listOf("Lw19;", "Lw45;", "Lmc7;", "Ljava/lang/String;", "Lsc7;", "J", "Lm;", "Lv82;", "I")
    } else {
        listOf("Lju8;", "Lny4;", "Lc67;", "Ljava/lang/String;", "Li67;", "J", "Ll;", "La62;", "I")
    },
    returnType = "V"
)

internal class ComposeMenuSectionFingerprint(build031: Boolean) : Fingerprint(
    definingClass = if (build031) "La6;" else "Lw5;",
    name = if (build031) "t" else "s",
    parameters = listOf("Ljava/lang/Object;", "Ljava/lang/Object;", "Ljava/lang/Object;"),
    returnType = "Ljava/lang/Object;"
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

internal object OpenHiddenAppsFingerprint : Fingerprint(
    definingClass = "Lapp/mrcool/extension/smartlauncher/HiddenApps;",
    name = "openDrawer",
    parameters = listOf("Landroid/view/View;"),
    returnType = "V"
)
