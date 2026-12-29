package ru.mygrafik.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import ru.mygrafik.app.domain.BonusRules
import ru.mygrafik.app.domain.Availability
import java.time.YearMonth
import ru.mygrafik.app.data.ThemeMode
import ru.mygrafik.app.data.DefaultRates
import androidx.lifecycle.ViewModelProvider
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.UiController
import androidx.test.espresso.ViewAction
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom
import androidx.test.espresso.matcher.ViewMatchers.withId
import android.view.View
import android.widget.TimePicker
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.hamcrest.Matcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import ru.mygrafik.app.MainActivity
import ru.mygrafik.app.WorkScheduleApp
import java.time.LocalDate
import ru.mygrafik.app.domain.Mentoring
import ru.mygrafik.app.domain.Shift
import ru.mygrafik.app.domain.ShiftTime

@RunWith(AndroidJUnit4::class)
class ScheduleScreenTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    @Test fun calendarAndSettingsAreAccessible() {
        compose.onNodeWithContentDescription("Следующий месяц").assertIsDisplayed()
        compose.onNodeWithContentDescription("Настройки и резервная копия").performClick()
        compose.onNodeWithText("Резервная копия").assertIsDisplayed()
        compose.onNodeWithText("Сохранить копию в файл").assertExists()
        compose.onNodeWithText("Восстановить из файла").assertExists()
    }

    @Test fun allThemesCanBeSelectedAndSurviveRecreation() {
        val app = ApplicationProvider.getApplicationContext<WorkScheduleApp>()
        runBlocking { app.settings.setTheme(ThemeMode.Graphite) }
        compose.onNodeWithContentDescription("Настройки и резервная копия").performClick()
        for ((label, mode) in listOf("Светлая" to ThemeMode.Light, "AMOLED" to ThemeMode.Amoled, "Графит" to ThemeMode.Graphite)) {
            compose.onNodeWithText(label).performClick()
            compose.waitUntil(5_000) { runBlocking { app.settings.theme.first() } == mode }
            compose.activityRule.scenario.recreate()
            compose.waitUntil(5_000) {
                compose.onAllNodesWithText(label).fetchSemanticsNodes().any {
                    it.config.getOrElse(SemanticsProperties.Selected) { false }
                }
            }
            compose.onNodeWithText(label).assertIsSelected()
        }
    }

    @Test fun confirmFromPlanWithDefaultBreakThenEditAndRetainFact() {
        val app = ApplicationProvider.getApplicationContext<WorkScheduleApp>()
        val date = LocalDate.of(2099, 5, 8)
        runBlocking { app.repository.delete(date) }
        compose.runOnUiThread {
            ViewModelProvider(compose.activity)[ScheduleViewModel::class.java].selectDate(date)
        }
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Запланировать смену").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Запланировать смену").performClick()
        compose.onNodeWithText("Обучение сотрудника").assertDoesNotExist()
        compose.onNodeWithText("Перерыв, мин").assertTextContains("30")
        pickTime("Начало смены", 9, 0)
        pickTime("Конец смены", 18, 0)
        compose.onNodeWithText("Перерыв, мин").performTextReplacement("60")
        compose.onNodeWithText("Ставка, ₽/ч").performTextReplacement("500")
        compose.onNodeWithText("Сохранить").performScrollTo().performSemanticsAction(SemanticsActions.OnClick) { it() }
        compose.waitUntil(5_000) { runBlocking { app.repository.find(date) != null } }
        compose.onNodeWithText("Подтвердить смену").performClick()
        compose.onAllNodesWithText("Указать").assertCountEquals(0)
        compose.onNodeWithText("09:00").assertIsDisplayed()
        compose.onNodeWithText("18:00").assertIsDisplayed()
        compose.onNodeWithText("Перерыв, мин").assertTextContains("30")
        compose.onNodeWithText("Подтвердить").performScrollTo().performSemanticsAction(SemanticsActions.OnClick) { it() }
        compose.waitUntil(5_000) { runBlocking { app.repository.find(date)?.fact != null } }
        val confirmed = runBlocking { app.repository.find(date)!! }
        assertEquals(540, confirmed.fact!!.startMinute)
        assertEquals(1080, confirmed.fact.endMinute)
        assertEquals(30, confirmed.fact.breakMinutes)
        assertEquals(60, confirmed.plan.breakMinutes)
        compose.onNodeWithText("Изменить факт").performClick()
        pickTime("Начало смены", 10, 0)
        compose.onNodeWithText("Перерыв, мин").performTextReplacement("45")
        compose.onNodeWithText("Сохранить").performScrollTo().performSemanticsAction(SemanticsActions.OnClick) { it() }
        compose.waitUntil(5_000) { runBlocking { app.repository.find(date)?.fact?.breakMinutes == 45 } }
        val saved = runBlocking { app.repository.find(date)!! }
        assertEquals(540, saved.plan.startMinute)
        assertNotNull(saved.fact)
        assertEquals(435, saved.fact!!.paidMinutes)
        assertEquals(362_500L, saved.fact.earningsKopecks)
        compose.activityRule.scenario.recreate()
        compose.onNodeWithText("Изменить факт").assertIsDisplayed()
        assertEquals(saved, runBlocking { app.repository.find(date) })
        compose.onNodeWithText("Изменить факт").performClick()
        compose.onNodeWithText("10:00").assertIsDisplayed()
        compose.onNodeWithText("Перерыв, мин").assertTextContains("45")
    }

    @Test fun mentorModePlansFiveOfNineHoursAndKeepsSavedRatesAfterDisabling() {
        val app = ApplicationProvider.getApplicationContext<WorkScheduleApp>()
        val date = LocalDate.of(2087, 5, 12)
        val previous = runBlocking { app.settings.defaultRates.first() }
        val vm = compose.runOnIdle { ViewModelProvider(compose.activity)[ScheduleViewModel::class.java] }
        try {
            runBlocking {
                app.repository.delete(date)
                app.settings.setDefaultRates(DefaultRates(35_000))
            }
            compose.runOnUiThread { vm.selectDate(date) }
            compose.waitUntil(5_000) {
                vm.state.value.let { !it.loading && it.selectedDate == date && it.defaultRate == 35_000L }
            }
            fun openSettings() = compose.onNodeWithContentDescription("Настройки и резервная копия").performClick()
            fun saveSettings() = compose.onNodeWithText("Сохранить настройки").performScrollTo().performClick()
            val label = "Ставка наставника, ₽/ч"
            openSettings()
            compose.onNodeWithText(label).assertDoesNotExist()
            compose.onNodeWithText("Наставник").assertIsOff().performClick()
            compose.onNodeWithText(label).performTextReplacement("350")
            compose.onNodeWithText("Сохранить настройки").assertIsNotEnabled()
            compose.onNodeWithText(label).performTextReplacement("450")
            saveSettings()
            compose.waitUntil(5_000) { vm.state.value.mentorEnabled && vm.state.value.defaultMentorRate == 45_000L }
            compose.onNodeWithText("Запланировать смену").performClick()
            pickTime("Начало смены", 9, 0)
            pickTime("Конец смены", 18, 0)
            compose.onNodeWithText("Перерыв, мин").performTextReplacement("0")
            // The sheet can move while the numeric keyboard is closing.
            compose.onNodeWithText("Обучение сотрудника").performScrollTo().assertIsDisplayed().assertIsOff()
                .performSemanticsAction(SemanticsActions.OnClick) { it() }
            compose.waitUntil(5_000) { compose.onAllNodesWithText(label).fetchSemanticsNodes().size == 1 }
            compose.onNodeWithText(label).assertTextContains("450")
            pickTime("Конец обучения", 14, 0)
            compose.onNodeWithText(formatMoney(365_000)).performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("Сохранить").performScrollTo().performClick()
            compose.waitUntil(5_000) { vm.state.value.selectedShift != null }
            val plan = vm.state.value.selectedShift!!.plan
            assertEquals(Mentoring(540, 840, 45_000), plan.mentoring)
            assertEquals(0L, vm.state.value.payroll!!.grossKopecks)
            compose.onNodeWithTag("calendar-day-12").assertContentDescriptionContains("обучение 5 ч", substring = true)

            openSettings()
            compose.onNodeWithText(label).performTextReplacement("475")
            saveSettings()
            compose.waitUntil(5_000) { vm.state.value.defaultMentorRate == 47_500L }
            compose.onNodeWithText("Подтвердить смену").performClick()
            compose.onNodeWithText("Обучение сотрудника").assertIsOn()
            compose.onNodeWithText(label).assertTextContains("450")
            compose.onNodeWithText("Перерыв, мин").assertTextContains("0")
            pickTime("Конец обучения", 13, 0)
            compose.onNodeWithText("Подтвердить").performScrollTo().performClick()
            compose.waitUntil(5_000) { vm.state.value.selectedShift?.fact != null }
            assertEquals(plan, vm.state.value.selectedShift!!.plan)
            assertEquals(240, vm.state.value.payroll!!.worked.mentoringMinutes)
            assertEquals(355_000L, vm.state.value.payroll!!.grossKopecks)

            openSettings()
            compose.onNodeWithText("Наставник").assertIsOn().performClick()
            compose.onNodeWithText(label).assertDoesNotExist()
            saveSettings()
            compose.waitUntil(5_000) { !vm.state.value.mentorEnabled }
            assertEquals(47_500L, vm.state.value.defaultMentorRate)
            assertEquals(355_000L, vm.state.value.payroll!!.grossKopecks)
            compose.onNodeWithTag("calendar-day-13").performClick()
            compose.onNodeWithText("Запланировать смену").performClick()
            compose.onNodeWithText("Обучение сотрудника").assertDoesNotExist()
            compose.onNodeWithText(label).assertDoesNotExist()
        } finally {
            runBlocking {
                app.settings.setDefaultRates(previous)
                app.repository.delete(date)
            }
        }
    }

    @Test fun addNightMentoringAtConfirmationAndSplitPayrollAcrossMidnight() {
        val app = ApplicationProvider.getApplicationContext<WorkScheduleApp>()
        val date = LocalDate.of(2086, 12, 31)
        val plan = ShiftTime(1320, 180, 30, false, 50_000, breakStartMinute = 1425)
        val previous = runBlocking { app.settings.defaultRates.first() }
        val vm = compose.runOnIdle { ViewModelProvider(compose.activity)[ScheduleViewModel::class.java] }
        try {
            runBlocking {
                app.repository.save(Shift(date, plan))
                app.settings.setDefaultRates(DefaultRates(mentorEnabled = true))
            }
            compose.runOnUiThread { vm.selectDate(date) }
            compose.waitUntil(5_000) {
                vm.state.value.let { it.selectedShift?.date == date && it.mentorEnabled }
            }
            compose.onNodeWithText("Подтвердить смену").performClick()
            compose.onNodeWithText("Обучение сотрудника").performScrollTo().performClick()
            pickTime("Начало обучения", 23, 0)
            pickTime("Конец обучения", 2, 0)
            compose.onNodeWithText("Ставка наставника, ₽/ч").performScrollTo().performTextReplacement("700")
            compose.onNodeWithText("Подтвердить").performScrollTo().performClick()
            compose.waitUntil(5_000) { vm.state.value.selectedShift?.fact != null }
            assertEquals(plan, vm.state.value.selectedShift!!.plan)
            assertEquals(123_000L, vm.state.value.payroll!!.grossKopecks)
            compose.onNodeWithTag("calendar-day-31").assertContentDescriptionContains("обучение 0 ч 45 мин", substring = true)
            compose.onNodeWithContentDescription("Следующий месяц").performClick()
            compose.waitUntil(5_000) { !vm.state.value.loading && vm.state.value.selectedDate == date.plusDays(1) }
            assertEquals(241_500L, vm.state.value.payroll!!.grossKopecks)
            compose.onNodeWithTag("calendar-day-1").assertContentDescriptionContains("обучение 1 ч 45 мин", substring = true)
            compose.onNodeWithContentDescription("Расчёт зарплаты").performClick()
            compose.onNodeWithText("В том числе доплата за обучение").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("1 ч 45 мин · ${formatMoney(35_000)}").assertIsDisplayed()
        } finally {
            runBlocking {
                app.settings.setDefaultRates(previous)
                app.repository.delete(date)
            }
        }
    }

    @Test fun sixWeekCalendarAndActionsFitWithoutScrolling() {
        val app = ApplicationProvider.getApplicationContext<WorkScheduleApp>()
        val date = LocalDate.of(2026, 11, 5)
        val time = ShiftTime(540, 1080, 30, false, 50_000)
        runBlocking { app.repository.save(Shift(date, time, time.copy(startMinute = 600))) }
        compose.runOnUiThread { ViewModelProvider(compose.activity)[ScheduleViewModel::class.java].selectDate(date) }
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Изменить факт").fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodes(hasScrollAction()).assertCountEquals(0)
        compose.onNodeWithTag("calendar-day-5").assertTextContains("7,5")
        val screen = compose.onNodeWithTag("main-screen").getUnclippedBoundsInRoot()
        for (day in 1..30) {
            val cell = compose.onNodeWithTag("calendar-day-$day")
            cell.assertIsDisplayed()
            val bounds = cell.getUnclippedBoundsInRoot()
            assertTrue("Day $day must fit vertically", bounds.top >= screen.top && bounds.bottom <= screen.bottom)
            assertTrue("Day $day must fit horizontally", bounds.left >= screen.left && bounds.right <= screen.right)
        }
        val action = compose.onNodeWithText("Изменить факт")
        action.assertIsDisplayed()
        assertTrue(action.getUnclippedBoundsInRoot().bottom <= screen.bottom)
        compose.onNodeWithContentDescription("Подробности смены").performClick()
        compose.onNodeWithText("Перерыв").assertIsDisplayed()
        compose.onNodeWithText("Изменить план").assertExists()
        compose.onNodeWithContentDescription("Удалить смену").assertExists()
    }

    @Test fun dayCellsKeepSameSizeAcrossFourFiveAndSixWeekMonths() {
        val vm = compose.runOnIdle { ViewModelProvider(compose.activity)[ScheduleViewModel::class.java] }
        val sizes = listOf(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 12, 1), LocalDate.of(2027, 2, 1)).map { date ->
            compose.runOnUiThread { vm.selectDate(date) }
            compose.waitUntil(5_000) { vm.state.value.selectedDate == date && !vm.state.value.loading }
            compose.waitForIdle()
            compose.onNodeWithTag("calendar-day-1").assertIsDisplayed()
            compose.onAllNodes(hasScrollAction()).assertCountEquals(0)
            val first = compose.onNodeWithTag("calendar-day-1").getUnclippedBoundsInRoot()
            val last = compose.onNodeWithTag("calendar-day-${date.lengthOfMonth()}").getUnclippedBoundsInRoot()
            assertEquals((first.right - first.left).value, (last.right - last.left).value, 0.5f)
            assertEquals((first.bottom - first.top).value, (last.bottom - last.top).value, 0.5f)
            first
        }
        sizes.drop(1).forEach { size ->
            assertEquals((sizes.first().right - sizes.first().left).value, (size.right - size.left).value, 0.5f)
            assertEquals((sizes.first().bottom - sizes.first().top).value, (size.bottom - size.top).value, 0.5f)
        }
    }

    @Test fun configureBonusesAndReadNetPay() {
        val app = ApplicationProvider.getApplicationContext<WorkScheduleApp>()
        val date = LocalDate.of(2088, 1, 1)
        val period = YearMonth.from(date)
        val time = ShiftTime(540, 1020, 0, false, 50_000)
        runBlocking {
            app.repository.saveBonusRules(period, BonusRules())
            app.repository.save(Shift(date, time, time))
        }
        val vm = compose.runOnIdle { ViewModelProvider(compose.activity)[ScheduleViewModel::class.java] }
        compose.runOnUiThread { vm.selectDate(date) }
        compose.waitUntil(5_000) { !vm.state.value.loading && vm.state.value.selectedDate == date }
        compose.onNodeWithContentDescription("Расчёт зарплаты").performClick()
        compose.onNodeWithText("Настроить премии").performScrollTo().performClick()
        compose.onNodeWithText("Условия надёжности выполнены").performScrollTo().performClick()
        compose.onNodeWithText("Полные · до 10 000 ₽").performScrollTo().performClick()
        compose.onNodeWithText("Часы нормы").performScrollTo().performTextReplacement("160")
        compose.onNodeWithText("Свои премии за часы").assertDoesNotExist()
        compose.onNodeWithText("Сохранить премии").performScrollTo().performSemanticsAction(SemanticsActions.OnClick) { it() }
        compose.waitUntil(5_000) { vm.state.value.rules.availability == Availability.FULL }
        val state = vm.state.value
        assertEquals(Availability.FULL, state.rules.availability)
        assertEquals(391_500L, state.payroll!!.netKopecks!!)
        compose.onNode(hasText(formatMoney(391_500)) and hasAnyAncestor(hasScrollAction())).performScrollTo().assertIsDisplayed()
        compose.activityRule.scenario.recreate()
        compose.onNode(hasText(formatMoney(391_500)) and hasAnyAncestor(hasScrollAction())).performScrollTo().assertIsDisplayed()
    }

    @Test fun createAndConfirmNightShiftAcrossNewYear() {
        val date = LocalDate.of(2084, 12, 31)
        val vm = compose.runOnIdle { ViewModelProvider(compose.activity)[ScheduleViewModel::class.java] }
        compose.runOnUiThread { vm.selectDate(date) }
        compose.waitUntil(5_000) { !vm.state.value.loading && vm.state.value.selectedDate == date }
        compose.onNodeWithText("Запланировать смену").performClick()
        pickTime("Начало смены", 22, 0)
        pickTime("Конец смены", 6, 0)
        compose.onNodeWithText("Окончание на следующий день", substring = true).assertExists()
        compose.onNodeWithText("22:00–00:00, %").assertTextContains("20")
        compose.onNodeWithText("00:00–06:00, %").assertTextContains("40")
        compose.onNodeWithText("Перерыв, мин").performTextReplacement("0")
        compose.onNodeWithText("Ставка, ₽/ч").performTextReplacement("500")
        compose.onNodeWithText("Сохранить").performScrollTo().performSemanticsAction(SemanticsActions.OnClick) { it() }
        compose.waitUntil(5_000) { vm.state.value.selectedShift != null }
        assertEquals(0L, vm.state.value.payroll!!.grossKopecks)
        compose.onNodeWithText("Подтвердить смену").performClick()
        compose.onNodeWithText("Подтвердить").performScrollTo().performSemanticsAction(SemanticsActions.OnClick) { it() }
        compose.waitUntil(5_000) { vm.state.value.selectedShift?.fact != null }
        assertEquals(120_000L, vm.state.value.payroll!!.grossKopecks)
        compose.onNodeWithContentDescription("Следующий месяц").performClick()
        compose.waitUntil(5_000) { !vm.state.value.loading && vm.state.value.selectedDate == date.plusDays(1) }
        assertEquals(420_000L, vm.state.value.payroll!!.grossKopecks)
        compose.onNodeWithText("Ночная смена до 06:00", substring = true).performClick()
        compose.waitUntil(5_000) { !vm.state.value.loading && vm.state.value.selectedDate == date }
    }

    private fun pickTime(description: String, hour: Int, minute: Int) {
        compose.onNodeWithContentDescription(description).performScrollTo().performClick()
        onView(isAssignableFrom(TimePicker::class.java)).perform(object : ViewAction {
            override fun getConstraints(): Matcher<View> = isAssignableFrom(TimePicker::class.java)
            override fun getDescription() = "Set 24-hour time"
            override fun perform(controller: UiController, view: View) {
                (view as TimePicker).hour = hour
                view.minute = minute
                controller.loopMainThreadUntilIdle()
            }
        })
        onView(withId(android.R.id.button1)).perform(click())
    }
}
