package ru.mygrafik.app.ui

import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CalendarMotionTest {
    @get:Rule val compose = createComposeRule()

    @Test fun reversingMonthTransitionKeepsOnlyTheTargetDatesSelectable() {
        val december = LocalDate.of(2026, 12, 1)
        val page = mutableStateOf(ScheduleState(selectedDate = december, loading = false))
        var selected: LocalDate? = null
        compose.mainClock.autoAdvance = false
        compose.setContent {
            WorkScheduleTheme {
                Calendar(page.value, enabled = true, onSelect = { selected = it }, modifier = Modifier.heightIn(max = 360.dp))
            }
        }
        fun height(tag: String) = compose.onNodeWithTag(tag).getUnclippedBoundsInRoot().let { it.bottom - it.top }
        val calendarHeight = height("month-calendar")
        val cellHeight = height("calendar-day-12")

        fun checkPage(month: LocalDate) {
            val tags = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()
                .map { it.config[SemanticsProperties.TestTag] }
            assertEquals((1..month.lengthOfMonth()).map { "calendar-day-$it" }.sorted(), tags.sorted())
            assertEquals(calendarHeight, height("month-calendar"))
            assertEquals(cellHeight, height("calendar-day-12"))
            compose.onNodeWithTag("calendar-day-12").performSemanticsAction(SemanticsActions.OnClick) { it() }
            compose.runOnIdle {
                assertEquals(month.withDayOfMonth(12), selected)
                selected = null
            }
        }

        val january = december.plusMonths(1)
        compose.runOnIdle { page.value = page.value.copy(selectedDate = january) }
        compose.mainClock.advanceTimeBy(96)
        checkPage(january)
        compose.runOnIdle { page.value = page.value.copy(selectedDate = december) }
        compose.mainClock.advanceTimeBy(96)
        checkPage(december)
        compose.mainClock.advanceTimeBy(500)
        checkPage(december)
    }
}
