package io.github.hofheinz.easywalk

import android.Manifest
import android.content.Context
import android.content.Intent
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.location.LocationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.hofheinz.easywalk.core.Area
import io.github.hofheinz.easywalk.core.Hills
import io.github.hofheinz.easywalk.core.LatLon
import io.github.hofheinz.easywalk.core.MedalState
import io.github.hofheinz.easywalk.core.TrackPoint
import io.github.hofheinz.easywalk.core.WalkSummary
import io.github.hofheinz.easywalk.core.encouragementFor
import io.github.hofheinz.easywalk.core.feelingRecord
import io.github.hofheinz.easywalk.core.medalStates
import io.github.hofheinz.easywalk.core.minutesPerWeek
import io.github.hofheinz.easywalk.core.routeHighlight
import io.github.hofheinz.easywalk.core.suggestedMedal
import io.github.hofheinz.easywalk.core.usualMinutes
import io.github.hofheinz.easywalk.core.weeksFor
import io.github.hofheinz.easywalk.record.RecordingService
import io.github.hofheinz.easywalk.ui.AREA_SIDE_M
import io.github.hofheinz.easywalk.ui.AllOnMapScreen
import io.github.hofheinz.easywalk.ui.BeginningScreen
import io.github.hofheinz.easywalk.ui.Connection
import io.github.hofheinz.easywalk.ui.EasyWalkTheme
import io.github.hofheinz.easywalk.ui.FactScreen
import io.github.hofheinz.easywalk.ui.FactsScreen
import io.github.hofheinz.easywalk.ui.FinishedScreen
import io.github.hofheinz.easywalk.ui.HomeScreen
import io.github.hofheinz.easywalk.ui.MedalScreen
import io.github.hofheinz.easywalk.ui.MedalsScreen
import io.github.hofheinz.easywalk.ui.ProgressScreen
import io.github.hofheinz.easywalk.ui.Question
import io.github.hofheinz.easywalk.ui.RecordingScreen
import io.github.hofheinz.easywalk.ui.SaveMapScreen
import io.github.hofheinz.easywalk.ui.Tab
import io.github.hofheinz.easywalk.ui.TabScaffold
import io.github.hofheinz.easywalk.ui.WalkScreen
import io.github.hofheinz.easywalk.ui.WalksScreen
import io.github.hofheinz.easywalk.ui.rememberConnection
import io.github.hofheinz.easywalk.ui.shareWalk
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val transparent = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(transparent, transparent)
        setContent { EasyWalkTheme { EasyWalk(application as EasyWalkApp) } }
    }
}

