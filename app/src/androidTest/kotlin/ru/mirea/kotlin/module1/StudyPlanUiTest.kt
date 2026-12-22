package ru.mirea.kotlin.module1

import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsDisplayed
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
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class StudyPlanUiTest {
    @get:Rule val app = createAndroidComposeRule<MainActivity>()

    private fun text(label: String) = app.onNodeWithText(label)

    private fun click(label: String) { text(label).performScrollTo().performClick() }

    private fun addTask() {
        click("Новая задача")
        app.onNodeWithTag("task-title").performScrollTo().performTextInput("Практика Kotlin")
        app.onNodeWithTag("task-minutes").performScrollTo().performTextInput("25")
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
        text("Выполнено 1 из 3").assertIsDisplayed()
        text("План: 65 мин · Осталось: 50 мин").assertIsDisplayed()
        save("01-overview")
    }

    @Test fun emptySubmissionShowsErrorsAndDoesNotAddTask() {
        click("Новая задача")
        click("Добавить")
        text("Введите название").performScrollTo().assertIsDisplayed()
        text("Укажите число от 1 до 240").assertIsDisplayed()
        save("02-validation")
        click("Свернуть форму")
        text("Выполнено 1 из 3").assertIsDisplayed()
    }

    @Test fun letsAddTaskAndUpdatesMinutes() {
        addTask()
        text("Выполнено 1 из 4").assertIsDisplayed()
        text("План: 90 мин · Осталось: 75 мин").assertIsDisplayed()
        text("Практика Kotlin").performScrollTo().assertIsDisplayed()
        save("03-added")
    }

    @Test fun filtersCompletedAndRetainsEditedTaskAfterRecreate() {
        addTask()
        app.onNodeWithContentDescription("Статус: Практика Kotlin").performScrollTo().performClick()
        click("Готовые")
        text("Практика Kotlin").performScrollTo().assertIsDisplayed()
        text("Повторить nullable-типы").assertDoesNotExist()
        text("Выполнено 2 из 4").assertIsDisplayed()
        save("04-filter-done")
        app.activityRule.scenario.recreate()
        text("Практика Kotlin").performScrollTo().assertIsDisplayed()
        text("Повторить nullable-типы").assertDoesNotExist()
        text("Выполнено 2 из 4").assertIsDisplayed()
        save("05-recreated")
    }
}
