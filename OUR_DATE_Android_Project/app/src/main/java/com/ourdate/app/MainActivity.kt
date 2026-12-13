package com.ourdate.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.ourdate.app.data.*
import com.ourdate.app.notifications.EventReminderScheduler
import com.ourdate.app.notifications.OurDateSyncWorker
import com.ourdate.app.widget.OurDateWidgetProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale
import java.util.concurrent.TimeUnit

private val Navy = Color(0xFF082052)
private val NavySoft = Color(0xFF173568)
private val Ivory = Color(0xFFF8F0E5)
private val BlueTile = Color(0xFFE5EDFF)
private val PinkTile = Color(0xFFF8E3EA)
private val Ink = Color(0xFF172847)
private val Muted = Color(0xFF71809A)
private val Border = Color(0xFFE3E7EF)
private val White = Color(0xFFFFFFFF)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        createNotificationChannel()
        setContent { OurDateRoot() }
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel("our_date_events", "Our Date event reminders", NotificationManager.IMPORTANCE_HIGH)
        channel.description = "Reminders for your shared date plans"
        manager.createNotificationChannel(channel)
    }
}

@Composable
private fun OurDateRoot() {
    val context = LocalContext.current
    val api = remember { SupabaseApi(context) }
    var session by remember { mutableStateOf(SessionStore.load(context)) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Navy, onPrimary = White, secondary = Color(0xFF6E8CC8),
            background = Ivory, onBackground = Ink, surface = White, onSurface = Ink,
            surfaceVariant = Color(0xFFF0F2F7), onSurfaceVariant = Muted
        ),
        typography = Typography(
            headlineLarge = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
            titleLarge = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
        )
    ) {
        Surface(Modifier.fillMaxSize(), color = Ivory) {
            if (session == null) {
                LoginScreen(
                    api = api,
                    onSignedIn = { newSession -> session = newSession },
                    onError = { }
                )
            } else {
                MainShell(
                    api = api,
                    session = session!!,
                    onLogout = {
                        api.setSession(null)
                        session = null
                    }
                )
            }
        }
    }
}

