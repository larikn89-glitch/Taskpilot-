package com.example

import com.example.automation.AgentAction
import com.example.automation.parseAgentActionsJson
import com.example.automation.toJsonArrayString
import com.example.data.local.RoutineEntity
import com.example.data.local.TaskEntity
import com.example.data.repository.PlaceholderAiRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TaskPilotAgentTest {

    private val ai = PlaceholderAiRepository()

    @Test
    fun `parses timer command in Roman Urdu`() = runTest {
        val plan = ai.planCommand("15 sec ka timer laga do", emptyList(), emptyList(), emptyList())
        assertEquals(1, plan.actions.size)
        val timer = plan.actions.first() as AgentAction.SetTimer
        assertEquals(15, timer.seconds)
    }

    @Test
    fun `parses alarm command with am pm`() = runTest {
        val plan = ai.planCommand("Subah 6:30 am alarm laga do", emptyList(), emptyList(), emptyList())
        val alarm = plan.actions.first() as AgentAction.SetAlarm
        assertEquals(6, alarm.hour)
        assertEquals(30, alarm.minute)
    }

    @Test
    fun `calculates math and percentages accurately`() = runTest {
        val mul = ai.planCommand("25 * 4", emptyList(), emptyList(), emptyList())
        assertTrue(mul.replyText.contains("100"))

        val pct = ai.planCommand("500 ka 15%", emptyList(), emptyList(), emptyList())
        assertTrue(pct.replyText.contains("75"))
    }

    @Test
    fun `parses flashlight and volume mobile controls`() = runTest {
        val torchOn = ai.planCommand("Torch on karo", emptyList(), emptyList(), emptyList())
        assertTrue((torchOn.actions.first() as AgentAction.SetTorch).enabled)

        val torchOff = ai.planCommand("Flashlight band karo", emptyList(), emptyList(), emptyList())
        assertFalse((torchOff.actions.first() as AgentAction.SetTorch).enabled)

        val mute = ai.planCommand("Mobile mute kar do", emptyList(), emptyList(), emptyList())
        assertEquals("MUTE", (mute.actions.first() as AgentAction.SetVolume).mode)
    }

    @Test
    fun `matches natural Roman Urdu task creation and completion`() = runTest {
        val addPlan = ai.planCommand("Mujhe kal doodh lana hai", emptyList(), emptyList(), emptyList())
        assertTrue(addPlan.actions.first() is AgentAction.AddTask)

        val tasks = listOf(TaskEntity(id = 42, title = "Buy milk and groceries"))
        val completePlan = ai.planCommand("Complete milk task", tasks, emptyList(), emptyList())
        val action = completePlan.actions.first() as AgentAction.CompleteTask
        assertEquals(42L, action.taskId)
    }

    @Test
    fun `matches routine by name and roundtrips multi-action JSON`() = runTest {
        val routines = listOf(
            RoutineEntity(id = 7, name = "Morning Launch", description = "Test", commandsSerialized = "10 sec timer")
        )
        val plan = ai.planCommand("Morning routine chalao", emptyList(), emptyList(), routines)
        val routineAction = plan.actions.first() as AgentAction.RunRoutine
        assertEquals(7L, routineAction.routineId)

        val actions = listOf(
            AgentAction.AddCalendarEvent("Standup", "Daily", 10),
            AgentAction.AddTask("Standup", "Daily", "Schedule", 1)
        )
        val serialized = actions.toJsonArrayString()
        val parsed = parseAgentActionsJson(serialized)
        assertEquals(2, parsed.size)
        assertTrue(parsed[0] is AgentAction.AddCalendarEvent)
        assertTrue(parsed[1] is AgentAction.AddTask)
    }
}
