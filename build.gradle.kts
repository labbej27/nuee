plugins {
    id("com.android.application") version "9.5.3" apply false
    id("org.jetbrains.kotlin.android") version "2.5.0" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0" apply false
}

// Optionnel : sortir les fichiers de compilation d'un dossier synchronisé (iCloud…).
// Dans local.properties : buildRoot=/chemin/vers/un/dossier
val localProps = java.util.Properties().apply {
    val f = rootDir.resolve("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
localProps.getProperty("buildRoot")?.let { root ->
    allprojects { layout.buildDirectory.set(file("$root/${if (this == rootProject) "root" else name}")) }
}
