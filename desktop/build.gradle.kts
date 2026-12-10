plugins {
  alias(libs.plugins.kotlin.jvm)
  application
}

kotlin {
  jvmToolchain(17)
}

application {
  mainClass.set("com.mineskin4d.desktop.MineSkinDesktopAppKt")
}

dependencies {
  implementation(project(":core"))
  testImplementation(libs.junit)
}
