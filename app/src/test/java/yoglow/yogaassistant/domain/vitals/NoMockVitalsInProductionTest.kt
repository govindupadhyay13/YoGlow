package yoglow.yogaassistant.domain.vitals

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.File

class NoMockVitalsInProductionTest {

    @Test
    fun `MetricSource only permits PRESAGE in production`() {
        assertEquals(listOf(MetricSource.PRESAGE), MetricSource.entries)
    }

    @Test
    fun `production sources contain no fake or randomized vitals generators`() {
        val mainJavaDir = listOf(
            File("app/src/main/java"),
            File("src/main/java"),
        ).firstOrNull { it.exists() } ?: return

        val forbiddenTokens = listOf(
            "FakeVitals",
            "MockVitals",
            "SimulatedVitals",
            "Random.nextInt",
            "Random.nextDouble",
            "kotlin.random.Random",
        )

        val violations = mutableListOf<String>()
        mainJavaDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                val text = file.readText()
                forbiddenTokens.forEach { token ->
                    if (text.contains(token)) {
                        violations.add("${file.path} contains forbidden token '$token'")
                    }
                }
            }

        assertFalse(violations.joinToString("\n"), violations.isNotEmpty())
    }
}
