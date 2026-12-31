package com.example.data.repository

import com.example.automation.AgentAction
import com.example.automation.AgentPlanResult
import com.example.automation.formatDuration
import com.example.data.local.NoteEntity
import com.example.data.local.RoutineEntity
import com.example.data.local.TaskEntity
import kotlinx.coroutines.delay
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Single AI boundary for TaskPilot.
 *
 * Currently backed by [PlaceholderAiRepository] because Firebase setup was declined.
 * Connect this interface to Firebase AI Logic (Gemini) once Firebase is enabled.
 */
interface AiRepository {
    val isUsingPlaceholder: Boolean

    suspend fun planCommand(
        userInput: String,
        tasks: List<TaskEntity>,
        notes: List<NoteEntity>,
        routines: List<RoutineEntity>
    ): AgentPlanResult
}

/**
 * Local automation planner & clearly labeled placeholder AI implementation.
 * Executes real in-app actions (live timers, alarms, tasks, notes, routines, calculator,
 * live clock/date, and Android intents) without requiring cloud setup, while marking
 * open-ended replies as sample responses requiring Firebase for Gemini AI.
 */
class PlaceholderAiRepository : AiRepository {
    override val isUsingPlaceholder: Boolean = true

    override suspend fun planCommand(
        userInput: String,
        tasks: List<TaskEntity>,
        notes: List<NoteEntity>,
        routines: List<RoutineEntity>
    ): AgentPlanResult {
        delay(180)
        val raw = userInput.trim()
        val lower = raw.lowercase()

        // 1. Live Date / Time query
        if (containsAny(lower, "time kya", "what time", "current time", "kitna baje", "waqt", "time batao") &&
            !containsAny(lower, "timer", "alarm")
        ) {
            val nowTime = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
            val nowDate = SimpleDateFormat("EEEE, dd MMM yyyy", Locale.getDefault()).format(Date())
            return AgentPlanResult(
                planTitle = "Live Clock",
                replyText = "Abhi time hai: $nowTime\nAaj ki date: $nowDate",
                isSampleAi = false
            )
        }
        if (containsAny(lower, "aaj date", "today date", "aaj ki tareekh", "what date", "today's date", "date batao", "kaun sa din")) {
            val nowDate = SimpleDateFormat("EEEE, dd MMM yyyy", Locale.getDefault()).format(Date())
            return AgentPlanResult(
                planTitle = "Today's Date",
                replyText = "Aaj hai: $nowDate",
                isSampleAi = false
            )
        }

        // 2. Built-in Math / Percentage Calculator
        tryCalculate(raw)?.let { calcResult ->
            return AgentPlanResult(
                planTitle = "Quick Calculation",
                replyText = "Result: $calcResult",
                isSampleAi = false
            )
        }

        // 3. Routine execution by name
        if (containsAny(lower, "routine", "chalao", "start routine", "run ")) {
            val cleanedRoutineQuery = stripKeywords(
                lower,
                listOf("routine", "chalao", "start", "run", "karo", "please", "meri", "mera")
            )
            val matchedRoutine = routines.firstOrNull { r ->
                val rLower = r.name.lowercase()
                lower.contains(rLower) ||
                    (cleanedRoutineQuery.isNotBlank() && rLower.contains(cleanedRoutineQuery)) ||
                    (containsAny(lower, "routine") && tokenOverlapScore(cleanedRoutineQuery, rLower) > 0.0) ||
                    tokenOverlapScore(lower, rLower) >= 0.5
            }
            if (matchedRoutine != null) {
                return AgentPlanResult(
                    planTitle = "Routine Trigger",
                    replyText = "\"${matchedRoutine.name}\" routine automatically start kar raha hoon!",
                    isSampleAi = false,
                    actions = listOf(AgentAction.RunRoutine(matchedRoutine.id, matchedRoutine.name))
                )
            }
        }

        // 4. Live In-App Timer
        if (containsAny(lower, "timer", "countdown", "stopwatch")) {
            val seconds = extractSeconds(lower) ?: 60
            return AgentPlanResult(
                planTitle = "Live Timer Started",
                replyText = "${formatDuration(seconds)} ka live timer start kar diya! Screen ke top par countdown chal raha hai.",
                isSampleAi = false,
                actions = listOf(AgentAction.SetTimer(seconds = seconds, message = "TaskPilot Timer"))
            )
        }

        // 5. Alarm Scheduler
        if (containsAny(lower, "alarm", "utha do", "wake me")) {
            val (hour, minute) = extractTime(lower)
            val label = when {
                containsAny(lower, "fajr", "fajar") -> "Fajr Alarm"
                containsAny(lower, "morning", "subah", "wake", "utha") -> "Wake Up"
                else -> "TaskPilot Alarm"
            }
            return AgentPlanResult(
                planTitle = "Alarm Set",
                replyText = "%02d:%02d ka alarm \"%s\" set kar diya!".format(hour, minute, label),
                isSampleAi = false,
                actions = listOf(AgentAction.SetAlarm(hour = hour, minute = minute, message = label))
            )
        }

        // 6. Bulk task completion / cleanup
        if (containsAny(lower, "all tasks complete", "complete all", "sab task", "sare task", "saare task") &&
            containsAny(lower, "complete", "done", "khatam", "mukammal")
        ) {
            return AgentPlanResult(
                planTitle = "Bulk Completion",
                replyText = "Saare active tasks ko complete mark kar raha hoon!",
                isSampleAi = false,
                actions = listOf(AgentAction.CompleteAllTasks)
            )
        }
        if (containsAny(lower, "clear completed", "remove completed", "completed hatao", "done tasks delete")) {
            return AgentPlanResult(
                planTitle = "Cleanup Queue",
                replyText = "Saare completed tasks queue se clean kar raha hoon.",
                isSampleAi = false,
                actions = listOf(AgentAction.ClearCompletedTasks)
            )
        }

        // 7. Complete specific task (robust token-overlap matcher!)
        if (containsAny(lower, "complete", "mark done", "done mark", "khatam", "poora", "mukammal", "ho gaya")) {
            val pending = tasks.filter { !it.isCompleted }
            if (pending.isEmpty()) {
                return AgentPlanResult(
                    planTitle = "All Clear",
                    replyText = "Koi active task pending nahi hai! Sab complete hain.",
                    isSampleAi = false
                )
            }
            val cleanedQuery = stripKeywords(
                raw,
                listOf("complete", "mark", "done", "task", "karo", "khatam", "wala", "my", "please", "mukammal", "poora", "ho", "gaya")
            )
            val bestMatch = pending
                .map { task -> task to tokenOverlapScore(cleanedQuery, task.title) }
                .maxByOrNull { it.second }

            val chosen = if (bestMatch != null && bestMatch.second > 0.0) bestMatch.first else pending.first()
            return AgentPlanResult(
                planTitle = "Task Completed",
                replyText = "\"${chosen.title}\" ko complete mark kar diya!",
                isSampleAi = false,
                actions = listOf(AgentAction.CompleteTask(query = chosen.title, taskId = chosen.id))
            )
        }

        // 8. Delete Note
        if (containsAny(lower, "delete note", "remove note", "note delete", "note hatao")) {
            val cleaned = stripKeywords(raw, listOf("delete", "remove", "note", "hatao", "karo", "my"))
            val match = notes.maxByOrNull { tokenOverlapScore(cleaned, "${it.title} ${it.content}") }
            return if (match != null && (cleaned.isBlank() || tokenOverlapScore(cleaned, "${match.title} ${match.content}") > 0.0)) {
                AgentPlanResult(
                    planTitle = "Note Removed",
                    replyText = "Note \"${match.title}\" remove kar diya.",
                    isSampleAi = false,
                    actions = listOf(AgentAction.DeleteNote(query = match.title, noteId = match.id))
                )
            } else {
                AgentPlanResult(
                    planTitle = "No Matching Note",
                    replyText = "Is naam ka koi saved note nahi mila.",
                    isSampleAi = false
                )
            }
        }

        // 9. Delete Task
        if (containsAny(lower, "delete task", "remove task", "task hatao", "task delete")) {
            val cleaned = stripKeywords(raw, listOf("delete", "remove", "task", "hatao", "karo", "please", "the"))
            val match = tasks.maxByOrNull { tokenOverlapScore(cleaned, it.title) }
            return if (match != null && (cleaned.isBlank() || tokenOverlapScore(cleaned, match.title) > 0.0)) {
                AgentPlanResult(
                    planTitle = "Task Removed",
                    replyText = "Task \"${match.title}\" delete kar diya.",
                    isSampleAi = false,
                    actions = listOf(AgentAction.DeleteTask(query = match.title, taskId = match.id))
                )
            } else {
                AgentPlanResult(
                    planTitle = "Nothing to Delete",
                    replyText = "Delete karne ke liye koi matching task nahi mila.",
                    isSampleAi = false
                )
            }
        }

        // 10. Save Note / Memory
        if (containsAny(lower, "save note", "note save", "note likh", "note:", "remember", "yaad rakh", "memo")) {
            val body = stripPrefixes(
                raw,
                listOf("save note:", "save note", "note save karo", "note save", "note likho", "note:", "remember:", "remember that", "remember", "yaad rakhna", "yaad rakho", "memo:")
            ).ifBlank { raw }
            val title = body.take(36).trim().ifBlank { "Saved Note" }
            return AgentPlanResult(
                planTitle = "Saved to Memory",
                replyText = "Memory mein note save kar diya: \"$title\"",
                isSampleAi = false,
                actions = listOf(AgentAction.SaveNote(title = title, content = body))
            )
        }

        // 11. Recall Tasks / Notes
        if (containsAny(lower, "show tasks", "mera task", "mere task", "my tasks", "pending tasks", "what are my tasks", "list tasks", "tasks batao")) {
            val pending = tasks.filter { !it.isCompleted }
            val text = if (pending.isEmpty()) {
                "Koi pending task nahi hai — sab clear hai!"
            } else {
                "Aapke ${pending.size} active tasks:\n" + pending.take(8).mapIndexed { i, t -> "${i + 1}. ${t.title}" }.joinToString("\n")
            }
            return AgentPlanResult(planTitle = "Active Tasks", replyText = text, isSampleAi = false)
        }
        if (containsAny(lower, "show notes", "my notes", "mera note", "mere note", "what did i save", "notes batao")) {
            val text = if (notes.isEmpty()) {
                "Abhi koi note saved nahi hai. Likhein \"Save note: ...\"."
            } else {
                "Saved notes (${notes.size}):\n" + notes.take(6).joinToString("\n") { "• ${it.title}: ${it.content}" }
            }
            return AgentPlanResult(planTitle = "Saved Memory", replyText = text, isSampleAi = false)
        }

        // 12. Calendar Event + Task
        if (containsAny(lower, "calendar", "meeting", "schedule event", "appointment")) {
            val (hour, _) = extractTime(lower)
            val title = stripPrefixes(
                raw,
                listOf("add calendar event", "schedule meeting", "calendar event", "meeting reminder", "meeting", "appointment")
            ).ifBlank { "Meeting" }.replaceFirstChar { it.uppercase() }
            return AgentPlanResult(
                planTitle = "Calendar + Task",
                replyText = "Calendar event draft aur high-priority task dono queue kar diye: \"$title\" (%02d:00).".format(hour),
                isSampleAi = false,
                actions = listOf(
                    AgentAction.AddCalendarEvent(title = title, description = raw, startHour = hour),
                    AgentAction.AddTask(title = title, details = "Scheduled for %02d:00".format(hour), category = "Schedule", priority = 1)
                )
            )
        }

        // 13. YouTube
        if (containsAny(lower, "youtube", "yt ")) {
            val query = stripKeywords(raw, listOf("youtube", "yt", "open", "kholo", "pe", "par", "play", "chalao", "search", "karo", "watch"))
            return AgentPlanResult(
                planTitle = "YouTube Search",
                replyText = if (query.isBlank()) "YouTube open karne ki koshish kar raha hoon." else "YouTube par \"$query\" search open kar raha hoon.",
                isSampleAi = false,
                actions = listOf(AgentAction.OpenYouTubeSearch(query))
            )
        }

        // 14. Web Search
        if (containsAny(lower, "search", "google", "dhundo", "find online", "lookup")) {
            val query = stripKeywords(raw, listOf("google", "search", "karo", "do", "for", "dhundo", "online", "find", "please"))
                .ifBlank { raw }
            return AgentPlanResult(
                planTitle = "Web Search",
                replyText = "Google par \"$query\" search kar raha hoon.",
                isSampleAi = false,
                actions = listOf(AgentAction.OpenWebSearch(query))
            )
        }

        // 15. SMS / Email / Share
        if (containsAny(lower, "sms", "message draft", "send message", "msg ")) {
            val body = stripPrefixes(raw, listOf("send sms", "draft sms", "sms draft", "send message", "draft message", "message", "sms", "msg"))
                .ifBlank { "Hello from TaskPilot" }
            return AgentPlanResult(
                planTitle = "SMS Draft",
                replyText = "SMS draft open kar raha hoon — review kar ke Send tap karein.",
                isSampleAi = false,
                actions = listOf(AgentAction.DraftSms(phone = "", body = body))
            )
        }
        if (containsAny(lower, "email", "mail")) {
            val subject = stripPrefixes(raw, listOf("draft email", "send email", "email", "mail")).ifBlank { "Follow-up" }.take(60)
            return AgentPlanResult(
                planTitle = "Email Draft",
                replyText = "Email draft ready kar raha hoon.",
                isSampleAi = false,
                actions = listOf(AgentAction.DraftEmail("", subject, "Assalam-o-Alaikum,\n\nRegarding: $subject\n\nBest regards,"))
            )
        }
        if (containsAny(lower, "share")) {
            val text = stripPrefixes(raw, listOf("share this", "share:")).ifBlank { raw }
            return AgentPlanResult(
                planTitle = "Share Sheet",
                replyText = "Share sheet open kar raha hoon.",
                isSampleAi = false,
                actions = listOf(AgentAction.ShareText(text))
            )
        }

        // 15b. Flashlight / Torch control
        if (containsAny(lower, "torch", "flash", "flashlight", "light on", "light off", "batti")) {
            val turnOff = containsAny(lower, "off", "band", "close", "disable", "bujha")
            return AgentPlanResult(
                planTitle = if (turnOff) "Flashlight OFF" else "Flashlight ON",
                replyText = if (turnOff) "Torch band kar raha hoon." else "Torch on kar raha hoon!",
                isSampleAi = false,
                actions = listOf(AgentAction.SetTorch(enabled = !turnOff))
            )
        }

        // 15c. Volume / Mute control
        if (containsAny(lower, "volume", "awaz", "awaaz", "sound", "mute", "unmute", "silent")) {
            val mode = when {
                containsAny(lower, "unmute") -> "UNMUTE"
                containsAny(lower, "mute", "silent", "chup", "band") -> "MUTE"
                containsAny(lower, "max", "full", "zyada", "sab se zyada") -> "MAX"
                containsAny(lower, "down", "kam", "low", "decrease", "neeche") -> "DOWN"
                else -> "UP"
            }
            return AgentPlanResult(
                planTitle = "Volume Control",
                replyText = "Mobile volume $mode kar raha hoon!",
                isSampleAi = false,
                actions = listOf(AgentAction.SetVolume(mode))
            )
        }

        // 15d. Vibrate phone
        if (containsAny(lower, "vibrate", "buzz", "vibration")) {
            return AgentPlanResult(
                planTitle = "Haptic Buzz",
                replyText = "Mobile vibrate kar raha hoon!",
                isSampleAi = false,
                actions = listOf(AgentAction.VibratePhone)
            )
        }

        // 15e. Phone Dialer / Call number
        if (containsAny(lower, "call ", "dial ", "phone lagao", "number milao")) {
            val digits = raw.filter { it.isDigit() || it == '+' }
            return AgentPlanResult(
                planTitle = "Phone Dialer",
                replyText = if (digits.isNotBlank()) "Dialer mein $digits open kar raha hoon — call confirm karein." else "Phone Dialer open kar raha hoon.",
                isSampleAi = false,
                actions = listOf(AgentAction.DialNumber(digits))
            )
        }

        // 15f. Quick System Panels (Internet, Wi-Fi, Hotspot, Display, Battery, Storage, Apps, Airplane)
        if (containsAny(lower, "hotspot", "airplane", "flight mode", "battery", "storage", "brightness", "display", "internet panel", "wifi panel", "data on", "data off", "wifi on", "wifi off")) {
            val (key, label) = when {
                containsAny(lower, "hotspot") -> "hotspot" to "Hotspot & Wireless"
                containsAny(lower, "airplane", "flight mode") -> "airplane" to "Airplane Mode"
                containsAny(lower, "battery") -> "battery" to "Battery Saver"
                containsAny(lower, "storage") -> "storage" to "Storage"
                containsAny(lower, "brightness", "display") -> "display" to "Display Settings"
                else -> "internet" to "Internet & Wi-Fi Panel"
            }
            return AgentPlanResult(
                planTitle = label,
                replyText = "$label panel open kar raha hoon!",
                isSampleAi = false,
                actions = listOf(AgentAction.OpenSystemPanel(key, label))
            )
        }

        // 16. System Apps + ANY Installed App by name ("WhatsApp kholo", "TikTok open karo", etc.)
        if (containsAny(lower, "open ", "kholo", "launch ", "chalao")) {
            val target = when {
                containsAny(lower, "camera", "photo") -> "camera" to "Camera"
                containsAny(lower, "wifi", "wi-fi") -> "wifi" to "Wi-Fi Panel"
                containsAny(lower, "bluetooth") -> "bluetooth" to "Bluetooth Settings"
                containsAny(lower, "settings", "setting") -> "settings" to "Settings"
                containsAny(lower, "clock", "alarms") -> "clock" to "Clock"
                containsAny(lower, "calendar") -> "calendar" to "Calendar"
                containsAny(lower, "map", "location") -> "maps" to "Maps"
                containsAny(lower, "dial", "phone") -> "dialer" to "Phone Dialer"
                containsAny(lower, "browser", "chrome", "internet") -> "browser" to "Browser"
                else -> null
            }
            if (target != null) {
                return AgentPlanResult(
                    planTitle = "App Launch",
                    replyText = "${target.second} launch kar raha hoon!",
                    isSampleAi = false,
                    actions = listOf(AgentAction.OpenApp(target.first, target.second))
                )
            }
            val appName = stripKeywords(raw, listOf("open", "kholo", "launch", "chalao", "app", "karo", "please", "mera"))
            if (appName.isNotBlank()) {
                return AgentPlanResult(
                    planTitle = "Launch App",
                    replyText = "Installed apps mein \"$appName\" dhund kar launch kar raha hoon!",
                    isSampleAi = false,
                    actions = listOf(AgentAction.OpenInstalledApp(appName))
                )
            }
        }

        // 17. Explicit or Natural Roman Urdu Task Creation
        if (containsAny(
                lower,
                "add task", "new task", "task add", "task banao", "todo", "to-do",
                "kaam add", "remind me", "karna hai", "jana hai", "jaana hai",
                "le aao", "khareedna", "bhejna hai", "parhna hai", "likhna hai"
            )
        ) {
            val title = stripPrefixes(
                raw,
                listOf("add task:", "add task", "new task:", "new task", "task add karo", "task banao", "todo:", "to-do:", "remind me to", "remind me", "mujhe")
            ).replace(Regex("(?i)\\b(task add karo|add karo|kaam add karo)\\b"), "").trim().ifBlank { raw }
            val priority = if (containsAny(lower, "urgent", "important", "zaroori", "high", "asap")) 1 else 2
            return AgentPlanResult(
                planTitle = "Task Added",
                replyText = "Task automatically queue mein add kar diya: \"${title.replaceFirstChar { it.uppercase() }}\".",
                isSampleAi = false,
                actions = listOf(
                    AgentAction.AddTask(
                        title = title.replaceFirstChar { it.uppercase() },
                        category = if (priority == 1) "Priority" else "Personal",
                        priority = priority
                    )
                )
            )
        }

        // 18. Friendly Conversational Responses & Greetings
        if (containsAny(lower, "kaise ho", "kya haal", "how are you", "theek ho", "sab theek")) {
            return AgentPlanResult(
                planTitle = "TaskPilot Chat",
                replyText = "Alhamdulillah, main bilkul theek hoon! Aap bataein, aap kaise hain? Aaj kaun sa kaam karwana hai?",
                isSampleAi = false
            )
        }
        if (containsAny(lower, "shukriya", "thanks", "thank you", "jazakallah", "mehrbani")) {
            return AgentPlanResult(
                planTitle = "TaskPilot Chat",
                replyText = "Koi baat nahi, yeh mera farz hai! Jab bhi koi kaam ho, bas mujhe bol dein — main pehle aapse ijazat le kar kar dunga.",
                isSampleAi = false
            )
        }
        if (containsAny(lower, "good morning", "subah bakhair")) {
            return AgentPlanResult(
                planTitle = "Subah Bakhair",
                replyText = "Subah bakhair! Aaj ka din acha guzre. Kya main \"Morning Launch\" routine start karoon? Ijazat ho to \"Haan\" bolein!",
                isSampleAi = false,
                actions = routines.firstOrNull()?.let { listOf(AgentAction.RunRoutine(it.id, it.name)) } ?: emptyList()
            )
        }
        if (containsAny(lower, "good night", "shab bakhair", "sone ja")) {
            return AgentPlanResult(
                planTitle = "Shab Bakhair",
                replyText = "Shab bakhair! Kya main subah 7:00 AM ka alarm laga doon? Ijazat ho to \"Haan\" bolein!",
                isSampleAi = false,
                actions = listOf(AgentAction.SetAlarm(7, 0, "Wake Up"))
            )
        }
        if (containsAny(lower, "salam", "assalam", "hello", "hi", "hey", "help", "madad", "kya kar sakte", "baat karo")) {
            return AgentPlanResult(
                planTitle = "TaskPilot",
                replyText = "Walaikum Assalam! Ji zaroor, main aapse baat karne aur aapke kaam karne ke liye ready hoon.\n" +
                    "Koi bhi hukum dein — jaise \"Torch on karo\", \"10 sec timer\", \"7 baje alarm\", ya \"WhatsApp kholo\". Har kaam se pehle main aapse ijazat loonga!",
                isSampleAi = false
            )
        }

        // 19. General open-ended fallback (clearly marked Sample AI Response)
        return AgentPlanResult(
            planTitle = "Sample AI Reply",
            replyText = "[Sample AI Response — Enable Firebase for Gemini]\n\n" +
                "Full AI chat ke liye Firebase zaroori hai. Agar chaho to main \"$raw\" ko task ke tor par save kar doon — neeche Run Now tap karo!",
            isSampleAi = true,
            isSuggestionOnly = true,
            actions = listOf(
                AgentAction.AddTask(
                    title = raw.take(64).replaceFirstChar { it.uppercase() },
                    details = "Added from TaskPilot",
                    category = "Agent",
                    priority = 2
                )
            )
        )
    }

