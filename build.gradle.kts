// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
  alias(libs.plugins.android.application) apply false
  alias(libs.plugins.kotlin.compose) apply false
  alias(libs.plugins.google.devtools.ksp) apply false
  alias(libs.plugins.secrets) apply false
  alias(libs.plugins.google.services) apply false
}

// Suppress benign KSP in-process teardown race on AWT-EventQueue-0 after KSP disposes its mock IntelliJ ApplicationManager
val previousUncaughtHandler = Thread.getDefaultUncaughtExceptionHandler()
Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
  val isBenignKspAwtTeardown =
    thread.name.startsWith("AWT-EventQueue") &&
      throwable is NullPointerException &&
      ((throwable.message?.contains("ksp.com.intellij.openapi.application.ApplicationManager") == true) ||
        throwable.stackTrace.any { it.className.startsWith("ksp.com.intellij.") })
  if (!isBenignKspAwtTeardown) {
    if (previousUncaughtHandler != null) {
      previousUncaughtHandler.uncaughtException(thread, throwable)
    } else {
      System.err.print("Exception in thread \"${thread.name}\" ")
      throwable.printStackTrace(System.err)
    }
  }
}
