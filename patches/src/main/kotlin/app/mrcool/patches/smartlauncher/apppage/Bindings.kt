package app.mrcool.patches.smartlauncher.apppage

import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.PatchException
import com.android.tools.smali.dexlib2.AccessFlags

// The application is obfuscated. Check the reflective host calls at patch time,
// where a changed prototype can be reported before the user opens the picker.
private fun BytecodePatchContext.requireMembers(owner: String, vararg required: String) {
    val definition = classDefBy("L$owner;")
    val members = definition.methods.filter { AccessFlags.PUBLIC.isSet(it.accessFlags) }
        .map { "${it.name}(${it.parameterTypes.joinToString("")})${it.returnType}" }.toMutableSet()
    definition.fields.forEach { members.add("${it.name}:${it.type}") }
    for (member in required) {
        if (member !in members) throw PatchException("Missing Smart Launcher build 034 binding $owner.$member")
    }
}

private fun BytecodePatchContext.checkCoroutines() {
    requireMembers("kotlinx/coroutines/BuildersKt", "runBlocking(Lqk2;Ls45;)Ljava/lang/Object;")
    requireMembers("kotlinx/coroutines/Dispatchers", "getIO()Lkotlinx/coroutines/CoroutineDispatcher;")
    requireMembers("s45", "invoke(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;")
    if (classDefBy("Leb6;").superclass != "Lzi2;") throw PatchException("Unexpected launcher continuation")
}

internal fun BytecodePatchContext.checkBackdrop() {
    checkCoroutines()
    requireMembers("wp6", "d:Lwcc;")
    requireMembers("hta", "n:Landroid/graphics/Bitmap;", "t(Landroid/graphics/Bitmap;IILzi2;)Ljava/lang/Object;",
        "s(Landroid/graphics/Bitmap;IILlcc;)V")
    requireMembers("scc", "b()I", "c()I", "d()Llcc;", "e()I", "f()I")
}

internal fun BytecodePatchContext.checkDrawer() {
    checkCoroutines()
    requireMembers("nr3", "a:Lnr3;", "c:Lqi3;", "w(Lzi2;)Ljava/io/Serializable;",
        "G(ILzi2;Ljava/lang/String;Ljava/lang/String;)Ljava/lang/Object;",
        "J(Ljava/util/AbstractList;Ljava/lang/Integer;Ljava/lang/Integer;Lzi2;)Ljava/lang/Object;",
        "k(ILzi2;Ljava/lang/String;)Ljava/lang/Object;", "V(Lfn1;Lzi2;)Ljava/lang/Object;")
    requireMembers("ui3", "d(Lzi2;)Ljava/lang/Object;")
    requireMembers("fn1", "c:Z")
    requireMembers("in1", "a:Ljava/lang/String;", "b:Ljava/lang/String;")
    requireMembers("rw0", "<init>(Ljava/util/List;ZLyi2;)V")
    requireMembers("gm3", "j()I", "c()Ljava/lang/String;", "n()Ljava/lang/String;", "p()Ljava/lang/Integer;")
    requireMembers("y90", "d:Lginlemon/library/models/AppModel;")
    requireMembers("ginlemon/library/models/AppModel", "a:Ljava/lang/String;", "c:I")
    requireMembers("ginlemon/flower/HomeScreen", "B()Ljm8;")
    requireMembers("jm8", "l(I)Lml8;")
    requireMembers("ml8", "b:Landroid/view/ViewGroup;")
    val panels = "ginlemon/flower/panels/superWidgetPanel"
    requireMembers("zk5", "J:L$panels/WidgetPager;")
    requireMembers("$panels/WidgetPager", "u()L$panels/WidgetPage;")
    requireMembers("$panels/WidgetPage", "m()Lhc5;")
    requireMembers("ginlemon/flower/cellLayout/CellLayout", "a:Ldo1;")
    requireMembers("do1", "a:I", "b:I")
    requireMembers("hc5", "a:I", "b:I", "d:Ljava/util/ArrayList;", "e:Ljava/util/ArrayList;")
    requireMembers("fmb", "b()Lzn1;")
    requireMembers("yb5", "<init>(II)V", "a(II[F)Z", "e(Lzn1;Z)V")
    requireMembers("zn1", "<init>(FFII)V")
    requireMembers("z39", "<init>(IILzn1;I)V", "a:I", "c:Lzn1;")
    requireMembers("ik5", "t(Lginlemon/library/models/AppModel;Ljava/lang/String;ILe49;Lzi2;)Ljava/lang/Object;")
}