    private fun tryCalculate(raw: String): String? {
        val cleaned = raw.lowercase()
            .replace("×", "*")
            .replace("x", "*")
            .replace("÷", "/")
            .replace(",", "")
            .trim()

        // Percentage: "500 ka 15%" or "15% of 500"
        val ofPct = Regex("(\\d+(?:\\.\\d+)?)\\s*%\\s*(?:of|ka)\\s*(\\d+(?:\\.\\d+)?)").find(cleaned)
        if (ofPct != null) {
            val pct = ofPct.groupValues[1].toDoubleOrNull() ?: return null
            val base = ofPct.groupValues[2].toDoubleOrNull() ?: return null
            return formatNumber(base * pct / 100.0)
        }
        val kaPct = Regex("(\\d+(?:\\.\\d+)?)\\s*ka\\s*(\\d+(?:\\.\\d+)?)\\s*%").find(cleaned)
        if (kaPct != null) {
            val base = kaPct.groupValues[1].toDoubleOrNull() ?: return null
            val pct = kaPct.groupValues[2].toDoubleOrNull() ?: return null
            return formatNumber(base * pct / 100.0)
        }

        // Simple binary expression: "25 * 4", "100 + 250", etc.
        val expr = Regex("(-?\\d+(?:\\.\\d+)?)\\s*([+\\-*/])\\s*(-?\\d+(?:\\.\\d+)?)").find(cleaned) ?: return null
        val a = expr.groupValues[1].toDoubleOrNull() ?: return null
        val op = expr.groupValues[2]
        val b = expr.groupValues[3].toDoubleOrNull() ?: return null
        val result = when (op) {
            "+" -> a + b
            "-" -> a - b
            "*" -> a * b
            "/" -> if (b != 0.0) a / b else return "Cannot divide by zero"
            else -> return null
        }
        return "${formatNumber(a)} $op ${formatNumber(b)} = ${formatNumber(result)}"
    }

