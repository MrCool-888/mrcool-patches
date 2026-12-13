package app.mrcool.patches.smartlauncher.widgets

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.methodCall
import com.android.tools.smali.dexlib2.Opcode

internal object WidgetConfigurationFingerprint : Fingerprint(
    definingClass = "Lginlemon/flower/appWidget/AppWidgetEncapsulationActivity;",
    name = "onCreate",
    parameters = listOf("Landroid/os/Bundle;"),
    returnType = "V",
    filters = listOf(
        methodCall(
            definingClass = "Landroid/appwidget/AppWidgetHost;",
            name = "startAppWidgetConfigureActivityForResult",
            opcode = Opcode.INVOKE_VIRTUAL_RANGE
        )
    )
)

internal class WidgetReconfigurationFingerprint(build031: Boolean) : Fingerprint(
    definingClass = if (build031) "Ly0d;" else null,
    name = if (build031) "a" else "invoke",
    parameters = if (build031) listOf("La1d;", "Lg0d;") else emptyList(),
    returnType = if (build031) "V" else "Ljava/lang/Object;",
    filters = listOf(
        methodCall(
            definingClass = "Landroid/appwidget/AppWidgetHost;",
            name = "startAppWidgetConfigureActivityForResult",
            opcode = Opcode.INVOKE_VIRTUAL_RANGE
        )
    )
)

internal class WidgetSizeUpdateFingerprint(build031: Boolean) : Fingerprint(
    definingClass = if (build031) "Ll2d;" else "Lupc;",
    name = "e",
    parameters = listOf("Landroid/content/Context;", "I", if (build031) "Lf85;" else "Lg15;", "F", "F", "Z"),
    returnType = "V",
    strings = listOf("Cannot update widget size"),
    filters = listOf(
        methodCall(
            definingClass = "Landroid/appwidget/AppWidgetManager;",
            name = "getAppWidgetOptions",
            opcode = Opcode.INVOKE_VIRTUAL
        )
    )
)

internal class WidgetSizeInvalidationFingerprint(build031: Boolean) : Fingerprint(
    definingClass = if (build031) "Lbsb;" else "Ld8c;",
    name = "invokeSuspend",
    parameters = listOf("Ljava/lang/Object;"),
    returnType = "Ljava/lang/Object;",
    strings = listOf("appWidgetSizes"),
    filters = listOf(
        methodCall(
            definingClass = "Landroid/appwidget/AppWidgetManager;",
            name = "updateAppWidgetOptions",
            opcode = Opcode.INVOKE_VIRTUAL
        )
    )
)