@Composable
private fun LoginScreen(api: SupabaseApi, onSignedIn: (CoupleSession) -> Unit, onError: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var isCreate by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }

    BoxWithConstraints(Modifier.fillMaxSize().background(Ivory), contentAlignment = Alignment.Center) {
        val cardWidth = if (maxWidth > 600.dp) 460.dp else maxWidth - 36.dp
        Column(
            Modifier.width(cardWidth).padding(vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(Modifier.size(70.dp).background(Navy, CircleShape), contentAlignment = Alignment.Center) {
                Text("♡", color = Color(0xFFFFC2D3), fontSize = 38.sp, fontWeight = FontWeight.Bold)
            }
            Text("OUR DATE", color = Navy, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp)
            Text("A little space for the two of you.", color = Muted, fontSize = 14.sp)
            Surface(color = White, shape = RoundedCornerShape(26.dp), shadowElevation = 8.dp, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(if (isCreate) "Create your shared account" else "Welcome back", color = Navy, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                    Text("Use the same login on both devices to share your plans and updates.", color = Muted, fontSize = 12.sp)
                    if (isCreate) OutlinedTextField(displayName, { displayName = it }, label = { Text("Couple display name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(email, { email = it; error = "" }, label = { Text("Email address") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(password, { password = it; error = "" }, label = { Text("Password") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    if (error.isNotBlank()) Text(error, color = Color(0xFFB3261E), fontSize = 12.sp)
                    Button(
                        onClick = {
                            if (email.isBlank() || password.length < 8) {
                                error = "Enter your email and a password with at least 8 characters."
                            } else if (isCreate && displayName.isBlank()) {
                                error = "Add a couple display name."
                            } else {
                                scope.launch {
                                    busy = true
                                    error = ""
                                    runCatching {
                                        if (isCreate) {
                                            val created = api.signUp(email, password, displayName)
                                            if (created == null) error = "Account created. Confirm the email Supabase sent, then sign in."
                                            else onSignedIn(created)
                                        } else onSignedIn(api.signIn(email, password))
                                    }.onFailure { error = it.message ?: "Something went wrong." }
                                    busy = false
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(52.dp), enabled = !busy,
                        shape = RoundedCornerShape(16.dp), colors = ButtonDefaults.buttonColors(containerColor = Navy)
                    ) {
                        if (busy) CircularProgressIndicator(Modifier.size(18.dp), color = White, strokeWidth = 2.dp)
                        else Text(if (isCreate) "Create shared account" else "Sign in", fontWeight = FontWeight.Bold)
                    }
                    TextButton(onClick = { isCreate = !isCreate; error = "" }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (isCreate) "Already have an account? Sign in" else "Create your shared couple account", color = Navy)
                    }
                }
            }
            Text("PRIVATE · SHARED · JUST THE TWO OF YOU", color = Muted, fontSize = 10.sp, letterSpacing = 1.sp)
        }
    }
}

private enum class MainTab(val label: String) {
    HOME("Home"), PLANS("Plans"), BUDGET("Budget"), MEMORIES("Memories"), IDEAS("Ideas")
}

@Composable
private fun MainShell(api: SupabaseApi, session: CoupleSession, onLogout: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableStateOf(MainTab.HOME) }
    var events by remember { mutableStateOf(emptyList<CoupleEvent>()) }
    var expenses by remember { mutableStateOf(emptyList<CoupleExpense>()) }
    var memories by remember { mutableStateOf(emptyList<CoupleMemory>()) }
    var ideas by remember { mutableStateOf(emptyList<DateIdea>()) }
    var monthlyBudget by remember { mutableStateOf<MonthlyBudget?>(null) }
    var loading by remember { mutableStateOf(true) }
    var syncing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var showEventDialog by remember { mutableStateOf(false) }
    var showBudgetDialog by remember { mutableStateOf(false) }
    var showExpenseDialog by remember { mutableStateOf(false) }
    var showMemoryDialog by remember { mutableStateOf(false) }
    var showIdeaDialog by remember { mutableStateOf(false) }
    var editingEvent by remember { mutableStateOf<CoupleEvent?>(null) }

    suspend fun refreshAll() {
        syncing = true
        runCatching {
            events = api.getEvents()
            expenses = api.getExpenses()
            monthlyBudget = api.getCurrentBudget()
            memories = api.getMemories()
            ideas = api.getIdeas()
            EventReminderScheduler.schedule(context, events)
            OurDateWidgetProvider.updateAll(context, events)
            error = ""
        }.onFailure { error = it.message ?: "Could not refresh shared data." }
        syncing = false
        loading = false
    }

    LaunchedEffect(session.userId) {
        api.setSession(session)
        refreshAll()
        val request = PeriodicWorkRequestBuilder<OurDateSyncWorker>(15, TimeUnit.MINUTES).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork("our_date_background_sync", ExistingPeriodicWorkPolicy.UPDATE, request)
        while (true) {
            delay(30_000)
            refreshAll()
        }
    }

    val totalSpent = expenses.sumOf { it.amount }
    val currentMonthExpenses = expenses.filter {
        runCatching { java.time.OffsetDateTime.parse(it.spentAt).toLocalDate().monthValue == LocalDate.now().monthValue && java.time.OffsetDateTime.parse(it.spentAt).toLocalDate().year == LocalDate.now().year }.getOrDefault(true)
    }.sumOf { it.amount }

    BoxWithConstraints(Modifier.fillMaxSize().background(Ivory)) {
        val wide = maxWidth >= 720.dp
        Row(Modifier.fillMaxSize()) {
            if (wide) {
                NavigationRail(containerColor = Ivory, header = {
                    Box(Modifier.padding(vertical = 18.dp).size(46.dp).background(Navy, CircleShape), contentAlignment = Alignment.Center) {
                        Text("♡", color = Color(0xFFFFC2D3), fontSize = 25.sp)
                    }
                }) {
                    MainTab.values().forEach { tab ->
                        NavigationRailItem(
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab },
                            icon = { TabIcon(tab) },
                            label = { Text(tab.label) }, alwaysShowLabel = true,
                            colors = NavigationRailItemDefaults.colors(selectedIconColor = Navy, selectedTextColor = Navy, indicatorColor = BlueTile)
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    NavigationRailItem(selected = false, onClick = onLogout, icon = { Icon(Icons.Default.Logout, null) }, label = { Text("Sign out") }, alwaysShowLabel = true)
                }
            }
            Column(Modifier.fillMaxSize().weight(1f)) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = if (wide) 28.dp else 20.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("OUR DATE ♡", color = Navy, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp)
                        Text("Plan • Share • Grow Together", color = Muted, fontSize = 11.sp)
                    }
                    if (syncing) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Navy)
                    else IconButton(onClick = { scope.launch { refreshAll() } }) { Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = Navy) }
                    if (!wide) IconButton(onClick = onLogout) { Icon(Icons.Default.Logout, contentDescription = "Sign out", tint = Navy) }
                }
                if (error.isNotBlank()) {
                    Text(error, color = Color(0xFFB3261E), fontSize = 12.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when (selectedTab) {
                        MainTab.HOME -> HomePage(events, monthlyBudget, currentMonthExpenses, totalSpent, wide, loading, onAddEvent = { showEventDialog = true }, onGoPlans = { selectedTab = MainTab.PLANS })
                        MainTab.PLANS -> PlansPage(events, wide, onAdd = { editingEvent = null; showEventDialog = true }, onEdit = { editingEvent = it; showEventDialog = true }, onMain = { id -> scope.launch { runCatching { api.setMainEvent(id); refreshAll() }.onFailure { error = it.message ?: "Update failed." } } }, onComplete = { id -> scope.launch { runCatching { api.updateEventStatus(id, "completed"); refreshAll() }.onFailure { error = it.message ?: "Update failed." } } }, onDelete = { id -> scope.launch { runCatching { api.deleteEvent(id); refreshAll() }.onFailure { error = it.message ?: "Delete failed." } } })
                        MainTab.BUDGET -> BudgetPage(monthlyBudget, currentMonthExpenses, expenses, wide, onSetBudget = { showBudgetDialog = true }, onAddExpense = { showExpenseDialog = true })
                        MainTab.MEMORIES -> MemoriesPage(memories, wide, onAdd = { showMemoryDialog = true })
                        MainTab.IDEAS -> IdeasPage(ideas, wide, onAdd = { showIdeaDialog = true })
                    }
                }
                if (!wide) NavigationBar(containerColor = White, tonalElevation = 8.dp) {
                    MainTab.values().forEach { tab ->
                        NavigationBarItem(
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab },
                            icon = { TabIcon(tab) }, label = { Text(tab.label, fontSize = 10.sp) }, alwaysShowLabel = true,
                            colors = NavigationBarItemDefaults.colors(selectedIconColor = Navy, selectedTextColor = Navy, indicatorColor = BlueTile)
                        )
                    }
                }
            }
        }
    }

    if (showEventDialog) EventFormDialog(initial = editingEvent, onDismiss = { showEventDialog = false; editingEvent = null }, onSave = { draft ->
        showEventDialog = false
        val existing = editingEvent
        editingEvent = null
        scope.launch { runCatching { if (existing == null) api.createEvent(draft.title, draft.description, draft.location, draft.date, draft.time, draft.budget, draft.isMain, draft.dayBefore, draft.eventDay, draft.hourBefore) else api.updateEvent(existing.id, draft.title, draft.description, draft.location, draft.date, draft.time, draft.budget, draft.isMain, draft.dayBefore, draft.eventDay, draft.hourBefore); refreshAll() }.onFailure { error = it.message ?: "Could not save event." } }
    })
    if (showBudgetDialog) BudgetFormDialog(current = monthlyBudget?.amount ?: 0.0, onDismiss = { showBudgetDialog = false }, onSave = { amount ->
        showBudgetDialog = false
        scope.launch { runCatching { api.saveCurrentBudget(amount); refreshAll() }.onFailure { error = it.message ?: "Could not save budget." } }
    })
    if (showExpenseDialog) ExpenseFormDialog(onDismiss = { showExpenseDialog = false }, onSave = { title, category, amount, paidBy ->
        showExpenseDialog = false
        scope.launch { runCatching { api.addExpense(title, category, amount, paidBy); refreshAll() }.onFailure { error = it.message ?: "Could not save expense." } }
    })
    if (showMemoryDialog) MemoryFormDialog(onDismiss = { showMemoryDialog = false }, onSave = { title, note ->
        showMemoryDialog = false
        scope.launch { runCatching { api.addMemory(title, note); refreshAll() }.onFailure { error = it.message ?: "Could not save memory." } }
    })
    if (showIdeaDialog) IdeaFormDialog(onDismiss = { showIdeaDialog = false }, onSave = { title, description, budget, category ->
        showIdeaDialog = false
        scope.launch { runCatching { api.addIdea(title, description, budget, category); refreshAll() }.onFailure { error = it.message ?: "Could not save idea." } }
    })
}

