plugins {
    id("com.android.application") version "9.4.1" apply false
    id("org.jetbrains.kotlin.android") version "2.4.20" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.20" apply false
}

// Windows Java/tool argument files can corrupt non-ASCII classpaths. Keep generated
// output in an ASCII temporary path when the checkout name contains Chinese text.
if (System.getProperty("os.name").startsWith("Windows") && rootDir.path.any { it.code > 127 }) {
    val outputRoot = java.io.File(System.getProperty("java.io.tmpdir"), "qianzong-build-${rootDir.path.hashCode().toUInt()}")
    allprojects { layout.buildDirectory.set(java.io.File(outputRoot, if (project == rootProject) "root" else project.name)) }
}
