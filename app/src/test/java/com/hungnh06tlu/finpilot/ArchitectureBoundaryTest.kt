package com.hungnh06tlu.finpilot

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Verifies 4-layer Gradle and source import boundaries (ADR-013 to ADR-017)
 * and zero excluded Firebase/Gemini artifacts in module build files.
 */
class ArchitectureBoundaryTest {

  private fun projectRoot(): File {
    var current: File? = File(".").canonicalFile
    while (current != null) {
      if (File(current, "settings.gradle.kts").exists()) {
        return current
      }
      current = current.parentFile
    }
    error("Unable to locate project root containing settings.gradle.kts")
  }

  private fun kotlinSources(moduleDir: File): List<File> {
    val srcDir = File(moduleDir, "src/main")
    if (!srcDir.exists()) return emptyList()
    return srcDir.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
  }

  @Test
  fun domainModuleHasNoAndroidUiGoogleOrStorageImports() {
    val root = projectRoot()
    val domainSources = kotlinSources(File(root, "domain"))
    assertTrue("Expected at least one Kotlin source in :domain", domainSources.isNotEmpty())

    val forbiddenPrefixes =
      listOf(
        "import android.",
        "import androidx.",
        "import com.google.",
        "import java.io.",
        "import okhttp3.",
        "import retrofit2.",
        "import com.hungnh06tlu.finpilot.application.",
        "import com.hungnh06tlu.finpilot.infrastructure.",
        "import com.hungnh06tlu.finpilot.presentation.",
      )

    for (file in domainSources) {
      val lines = file.readLines()
      for (prefix in forbiddenPrefixes) {
        assertTrue(
          "Forbidden import ($prefix) in ${file.path}",
          lines.none { it.trim().startsWith(prefix) },
        )
      }
    }
  }

  @Test
  fun applicationModuleHasNoUiAndroidOrGoogleImports() {
    val root = projectRoot()
    val appLayerSources = kotlinSources(File(root, "application"))
    assertTrue("Expected at least one Kotlin source in :application", appLayerSources.isNotEmpty())

    val forbiddenPrefixes =
      listOf(
        "import android.",
        "import androidx.",
        "import com.google.",
        "import okhttp3.",
        "import retrofit2.",
        "import com.hungnh06tlu.finpilot.infrastructure.",
        "import com.hungnh06tlu.finpilot.presentation.",
      )

    for (file in appLayerSources) {
      val lines = file.readLines()
      for (prefix in forbiddenPrefixes) {
        assertTrue(
          "Forbidden import ($prefix) in ${file.path}",
          lines.none { it.trim().startsWith(prefix) },
        )
      }
    }
  }

  @Test
  fun presentationOutsideCompositionRootRemainsIsolatedAndCompositionRootFollowsAdr019() {
    val root = projectRoot()
    val appSources = kotlinSources(File(root, "app"))
    assertTrue("Expected at least one Kotlin source in :app", appSources.isNotEmpty())

    val compositionSources =
      appSources.filter {
        it.invariantSeparatorsPath.contains("/src/main/java/com/hungnh06tlu/finpilot/composition/")
      }
    val nonCompositionSources =
      appSources.filterNot {
        it.invariantSeparatorsPath.contains("/src/main/java/com/hungnh06tlu/finpilot/composition/")
      }

    assertTrue("Expected at least one composition-root source in :app", compositionSources.isNotEmpty())
    assertTrue("Expected non-composition presentation sources in :app", nonCompositionSources.isNotEmpty())

    val nonCompositionForbidden =
      listOf(
        "import com.hungnh06tlu.finpilot.domain.",
        "import com.hungnh06tlu.finpilot.infrastructure.",
        "import com.hungnh06tlu.finpilot.application.port.",
        "import com.google.firebase.",
        "import com.google.api.services.drive.",
        "import com.google.android.gms.",
        "import androidx.credentials.",
        "import com.google.android.libraries.identity.googleid.",
        "import okhttp3.",
      )

    for (file in nonCompositionSources) {
      val lines = file.readLines()
      for (prefix in nonCompositionForbidden) {
        assertTrue(
          "Forbidden import ($prefix) in presentation/non-composition file ${file.path}",
          lines.none { it.trim().startsWith(prefix) },
        )
      }
    }

    val compositionForbidden =
      listOf(
        "import com.hungnh06tlu.finpilot.domain.",
        "import com.google.firebase.",
        "import com.google.api.services.drive.",
        "import retrofit2.",
        "import androidx.compose.",
      )

    for (file in compositionSources) {
      val lines = file.readLines()
      assertTrue(
        "Composition root file must declare composition package: ${file.path}",
        lines.any { it.trim() == "package com.hungnh06tlu.finpilot.composition" },
      )
      for (prefix in compositionForbidden) {
        assertTrue(
          "Forbidden import ($prefix) in composition root ${file.path}",
          lines.none { it.trim().startsWith(prefix) },
        )
      }
    }
  }

  @Test
  fun gradleBuildFilesExcludeFirebaseAndGeminiPlugins() {
    val root = projectRoot()
    val buildFiles =
      listOf(
        File(root, "build.gradle.kts"),
        File(root, "settings.gradle.kts"),
        File(root, "gradle.properties"),
        File(root, "gradle/libs.versions.toml"),
        File(root, "app/build.gradle.kts"),
        File(root, "domain/build.gradle.kts"),
        File(root, "application/build.gradle.kts"),
        File(root, "infrastructure/build.gradle.kts"),
      )

    for (file in buildFiles) {
      assertTrue("Missing Gradle file: ${file.path}", file.exists())
      val uncommented =
        file
          .readLines()
          .filterNot { line ->
            val trimmed = line.trim()
            trimmed.startsWith("//") || trimmed.startsWith("#")
          }
          .joinToString("\n")
      assertTrue(
        "Firebase reference found in ${file.path}",
        !uncommented.contains("firebase", ignoreCase = true),
      )
      assertTrue(
        "google-services reference found in ${file.path}",
        !uncommented.contains("google-services", ignoreCase = true) &&
          !uncommented.contains("google.services", ignoreCase = true),
      )
      assertTrue(
        "secrets-gradle-plugin reference found in ${file.path}",
        !uncommented.contains("secrets-gradle-plugin", ignoreCase = true) &&
          !uncommented.contains("libs.plugins.secrets", ignoreCase = true),
      )
    }

    val envExample = File(root, ".env.example")
    assertTrue("Missing .env.example", envExample.exists())
    assertTrue(
      "GEMINI_API_KEY instruction should be removed from .env.example",
      !envExample.readText().contains("GEMINI_API_KEY", ignoreCase = true),
    )
  }
}