@Composable
private fun TabIcon(tab: MainTab) {
    val icon = when (tab) {
        MainTab.HOME -> Icons.Default.Home
        MainTab.PLANS -> Icons.Default.CalendarMonth
        MainTab.BUDGET -> Icons.Default.AccountBalanceWallet
        MainTab.MEMORIES -> Icons.Default.Favorite
        MainTab.IDEAS -> Icons.Default.Lightbulb
    }
    Icon(icon, contentDescription = tab.label)
}

@Composable
private fun HomePage(
    events: List<CoupleEvent>, budget: MonthlyBudget?, monthSpent: Double, allSpent: Double,
    wide: Boolean, loading: Boolean, onAddEvent: () -> Unit, onGoPlans: () -> Unit
) {
    val active = events.filter { it.status != "cancelled" && it.status != "completed" && it.startInstant().isAfter(java.time.Instant.now().minusSeconds(3600)) }
    val next = active.minByOrNull { it.startInstant() }
    val main = active.firstOrNull { it.isMainEvent } ?: next
    val currency = remember { NumberFormat.getCurrencyInstance(Locale("en", "PH")) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = if (wide) 28.dp else 18.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("A little time together goes a long way.", color = Muted, fontSize = 13.sp)
            Text("Your shared plans", color = Navy, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold)
        }
        if (wide) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                EventHighlightCard("NEXT DATE", next, BlueTile, Modifier.weight(1f), "No upcoming date")
                EventHighlightCard("MAIN EVENT ♡", main, PinkTile, Modifier.weight(1f), "Choose a special event")
            }
        } else {
            EventHighlightCard("NEXT DATE", next, BlueTile, Modifier.fillMaxWidth(), "No upcoming date")
            EventHighlightCard("MAIN EVENT ♡", main, PinkTile, Modifier.fillMaxWidth(), "Choose a special event")
        }
        Surface(color = White, shape = RoundedCornerShape(22.dp), border = androidx.compose.foundation.BorderStroke(1.dp, Border)) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("DATE BUDGET", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                        Text(currency.format(budget?.amount ?: 0.0), color = Navy, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("SPENT THIS MONTH", color = Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        Text(currency.format(monthSpent), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                val ratio = if ((budget?.amount ?: 0.0) > 0) (monthSpent / budget!!.amount).toFloat().coerceIn(0f, 1f) else 0f
                LinearProgressIndicator(progress = { ratio }, modifier = Modifier.fillMaxWidth().height(8.dp), color = Color(0xFF7895D1), trackColor = Color(0xFFE9EDF4))
                Text(if ((budget?.amount ?: 0.0) > 0) "${currency.format((budget!!.amount - monthSpent).coerceAtLeast(0.0))} remaining" else "Set a monthly budget to start tracking together.", color = Muted, fontSize = 11.sp)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("UP NEXT", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Text("Your calendar", color = Navy, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            }
            TextButton(onClick = onGoPlans) { Text("See all", color = Navy) }
        }
        if (loading) CircularProgressIndicator(color = Navy, modifier = Modifier.align(Alignment.CenterHorizontally))
        else if (active.isEmpty()) EmptyState("No plans yet", "Start with a date you both want to look forward to.", "＋ Plan a date", onAddEvent)
        else active.take(3).forEach { EventRowCard(it) }
        if (events.isNotEmpty()) Text("${events.size} shared plans · ${currency.format(allSpent)} total expenses recorded", color = Muted, fontSize = 10.sp)
        Spacer(Modifier.height(18.dp))
    }
}

@Composable
private fun EventHighlightCard(label: String, event: CoupleEvent?, color: Color, modifier: Modifier, emptyTitle: String) {
    Surface(color = color, shape = RoundedCornerShape(24.dp), border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.85f)), modifier = modifier) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, color = if (color == PinkTile) Color(0xFF99566F) else Color(0xFF61779D), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Spacer(Modifier.weight(1f))
                Text(if (color == PinkTile) "♡" else "✦", color = if (color == PinkTile) Color(0xFFD66B91) else Color(0xFF6C8CC7), fontSize = 17.sp)
            }
            Text(event?.title ?: emptyTitle, color = Navy, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(event?.let { "${it.dateLabel()} · ${it.timeLabel()}" } ?: "Your next plan will appear here", color = NavySoft, fontSize = 12.sp)
            Text(event?.let { "${it.countdownLabel()}${if (it.location.isNotBlank()) "  •  ${it.location}" else ""}" } ?: "Plan something together", color = Muted, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun PlansPage(
    events: List<CoupleEvent>, wide: Boolean, onAdd: () -> Unit, onEdit: (CoupleEvent) -> Unit,
    onMain: (String) -> Unit, onComplete: (String) -> Unit, onDelete: (String) -> Unit
) {
    Column(Modifier.fillMaxSize().padding(horizontal = if (wide) 26.dp else 18.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("MAKE TIME FOR EACH OTHER", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Text("Date plans", color = Navy, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            }
            Button(onClick = onAdd, colors = ButtonDefaults.buttonColors(containerColor = Navy), shape = RoundedCornerShape(14.dp)) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(5.dp)); Text("Add date") }
        }
        Spacer(Modifier.height(14.dp))
        if (events.isEmpty()) {
            EmptyState("Your calendar is waiting", "Add your first date, anniversary or special plan.", "＋ Add your first date", onAdd)
        } else if (wide) {
            LazyVerticalGrid(columns = GridCells.Adaptive(320.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                items(events, key = { it.id }) { EventManageCard(it, onEdit, onMain, onComplete, onDelete) }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(11.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
                items(events, key = { it.id }) { EventManageCard(it, onEdit, onMain, onComplete, onDelete) }
            }
        }
    }
}

@Composable
private fun EventManageCard(event: CoupleEvent, onEdit: (CoupleEvent) -> Unit, onMain: (String) -> Unit, onComplete: (String) -> Unit, onDelete: (String) -> Unit) {
    Surface(color = White, shape = RoundedCornerShape(20.dp), border = androidx.compose.foundation.BorderStroke(1.dp, Border)) {
        Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(color = if (event.isMainEvent) PinkTile else BlueTile, shape = RoundedCornerShape(10.dp)) {
                    Text(if (event.isMainEvent) "MAIN ♡" else event.status.uppercase(), modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp), color = Navy, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.weight(1f))
                Text(event.countdownLabel(), color = Muted, fontSize = 10.sp)
            }
            Text(event.title, color = Navy, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text("${event.dateLabel()} · ${event.timeLabel()}", color = Ink, fontSize = 12.sp)
            if (event.location.isNotBlank()) Text("⌖  ${event.location}", color = Muted, fontSize = 11.sp)
            if (event.description.isNotBlank()) Text(event.description, color = Muted, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { onEdit(event) }, contentPadding = PaddingValues(horizontal = 7.dp)) { Text("Edit", fontSize = 10.sp) }
                TextButton(onClick = { onMain(event.id) }, contentPadding = PaddingValues(horizontal = 7.dp)) { Text(if (event.isMainEvent) "Main event" else "Make main", fontSize = 10.sp) }
                TextButton(onClick = { onComplete(event.id) }, contentPadding = PaddingValues(horizontal = 7.dp)) { Text("Complete", fontSize = 10.sp) }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { onDelete(event.id) }, contentPadding = PaddingValues(horizontal = 7.dp)) { Text("Delete", color = Color(0xFFB64B5B), fontSize = 10.sp) }
            }
        }
    }
}

