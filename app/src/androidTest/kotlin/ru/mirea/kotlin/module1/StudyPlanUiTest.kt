package ru.mirea.kotlin.module1

import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.onAllNodesWithText
import android.util.AtomicFile
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class StudyPlanUiTest {
    private val app = createAndroidComposeRule<MainActivity>()
    private val cleanStorage = object : ExternalResource() {
        private fun reset() = AtomicFile(File(
            InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "study-plan-v1.bin"
        )).delete()
        override fun before() { reset() }
        override fun after() { reset() }
    }
    @get:Rule val rules: RuleChain = RuleChain.outerRule(cleanStorage).around(app)

    private fun text(label: String) = app.onNodeWithText(label)

    private fun list() = app.onNodeWithTag("study-list")
    private fun show(label: String) {
        list().performScrollToNode(hasText(label))
        text(label).performScrollTo().assertIsDisplayed()
    }
    private fun click(label: String) {
        list().performScrollToNode(hasText(label))
        text(label).performScrollTo().performClick()
    }
    private fun assertOverview(label: String) {
        list().performScrollToIndex(0)
        app.waitUntil(timeoutMillis = 10_000) {
            app.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty()
        }
        text(label).performScrollTo().assertIsDisplayed()
    }
    private fun enter(tag: String, value: String) {
        list().performScrollToNode(hasTestTag(tag))
        app.onNodeWithTag(tag).performScrollTo().performTextInput(value)
    }

    private fun addTask() {
        assertOverview("Выполнено 1 из 3")
        click("Новая задача")
        enter("task-title", "Практика Kotlin")
        enter("task-minutes", "25")
        click("Добавить")
    }

    private fun save(name: String) {
        if (InstrumentationRegistry.getArguments().getString("m1Evidence") != "true") return
        app.waitForIdle()
        val instrument = InstrumentationRegistry.getInstrumentation()
        val place = File(instrument.targetContext.filesDir, "m1-evidence")
        check(place.isDirectory || place.mkdirs())
        val bitmap = checkNotNull(instrument.uiAutomation.takeScreenshot())
        try {
            File(place, "$name.png").outputStream().use { out ->
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out))
            }
        } finally {
            bitmap.recycle()
        }
    }

    @Test fun startShowsThreeDemoTasksAndAccurateTotals() {
        assertOverview("Выполнено 1 из 3")
        text("План: 65 мин · Осталось: 50 мин").assertIsDisplayed()
        save("01-overview")
    }

    @Test fun emptySubmissionShowsErrorsAndDoesNotAddTask() {
        assertOverview("Выполнено 1 из 3")
        click("Новая задача")
        click("Добавить")
        show("Введите название")
        show("Укажите число от 1 до 240")
        save("02-validation")
        click("Свернуть форму")
        assertOverview("Выполнено 1 из 3")
    }

    @Test fun letsAddTaskAndUpdatesMinutes() {
        addTask()
        assertOverview("Выполнено 1 из 4")
        text("План: 90 мин · Осталось: 75 мин").assertIsDisplayed()
        show("Практика Kotlin")
        save("03-added")
    }

    @Test fun filtersCompletedAndRetainsEditedTaskAfterRecreate() {
        addTask()
        assertOverview("Выполнено 1 из 4")
        list().performScrollToNode(hasContentDescription("Статус: Практика Kotlin"))
        app.onNodeWithContentDescription("Статус: Практика Kotlin").performScrollTo().performClick()
        assertOverview("Выполнено 2 из 4")
        click("Готовые")
        app.waitUntil(timeoutMillis = 10_000) {
            app.onAllNodes(hasText("Готовые") and isSelected()).fetchSemanticsNodes().isNotEmpty()
        }
        text("Готовые").assertIsSelected()
        show("Практика Kotlin")
        text("Повторить nullable-типы").assertDoesNotExist()
        save("04-filter-done")
        app.activityRule.scenario.recreate()
        assertOverview("Выполнено 2 из 4")
        show("Готовые")
        text("Готовые").assertIsSelected()
        show("Практика Kotlin")
        text("Повторить nullable-типы").assertDoesNotExist()
        assertOverview("Выполнено 2 из 4")
        save("05-recreated")
    }

    @Test fun unfinishedFormSurvivesActivityRecreation() {
        assertOverview("Выполнено 1 из 3")
        click("Новая задача")
        enter("task-title", "Черновик")
        enter("task-minutes", "10")
        app.activityRule.scenario.recreate()
        list().performScrollToNode(hasTestTag("task-title"))
        app.onNodeWithTag("task-title").assertTextContains("Черновик")
        list().performScrollToNode(hasTestTag("task-minutes"))
        app.onNodeWithTag("task-minutes").assertTextContains("10")
        click("Добавить")
        assertOverview("Выполнено 1 из 4")
        show("План: 75 мин · Осталось: 60 мин")
    }

    @Test fun invalidNoteAndDurationDoNotChangePlan() {
        assertOverview("Выполнено 1 из 3")
        click("Новая задача")
        enter("task-title", "Неверная задача")
        enter("task-minutes", "241")
        enter("task-note", "x".repeat(MAX_NOTE_LENGTH + 1))
        click("Добавить")
        show("Укажите число от 1 до 240")
        show("Заметка не длиннее $MAX_NOTE_LENGTH символов")
        click("Свернуть форму")
        assertOverview("Выполнено 1 из 3")
        text("План: 65 мин · Осталось: 50 мин").assertIsDisplayed()
    }
}
