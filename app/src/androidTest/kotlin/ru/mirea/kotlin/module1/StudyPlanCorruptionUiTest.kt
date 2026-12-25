package ru.mirea.kotlin.module1

import android.util.AtomicFile
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertArrayEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class StudyPlanCorruptionUiTest {
    private val marker = byteArrayOf(3, 1, 4)
    private fun planFile() = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "study-plan-v1.bin")
    private val app = createAndroidComposeRule<MainActivity>()
    private val corruptStorage = object : ExternalResource() {
        override fun before() {
            AtomicFile(planFile()).delete()
            planFile().writeBytes(marker)
        }
        override fun after() { AtomicFile(planFile()).delete() }
    }
    @get:Rule val rules: RuleChain = RuleChain.outerRule(corruptStorage).around(app)

    @Test fun corruptStoredPlanIsNotReplacedByDemoAndRetryDoesNotOverwrite() {
        val message = "Не удалось прочитать учебный план. Данные не перезаписывались."
        app.waitUntil(timeoutMillis = 10_000) {
            app.onAllNodesWithText(message).fetchSemanticsNodes().isNotEmpty()
        }
        app.onNodeWithText(message).assertIsDisplayed()
        app.onNodeWithText("Новая задача").assertDoesNotExist()
        assertArrayEquals(marker, planFile().readBytes())
        // Имитируем восстановление корректной копии тестовым окружением.
        // Новый снимок намеренно отличается от демо; retry обязан прочитать его.
        val recovered = PlanSnapshot(emptyList(), TaskFilter.OPEN)
        planFile().writeBytes(PlanCodec.encode(recovered))
        app.onNodeWithText("Перечитать план").performClick()
        app.waitUntil(timeoutMillis = 10_000) {
            app.onAllNodesWithText("Выполнено 0 из 0").fetchSemanticsNodes().isNotEmpty()
        }
        app.onNodeWithText("Выполнено 0 из 0").assertIsDisplayed()
        app.onNodeWithText(message).assertDoesNotExist()
        assertArrayEquals(PlanCodec.encode(recovered), planFile().readBytes())
    }
}