    private fun formatNumber(value: Double): String {
        val df = DecimalFormat("#,##0.####")
        return df.format(value)
    }

    private fun tokenOverlapScore(query: String, candidate: String): Double {
        val qTokens = query.lowercase().split(Regex("[^a-z0-9]+")).filter { it.length >= 2 }.toSet()
        val cTokens = candidate.lowercase().split(Regex("[^a-z0-9]+")).filter { it.length >= 2 }.toSet()
        if (qTokens.isEmpty() || cTokens.isEmpty()) return 0.0
        val overlap = qTokens.count { q -> cTokens.any { c -> c == q || c.contains(q) || q.contains(c) } }
        return overlap.toDouble() / qTokens.size.toDouble()
    }

    private fun containsAny(text: String, vararg terms: String): Boolean =
        terms.any { text.contains(it) }

    private fun extractSeconds(lower: String): Int? {
        val secMatch = Regex("(\\d+)\\s*(sec|second|seconds|s\\b)").find(lower)
        if (secMatch != null) return secMatch.groupValues[1].toIntOrNull()

        val hourMatch = Regex("(\\d+)\\s*(hr|hour|hours|ghanta|ghante)").find(lower)
        if (hourMatch != null) return hourMatch.groupValues[1].toIntOrNull()?.times(3600)

        val minMatch = Regex("(\\d+)\\s*(min|minute|minutes|m\\b)").find(lower)
        if (minMatch != null) return minMatch.groupValues[1].toIntOrNull()?.times(60)

        val anyNum = Regex("(\\d+)").find(lower)?.groupValues?.get(1)?.toIntOrNull()
        return anyNum?.times(60)
    }

