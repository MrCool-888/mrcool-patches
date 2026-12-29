extension { name = "extensions/smartlauncher.mpe" }
android {
    namespace = "app.mrcool.extension.smartlauncher"
    compileSdk = 35
    defaultConfig { minSdk = 32 }
}
// This existing harness uses small Android doubles and runs independently of AGP.
val widgetTestClasses = layout.buildDirectory.dir("widget-tests")
val compileWidgetTests by tasks.registering(JavaCompile::class) {
    source(
        "src/main/java/app/mrcool/extension/smartlauncher/WidgetConfiguration.java",
        "src/main/java/app/mrcool/extension/smartlauncher/WidgetSizing.java",
        "src/main/java/app/mrcool/extension/smartlauncher/BudsStackSizing.java",
        "src/test/java"
    )
    classpath = files()
    destinationDirectory.set(widgetTestClasses)
    sourceCompatibility = "17"
    targetCompatibility = "17"
}
tasks.register<JavaExec>("widgetTest") {
    dependsOn(compileWidgetTests)
    classpath = files(widgetTestClasses)
    mainClass.set("WidgetConfigurationJvmTest")
}

// Exercise the extension against small build-034 model doubles without installing an APK.
val appPageTestClasses = layout.buildDirectory.dir("app-page-tests")
val androidJar = androidComponents.sdkComponents.sdkDirectory.map { it.file("platforms/android-35/android.jar") }
val compileAppPageTests = tasks.register<JavaCompile>("compileAppPageTests") {
    source("src/appPageTest/java")
    for (name in listOf("Launcher034", "DrawerRepository", "AppPageBackground", "MultipleApps", "LockedAppAction")) {
        source("src/main/java/app/mrcool/extension/smartlauncher/$name.java")
    }
    classpath = files(androidJar)
    destinationDirectory.set(appPageTestClasses)
    sourceCompatibility = "17"
    targetCompatibility = "17"
}
val appPageTest = tasks.register<JavaExec>("appPageTest") {
    dependsOn(compileAppPageTests)
    classpath = files(appPageTestClasses, androidJar)
    mainClass.set("app.mrcool.extension.smartlauncher.AppPageJvmTest")
}
tasks.named("check") { dependsOn(appPageTest) }
