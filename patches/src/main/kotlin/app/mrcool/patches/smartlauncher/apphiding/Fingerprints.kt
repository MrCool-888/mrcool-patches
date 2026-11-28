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