@Composable
internal fun EasyWalk(app: EasyWalkApp) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val zone = remember { ZoneId.systemDefault() }
    val walks by app.repository.walks.collectAsStateWithLifecycle(null)
    val recording by app.recorder.recording.collectAsStateWithLifecycle()
    val goal by app.goal.value.collectAsStateWithLifecycle()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var finishedId by rememberSaveable { mutableStateOf<Long?>(null) }
    var addingBeginning by rememberSaveable { mutableStateOf(false) }
    // Where to go after a finished walk. The pages may not exist yet: if Android closed the screen during the
    // walk, the app has opened with the recording and has not come to the NavHost below.
    var next by rememberSaveable { mutableStateOf<String?>(null) }
    val facts by app.rewards.facts.collectAsStateWithLifecycle(emptyList())
    val medals by app.rewards.medals.collectAsStateWithLifecycle(emptyList())
    val connection by rememberConnection()
    val saved by app.savedMaps.areas.collectAsStateWithLifecycle()
    val nav = rememberNavController()

    LifecycleResumeEffect(Unit) {
        now = System.currentTimeMillis()
        // A recording that was cut off, for example by an empty battery, carries on. This has to happen
        // while the app is visible, otherwise Android does not allow the use of GPS.
        if (RecordingService.hasGpsPermission(context)) {
            scope.launch { if (app.recorder.recording.value == null && app.hasWalkToResume()) RecordingService.start(context) }
        }
        app.fillMissingHeights()
        onPauseOrDispose { }
    }
    LaunchedEffect(recording != null) {
        while (recording != null) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
    }

    val start = rememberStartWalk { RecordingService.start(context) }
    val current = recording
    val all = walks ?: return
    val finished = finishedId?.let { id -> all.find { it.id == id } }
    val thisWeek = minutesPerWeek(all, now, zone, 1).single()
    val totalClimb = all.sumOf { it.climbM ?: 0 }

    val today = now / DAY_MS
    val medalStates by produceState(emptyList<MedalState>(), all, facts, medals, goal, today) {
        value = withContext(Dispatchers.Default) { medalStates(all, facts, medals, goal, now, zone) }
    }

    if (current != null) {
        LaunchedEffect(Unit) { app.savedMaps.load() }
        val here = current.points.lastOrNull()?.position
        val manager = context.getSystemService(LocationManager::class.java)
        RecordingScreen(
            recording = current,
            now = now,
            gpsOn = remember(now) { LocationManagerCompat.isLocationEnabled(manager) },
            mapMissing = connection == Connection.NONE && here != null && saved.none { it.complete && here in it.area },
            onSwitchGpsOn = { context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) },
            onFinish = {
                app.scope.launch {
                    finishedId = app.recorder.finish(System.currentTimeMillis())
                    app.fillMissingHeights()
                }
            },
        )
        return
    }
    if (finished != null && addingBeginning) {
        BackHandler { addingBeginning = false }
        Beginning(app, finished) { addingBeginning = false }
        return
    }
    if (finished != null) {
        val leaveTo = { route: String ->
            finishedId = null
            next = route
        }
        BackHandler { leaveTo(Tab.WALK.route) }
        val points by remember(finished.id) { app.repository.track(finished.id) }.collectAsStateWithLifecycle(emptyList())
        FinishedScreen(
            walk = finished,
            hills = remember(points) { Hills.of(points) },
            encouragement = remember(finished, all, facts, medals, goal) { encouragementFor(finished, all, facts, medals, goal, zone) },
            minutesThisWeek = thisWeek,
            goal = goal,
            onFeeling = { app.scope.launch { app.repository.setFeeling(finished.id, it) } },
            onMap = { leaveTo("walk/${finished.id}") },
            onBeginning = { addingBeginning = true },
            onDone = { leaveTo(Tab.WALK.route) },
        )
        return
    }
    val collected = remember(facts) { facts.map { it.fact }.distinct().reversed() }
    NavHost(
        nav, Tab.WALK.route,
        enterTransition = { EnterTransition.None }, exitTransition = { ExitTransition.None },
    ) {
        val select = { tab: Tab ->
            nav.navigate(tab.route) {
                popUpTo(Tab.WALK.route)
                launchSingleTop = true
            }
        }
        composable(Tab.WALK.route) {
            TabScaffold(Tab.WALK, select) { HomeScreen(thisWeek, goal, totalClimb, start) { select(Tab.PROGRESS) } }
        }
        composable(Tab.WALKS.route) {
            TabScaffold(Tab.WALKS, select) { WalksScreen(all, { nav.navigate("walk/$it") }, { nav.navigate("map") }, { nav.navigate("save") }) }
        }
        composable(Tab.PROGRESS.route) {
            TabScaffold(Tab.PROGRESS, select) {
                ProgressScreen(
                    totalClimb, minutesPerWeek(all, now, zone, 6), weeksFor(all, now, zone), feelingRecord(all), goal,
                    medalStates, remember(medalStates) { suggestedMedal(medalStates, all, now, zone) }, collected.size,
                    app.goal::set, { nav.navigate("medals") }, { nav.navigate("facts") },
                )
            }
        }
        composable("medals") { MedalsScreen(medalStates, { nav.navigate("medal/${it.name}") }) { nav.popBackStack() } }
        composable("medal/{name}") { entry ->
            val state = medalStates.find { it.medal.name == entry.arguments?.getString("name") }
            if (state != null) MedalScreen(state, goal, remember(all) { usualMinutes(all) }) { nav.popBackStack() }
        }
        composable("facts") { FactsScreen(collected, { nav.navigate("fact/${it.name}") }) { nav.popBackStack() } }
        composable("fact/{name}") { entry ->
            val fact = collected.find { it.name == entry.arguments?.getString("name") }
            if (fact != null) FactScreen(fact) { nav.popBackStack() }
        }
        composable("map") { AllOnMapScreen(all) { nav.popBackStack() } }
        composable("save") {
            LaunchedEffect(Unit) { app.savedMaps.load() }
            val home = remember { all.firstNotNullOfOrNull { it.line.firstOrNull() } ?: lastKnownPosition(context) }
            SaveMapScreen(
                areas = saved,
                connection = connection,
                start = home?.let { Area.around(it, AREA_SIDE_M) },
                onSave = app.savedMaps::save,
                onResume = app.savedMaps::resume,
                onDelete = app.savedMaps::delete,
                onBack = { nav.popBackStack() },
            )
        }
        composable("walk/{id}", listOf(navArgument("id") { type = NavType.LongType })) { entry ->
            val id = entry.arguments?.getLong("id") ?: return@composable
            val walk = all.find { it.id == id }
            if (walk != null) {
                WalkDetails(app, walk, all, onBack = { nav.popBackStack() }, onBeginning = { nav.navigate("beginning/$id") }) {
                    nav.popBackStack()
                    app.scope.launch { app.repository.delete(id) }
                }
            }
        }
        composable("beginning/{id}", listOf(navArgument("id") { type = NavType.LongType })) { entry ->
            val id = entry.arguments?.getLong("id") ?: return@composable
            all.find { it.id == id }?.let { Beginning(app, it) { nav.popBackStack() } }
        }
    }
    LaunchedEffect(next) {
        val route = next ?: return@LaunchedEffect
        nav.popBackStack(Tab.WALK.route, false)
        if (route != Tab.WALK.route) nav.navigate(route)
        next = null
    }
}