    private fun extractTime(lower: String): Pair<Int, Int> {
        val colonMatch = Regex("(\\d{1,2}):(\\d{2})\\s*(am|pm)?").find(lower)
        if (colonMatch != null) {
            var h = colonMatch.groupValues[1].toIntOrNull() ?: 7
            val m = colonMatch.groupValues[2].toIntOrNull() ?: 0
            val ampm = colonMatch.groupValues[3]
            if (ampm == "pm" && h < 12) h += 12
            if (ampm == "am" && h == 12) h = 0
            return h.coerceIn(0, 23) to m.coerceIn(0, 59)
        }
        val bajeMatch = Regex("(\\d{1,2})\\s*(baje|am|pm)").find(lower)
        if (bajeMatch != null) {
            var h = bajeMatch.groupValues[1].toIntOrNull() ?: 7
            val marker = bajeMatch.groupValues[2]
            if ((marker == "pm" || containsAny(lower, "shaam", "raat", "evening", "night")) && h in 1..11) {
                h += 12
            }
            if (marker == "am" && h == 12) h = 0
            return h.coerceIn(0, 23) to 0
        }
        return 7 to 0
    }

    private fun stripPrefixes(input: String, prefixes: List<String>): String {
        var result = input.trim()
        val sorted = prefixes.sortedByDescending { it.length }
        for (prefix in sorted) {
            if (result.lowercase().startsWith(prefix)) {
                result = result.drop(prefix.length).trim()
                break
            }
        }
        return result.trim(':', '-', ' ')
    }

    private fun stripKeywords(input: String, keywords: List<String>): String {
        var result = input
        for (kw in keywords) {
            result = result.replace(Regex("(?i)\\b${Regex.escape(kw)}\\b"), " ")
        }
        return result.replace(Regex("\\s+"), " ").trim(':', '-', ' ')
    }
}