@Composable
private fun EventRowCard(event: CoupleEvent) {
    Surface(color = White, shape = RoundedCornerShape(17.dp), border = androidx.compose.foundation.BorderStroke(1.dp, Border)) {
        Row(Modifier.fillMaxWidth().padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.width(54.dp).background(BlueTile, RoundedCornerShape(12.dp)).padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(event.localDateTime().dayOfMonth.toString(), color = Navy, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Text(event.localDateTime().month.name.take(3), color = Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(event.title, color = Navy, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text("${event.timeLabel()}${if (event.location.isNotBlank()) " · ${event.location}" else ""}", color = Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (event.isMainEvent) Text("♡", color = Color(0xFFD66B91), fontSize = 20.sp)
        }
    }
}

@Composable
private fun BudgetPage(budget: MonthlyBudget?, monthSpent: Double, expenses: List<CoupleExpense>, wide: Boolean, onSetBudget: () -> Unit, onAddExpense: () -> Unit) {
    val currency = remember { NumberFormat.getCurrencyInstance(Locale("en", "PH")) }
    Column(Modifier.fillMaxSize().padding(horizontal = if (wide) 26.dp else 18.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("PLAN YOUR SPENDING TOGETHER", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Text("Date budget", color = Navy, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            }
            TextButton(onClick = onSetBudget) { Text("Set budget") }
        }
        Spacer(Modifier.height(12.dp))
        Surface(color = Navy, shape = RoundedCornerShape(23.dp)) {
            Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("THIS MONTH'S BUDGET", color = Color(0xFFCAD7F3), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Text(currency.format(budget?.amount ?: 0.0), color = White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Text("${currency.format(monthSpent)} spent  ·  ${currency.format(((budget?.amount ?: 0.0) - monthSpent).coerceAtLeast(0.0))} remaining", color = Color(0xFFE1E7F5), fontSize = 12.sp)
                val ratio = if ((budget?.amount ?: 0.0) > 0) (monthSpent / budget!!.amount).toFloat().coerceIn(0f, 1f) else 0f
                LinearProgressIndicator(progress = { ratio }, modifier = Modifier.fillMaxWidth().height(7.dp), color = Color(0xFFF2B4C7), trackColor = Color(0xFF465C85))
            }
        }
        Spacer(Modifier.height(12.dp))
        Button(onClick = onAddExpense, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Navy), shape = RoundedCornerShape(14.dp)) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(6.dp)); Text("Add an expense") }
        Spacer(Modifier.height(12.dp))
        Text("Recent expenses", color = Navy, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        if (expenses.isEmpty()) Text("No expenses recorded yet.", color = Muted, fontSize = 12.sp)
        else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
            items(expenses) { expense ->
                Surface(color = White, shape = RoundedCornerShape(15.dp), border = androidx.compose.foundation.BorderStroke(1.dp, Border)) {
                    Row(Modifier.fillMaxWidth().padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(expense.title, color = Navy, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text("${expense.category} · Paid by ${expense.paidBy}", color = Muted, fontSize = 10.sp)
                        }
                        Text(currency.format(expense.amount), color = Navy, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun MemoriesPage(memories: List<CoupleMemory>, wide: Boolean, onAdd: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = if (wide) 26.dp else 18.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("LITTLE MOMENTS, BIG MEMORIES", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Text("Our memories", color = Navy, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            }
            Button(onClick = onAdd, colors = ButtonDefaults.buttonColors(containerColor = Navy), shape = RoundedCornerShape(14.dp)) { Icon(Icons.Default.Add, null); Text(" Add") }
        }
        Spacer(Modifier.height(12.dp))
        if (memories.isEmpty()) EmptyState("Save a little moment", "Write down a favorite date, milestone or memory.", "＋ Add a memory", onAdd)
        else LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
            items(memories, key = { it.id }) { memory ->
                Surface(color = if (memories.indexOf(memory) % 2 == 0) PinkTile else White, shape = RoundedCornerShape(18.dp), border = androidx.compose.foundation.BorderStroke(1.dp, Border)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(memory.memoryDate, color = Muted, fontSize = 10.sp)
                        Text(memory.title.ifBlank { "A memory together" }, color = Navy, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text(memory.note, color = Ink, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun IdeasPage(ideas: List<DateIdea>, wide: Boolean, onAdd: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = if (wide) 26.dp else 18.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("WHEN YOU NEED A LITTLE INSPIRATION", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Text("Date ideas", color = Navy, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            }
            Button(onClick = onAdd, colors = ButtonDefaults.buttonColors(containerColor = Navy), shape = RoundedCornerShape(14.dp)) { Icon(Icons.Default.Add, null); Text(" Add idea") }
        }
        Spacer(Modifier.height(12.dp))
        if (ideas.isEmpty()) EmptyState("Save an idea for later", "Add places to visit, food to try or things to do together.", "＋ Add an idea", onAdd)
        else LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
            items(ideas, key = { it.id }) { idea ->
                Surface(color = White, shape = RoundedCornerShape(18.dp), border = androidx.compose.foundation.BorderStroke(1.dp, Border)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(idea.category.uppercase(), color = Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        Text(idea.title, color = Navy, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        if (idea.description.isNotBlank()) Text(idea.description, color = Muted, fontSize = 12.sp)
                        if (idea.estimatedBudget > 0) Text("Estimated budget: ${NumberFormat.getCurrencyInstance(Locale("en", "PH")).format(idea.estimatedBudget)}", color = Navy, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyState(title: String, subtitle: String, action: String, onAction: () -> Unit) {
    Surface(color = White.copy(alpha = 0.75f), shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text("♡", color = Color(0xFFD77B9B), fontSize = 32.sp)
            Text(title, color = Navy, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = Muted, fontSize = 12.sp)
            Button(onClick = onAction, colors = ButtonDefaults.buttonColors(containerColor = Navy), shape = RoundedCornerShape(13.dp)) { Text(action) }
        }
    }
}

private data class EventDraft(
    val title: String, val description: String, val location: String,
    val date: LocalDate, val time: LocalTime, val budget: Double, val isMain: Boolean,
    val dayBefore: Boolean, val eventDay: Boolean, val hourBefore: Boolean
)

@Composable
private fun EventFormDialog(initial: CoupleEvent?, onDismiss: () -> Unit, onSave: (EventDraft) -> Unit) {
    var title by remember(initial?.id) { mutableStateOf(initial?.title ?: "") }
    var description by remember(initial?.id) { mutableStateOf(initial?.description ?: "") }
    var location by remember(initial?.id) { mutableStateOf(initial?.location ?: "") }
    var date by remember(initial?.id) { mutableStateOf(initial?.localDateTime()?.toLocalDate()?.toString() ?: LocalDate.now().plusDays(2).toString()) }
    var time by remember(initial?.id) { mutableStateOf(initial?.localDateTime()?.toLocalTime()?.withSecond(0)?.toString() ?: "19:00") }
    var budget by remember(initial?.id) { mutableStateOf(initial?.budgetAmount?.toString() ?: "0") }
    var isMain by remember(initial?.id) { mutableStateOf(initial?.isMainEvent ?: false) }
    var dayBefore by remember(initial?.id) { mutableStateOf(initial?.reminderDayBefore ?: true) }
    var eventDay by remember(initial?.id) { mutableStateOf(initial?.reminderEventDay ?: true) }
    var hourBefore by remember(initial?.id) { mutableStateOf(initial?.reminderHourBefore ?: true) }
    var error by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Plan a date" else "Edit date", color = Navy, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Event name *") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(description, { description = it }, label = { Text("What are you doing?") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(location, { location = it }, label = { Text("Location") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(date, { date = it }, label = { Text("Date (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(time, { time = it }, label = { Text("Time (24-hour HH:MM)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(budget, { budget = it }, label = { Text("Planned budget (PHP)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(isMain, { isMain = it }); Text("Mark as main event", fontSize = 12.sp) }
                Text("Reminders", color = Navy, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(dayBefore, { dayBefore = it }); Text("1 day before", fontSize = 12.sp) }
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(eventDay, { eventDay = it }); Text("Event day at 9:00 AM", fontSize = 12.sp) }
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(hourBefore, { hourBefore = it }); Text("1 hour before", fontSize = 12.sp) }
                if (error.isNotBlank()) Text(error, color = Color(0xFFB3261E), fontSize = 11.sp)
            }
        },
        confirmButton = {
            Button(onClick = {
                runCatching {
                    require(title.isNotBlank()) { "Event name is required." }
                    val parsedDate = LocalDate.parse(date.trim())
                    val parsedTime = LocalTime.parse(time.trim())
                    val parsedBudget = budget.toDoubleOrNull() ?: 0.0
                    require(parsedBudget >= 0) { "Budget cannot be negative." }
                    onSave(EventDraft(title, description, location, parsedDate, parsedTime, parsedBudget, isMain, dayBefore, eventDay, hourBefore))
                }.onFailure { error = it.message ?: "Check the event details." }
            }, colors = ButtonDefaults.buttonColors(containerColor = Navy)) { Text(if (initial == null) "Save date" else "Update date") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        containerColor = White,
        shape = RoundedCornerShape(22.dp)
    )
}

@Composable
private fun BudgetFormDialog(current: Double, onDismiss: () -> Unit, onSave: (Double) -> Unit) {
    var amount by remember { mutableStateOf(if (current > 0) current.toString() else "") }
    var error by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Monthly date budget") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Set the amount you both plan to spend this month.", color = Muted, fontSize = 12.sp)
            OutlinedTextField(amount, { amount = it }, label = { Text("Amount in PHP") }, singleLine = true)
            if (error.isNotBlank()) Text(error, color = Color.Red, fontSize = 11.sp)
        } },
        confirmButton = { Button(onClick = { val parsed = amount.toDoubleOrNull(); if (parsed == null || parsed < 0) error = "Enter a valid amount." else onSave(parsed) }, colors = ButtonDefaults.buttonColors(containerColor = Navy)) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }, containerColor = White, shape = RoundedCornerShape(22.dp))
}

@Composable
private fun ExpenseFormDialog(onDismiss: () -> Unit, onSave: (String, String, Double, String) -> Unit) {
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Food") }
    var amount by remember { mutableStateOf("") }
    var paidBy by remember { mutableStateOf("Shared") }
    var error by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Add an expense") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(title, { title = it }, label = { Text("Expense name") }, singleLine = true)
            OutlinedTextField(category, { category = it }, label = { Text("Category") }, singleLine = true)
            OutlinedTextField(amount, { amount = it }, label = { Text("Amount (PHP)") }, singleLine = true)
            OutlinedTextField(paidBy, { paidBy = it }, label = { Text("Paid by (You / Partner / Shared)") }, singleLine = true)
            if (error.isNotBlank()) Text(error, color = Color.Red, fontSize = 11.sp)
        } },
        confirmButton = { Button(onClick = { val n = amount.toDoubleOrNull(); if (title.isBlank() || n == null || n < 0) error = "Enter an expense name and valid amount." else onSave(title, category, n, paidBy) }, colors = ButtonDefaults.buttonColors(containerColor = Navy)) { Text("Save expense") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }, containerColor = White, shape = RoundedCornerShape(22.dp))
}

@Composable
private fun MemoryFormDialog(onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var title by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Save a memory") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(title, { title = it }, label = { Text("Title") }, singleLine = true)
            OutlinedTextField(note, { note = it }, label = { Text("Your memory") }, minLines = 3)
        } },
        confirmButton = { Button(onClick = { if (title.isNotBlank() || note.isNotBlank()) onSave(title, note) }, colors = ButtonDefaults.buttonColors(containerColor = Navy)) { Text("Save memory") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }, containerColor = White, shape = RoundedCornerShape(22.dp))
}

@Composable
private fun IdeaFormDialog(onDismiss: () -> Unit, onSave: (String, String, Double, String) -> Unit) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var budget by remember { mutableStateOf("0") }
    var category by remember { mutableStateOf("Activity") }
    var error by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Save a date idea") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(title, { title = it }, label = { Text("Idea") }, singleLine = true)
            OutlinedTextField(description, { description = it }, label = { Text("Details") })
            OutlinedTextField(category, { category = it }, label = { Text("Category") }, singleLine = true)
            OutlinedTextField(budget, { budget = it }, label = { Text("Estimated budget (PHP)") }, singleLine = true)
            if (error.isNotBlank()) Text(error, color = Color.Red, fontSize = 11.sp)
        } },
        confirmButton = { Button(onClick = { val n = budget.toDoubleOrNull(); if (title.isBlank() || n == null || n < 0) error = "Enter an idea and valid budget." else onSave(title, description, n, category) }, colors = ButtonDefaults.buttonColors(containerColor = Navy)) { Text("Save idea") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }, containerColor = White, shape = RoundedCornerShape(22.dp))
}