private const val DAY_MS = 24 * 60 * 60_000L

@Composable
private fun WalkDetails(
    app: EasyWalkApp,
    walk: WalkSummary,
    all: List<WalkSummary>,
    onBack: () -> Unit,
    onBeginning: () -> Unit,
    onDelete: () -> Unit,
) {
    val points by remember(walk.id) { app.repository.track(walk.id) }.collectAsStateWithLifecycle(null)
    val note = remember(walk, all) { routeHighlight(walk, all.filter { it.startedAt < walk.startedAt }) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var sharing by remember { mutableStateOf(false) }
    points?.let { track ->
        WalkScreen(walk, track, note, onBack, onBeginning, onDelete, sharing) {
            if (sharing) return@WalkScreen
            sharing = true
            // Stops if the user goes back before the picture is ready.
            scope.launch {
                try {
                    shareWalk(context, walk, track)
                } finally {
                    sharing = false
                }
            }
        }
    }
}

@Composable
private fun Beginning(app: EasyWalkApp, walk: WalkSummary, onClose: () -> Unit) {
    // Only read once: the points change while the result is being stored.
    val points by produceState<List<TrackPoint>?>(null) { value = app.repository.track(walk.id).first() }
    points?.let {
        BeginningScreen(
            points = it,
            durationMs = walk.durationMs - walk.addedMs,
            onSave = { corners ->
                app.scope.launch { app.repository.setBeginning(walk.id, corners) }
                onClose()
            },
            onBack = onClose,
        )
    }
}

/** Where the phone was last, if Android already knows. */
private fun lastKnownPosition(context: Context): LatLon? {
    if (!RecordingService.hasGpsPermission(context)) return null
    val manager = context.getSystemService(LocationManager::class.java)
    return try {
        manager.allProviders.mapNotNull { manager.getLastKnownLocation(it) }.maxByOrNull { it.time }?.let { LatLon(it.latitude, it.longitude) }
    } catch (_: SecurityException) {
        null
    }
}

/**
 * Returns the action for the Start button. The first time, it explains why GPS is needed before Android
 * asks for permission, because people tend to say no to a question they do not expect.
 */
@Composable
private fun rememberStartWalk(onReady: () -> Unit): () -> Unit {
    val context = LocalContext.current
    var explaining by rememberSaveable { mutableStateOf(false) }
    var refused by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(RequestMultiplePermissions()) {
        if (RecordingService.hasGpsPermission(context)) onReady() else refused = true
    }
    if (explaining) {
        Question(
            title = stringResource(R.string.permission_title),
            text = stringResource(R.string.permission_text),
            yes = stringResource(R.string.permission_ok),
            no = stringResource(R.string.not_now),
            onYes = {
                explaining = false
                launcher.launch(
                    buildList {
                        add(Manifest.permission.ACCESS_FINE_LOCATION)
                        add(Manifest.permission.ACCESS_COARSE_LOCATION)
                        if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
                    }.toTypedArray(),
                )
            },
            onNo = { explaining = false },
        )
    }
    if (refused) {
        Question(
            title = stringResource(R.string.permission_title),
            text = stringResource(R.string.permission_settings_text),
            yes = stringResource(R.string.open_settings),
            no = stringResource(R.string.not_now),
            onYes = {
                refused = false
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
            },
            onNo = { refused = false },
        )
    }
    return { if (RecordingService.hasGpsPermission(context)) onReady() else explaining = true }
}
