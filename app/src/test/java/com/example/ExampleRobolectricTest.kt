package com.example

import android.Manifest
import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.quran.QuranRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun appMetadataAndVerifiedQuranAssetLoadCompletely() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertTrue("Expected non-blank app_name", appName.isNotBlank())

        val quranRepo = QuranRepository(context)
        val surahs = quranRepo.loadAllSurahs()
        assertEquals(114, surahs.size)
        assertEquals(6236, surahs.sumOf { it.ayahs.size })
        assertEquals(7, surahs.first().ayahs.size)
        assertEquals(286, surahs[1].ayahs.size)
        assertEquals(6, surahs.last().ayahs.size)
        assertTrue(surahs.first().ayahs.first().uthmaniText.isNotBlank())
    }

    @Test
    fun cuj_dashboardNavigationCreateProjectAndLanguageToggle() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)

        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(1200L)
        composeRule.waitForIdle()

        // 1. Create a new project from Dashboard dialog
        composeRule.onNodeWithTag("dashboard_new_project_btn").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("new_project_title_input").performTextInput("اختبار سورة الملك")
        composeRule.onNodeWithTag("confirm_create_project_btn").performClick()
        composeRule.waitForIdle()

        // 2. Navigate across main studio tabs
        composeRule.onNodeWithTag("nav_record").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("record_primary_btn").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("mic_test_btn").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_dsp").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("لا توجد تسجيلات للمعالجة").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_daw").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("daw_mixdown_btn").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("nav_quran").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("quran_search_input").assertIsDisplayed()

        // 3. Toggle language AR <-> EN cleanly
        composeRule.onNodeWithTag("toggle_lang_btn").performClick()
        composeRule.waitForIdle()
    }
}
