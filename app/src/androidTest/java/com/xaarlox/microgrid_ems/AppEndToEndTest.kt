package com.xaarlox.microgrid_ems

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * End-to-end UI tests of the real application: MainActivity, real ViewModels, real Room database
 * and the running simulation engine. waitUntil… handles asynchronous loading instead of sleeps
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class AppEndToEndTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private fun openTab(label: String) {
        compose.onNodeWithText(label, useUnmergedTree = true).performClick()
        compose.waitForIdle()
    }

    @Test
    fun allTopLevelScreensAreReachableFromBottomNavigation() {
        // The engine produces the first snapshot asynchronously; the mode badge appears afterwards
        compose.waitUntilAtLeastOneExists(hasTestTag("mode_badge"), timeoutMillis = 10_000)

        openTab("Об'єкти")
        compose.waitUntilAtLeastOneExists(hasTestTag("sources_list"), 5_000)

        openTab("Тривоги")
        compose.waitUntilAtLeastOneExists(hasText("Непідтверджені", substring = true), 5_000)

        openTab("Прогноз")
        openTab("Аналітика")
        openTab("Моніторинг")
        compose.onNodeWithTag("mode_badge").assertIsDisplayed()
    }

    @Test
    fun addingSourceValidatesInputAndShowsItInTheRegistry() {
        val name = "E2E СЕС ${System.currentTimeMillis() % 100_000}"
        openTab("Об'єкти")
        compose.waitUntilAtLeastOneExists(hasContentDescription("Додати об'єкт"), 5_000)
        compose.onNodeWithContentDescription("Додати об'єкт").performClick()

        // Empty form: validation errors, the screen stays open
        compose.waitUntilAtLeastOneExists(hasTestTag("save_button"), 5_000)
        compose.onNodeWithTag("save_button").performScrollTo().performClick()
        compose.waitUntilAtLeastOneExists(hasText("Вкажіть назву об'єкта"), 3_000)

        // Valid input: saved and visible in the list
        compose.onNodeWithTag("field_name").performTextInput(name)
        compose.onNodeWithTag("field_power").performTextClearance()
        compose.onNodeWithTag("field_power").performTextInput("12,5")
        compose.onNodeWithTag("save_button").performScrollTo().performClick()

        compose.waitUntilAtLeastOneExists(hasTestTag("search_field"), 5_000)
        compose.onNodeWithTag("search_field").performTextInput(name)
        // The row's delete button exists only in the list (the search field also contains the name)
        compose.waitUntilAtLeastOneExists(hasContentDescription("Видалити $name"), 10_000)

        Espresso.closeSoftKeyboard()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Видалити $name")
            .performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntilAtLeastOneExists(hasText("Видалити об'єкт?"), 10_000)
        compose.onNodeWithText("Видалити").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntilDoesNotExist(hasContentDescription("Видалити $name"), 10_000)
    }

    @Test
    fun faultScenarioSwitchesDashboardToIslandMode() {
        compose.waitUntilAtLeastOneExists(hasTestTag("mode_badge"), 10_000)
        compose.onNodeWithText("Аварія мережі").performScrollTo().performClick()
        compose.waitUntilAtLeastOneExists(hasText("Острівний режим"), 10_000)
        // Restore the normal state for other tests
        compose.onNodeWithText("Скинути").performScrollTo().performClick()
    }
}