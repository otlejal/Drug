package com.example.hellocompose

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.hellocompose.data.JarvisSettings
import com.example.hellocompose.schedule.AgentSchedule
import com.example.hellocompose.schedule.AgentScheduleRepository
import com.example.hellocompose.schedule.ScheduleRepeat
import com.example.hellocompose.ui.SchedulesScreen
import com.example.hellocompose.ui.theme.JarvisTheme
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SchedulesScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private var scheduleId = ""

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        AgentScheduleRepository.init(context)
        scheduleId = AgentScheduleRepository.add(
            AgentSchedule(
                title = "UI расписание",
                prompt = "Собери сводку задач",
                hour = 9,
                minute = 0,
                repeat = ScheduleRepeat.DAILY
            )
        ).id
    }

    @After
    fun tearDown() {
        if (scheduleId.isNotBlank()) AgentScheduleRepository.delete(scheduleId)
    }

    @Test
    fun showsScheduleAndOpensEditor() {
        composeRule.setContent {
            JarvisTheme(darkTheme = true) {
                SchedulesScreen(
                    settings = JarvisSettings(),
                    onBack = {},
                    onOpenChat = {},
                    onOpenNotes = {},
                    onOpenSettings = {}
                )
            }
        }

        composeRule.onNodeWithText("Расписание").assertIsDisplayed()
        composeRule.onNodeWithText("UI расписание").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Собери сводку задач").assertIsDisplayed()

        composeRule.onNodeWithTag("add_schedule").performClick()
        composeRule.onNodeWithText("Новое расписание").assertIsDisplayed()
        composeRule.onNodeWithText("Отмена").performClick()
    }
}
