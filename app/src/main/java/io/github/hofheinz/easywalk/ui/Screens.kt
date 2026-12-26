package io.github.hofheinz.easywalk.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import io.github.hofheinz.easywalk.R
import io.github.hofheinz.easywalk.WeeklyGoal
import io.github.hofheinz.easywalk.core.Encouragement
import io.github.hofheinz.easywalk.core.Fact
import io.github.hofheinz.easywalk.core.Feeling
import io.github.hofheinz.easywalk.core.FeelingRecord
import io.github.hofheinz.easywalk.core.Highlight
import io.github.hofheinz.easywalk.core.Hills
import io.github.hofheinz.easywalk.core.LatLon
import io.github.hofheinz.easywalk.core.TrackPoint
import io.github.hofheinz.easywalk.core.MedalState
import io.github.hofheinz.easywalk.core.WalkSummary
import io.github.hofheinz.easywalk.core.Weeks
import io.github.hofheinz.easywalk.core.landmarksAround
import io.github.hofheinz.easywalk.core.nextLandmark
import io.github.hofheinz.easywalk.record.Recording
import kotlin.math.cos
import kotlin.math.max

// ---------- Ready ----------

@Composable
fun HomeScreen(minutesThisWeek: Int, goal: Int, totalClimbM: Int, onStart: () -> Unit, onProgress: () -> Unit) {
    val format = rememberFormat()
    val startSize = (LocalConfiguration.current.screenHeightDp * 0.3f).dp.coerceIn(170.dp, 250.dp)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 16.dp, vertical = 20.dp),
        Arrangement.SpaceBetween, Alignment.CenterHorizontally,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Heading(stringResource(R.string.home_title), align = TextAlign.Center)
            Spacer(Modifier.height(22.dp))
            StartButton(startSize, onStart)
            Spacer(Modifier.height(18.dp))
            Quiet(stringResource(R.string.home_hint), align = TextAlign.Center)
            Spacer(Modifier.height(20.dp))
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            WeekCard(minutesThisWeek, goal)
            Card(onClick = onProgress) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Icon(painterResource(R.drawable.ic_peak), null, Modifier.size(44.dp), tint = Ink)
                    val next = nextLandmark(totalClimbM)
                    if (next == null) {
                        Strong(stringResource(R.string.all_landmarks))
                    } else {
                        Column {
                            Strong(stringResource(R.string.to_landmark, format.metres(next.heightM - totalClimbM)))
                            Quiet(stringResource(R.string.to_landmark_text, format.the(next)))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StartButton(size: Dp, onClick: () -> Unit) {
    val label = stringResource(R.string.start_label)
    Box(Modifier.background(GreenPale, CircleShape).padding(12.dp)) {
        Surface(
            onClick, Modifier.size(size).semantics { contentDescription = label; role = Role.Button },
            shape = CircleShape, color = Green, contentColor = Color.White,
        ) {
            Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
                Icon(painterResource(R.drawable.ic_walk), null, Modifier.size(size * 0.38f))
                Heading(stringResource(R.string.start), size = 46.sp, color = Color.White)
            }
        }
    }
}

// ---------- Walking ----------

@Composable
fun RecordingScreen(
    recording: Recording,
    now: Long,
    gpsOn: Boolean,
    mapMissing: Boolean,
    onSwitchGpsOn: () -> Unit,
    onFinish: () -> Unit,
) {
    LightStatusBarIcons()
    val format = rememberFormat()
    var asking by rememberSaveable { mutableStateOf(false) }
    val track = remember(recording.points) { recording.points.map { it.position } }
    Column(Modifier.fillMaxSize().background(Ground)) {
        Row(
            Modifier.fillMaxWidth().background(Ink).statusBarsPadding().padding(horizontal = 24.dp, vertical = 12.dp),
            Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
        ) {
            Box(Modifier.size(16.dp).background(Yellow, CircleShape))
            Text(stringResource(R.string.recording_title), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            WalkMap(MapContent(listOf(track), marker = track.lastOrNull(), camera = MapCamera.Follow), Modifier.fillMaxSize())
            if (!gpsOn) {
                Notice(stringResource(R.string.no_gps), onSwitchGpsOn)
            } else if (track.isEmpty()) {
                Notice(stringResource(R.string.searching_gps))
            } else if (mapMissing) {
                Notice(stringResource(R.string.no_internet))
            }
        }
        Column(
            Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(16.dp),
            Arrangement.spacedBy(14.dp),
        ) {
            val time = format.longDuration(now - recording.startedAt)
            Text(
                buildAnnotatedString {
                    append(time.value)
                    withStyle(SpanStyle(fontSize = 32.sp)) { append("\u00A0${time.unit}") }
                },
                Modifier.padding(horizontal = 8.dp), fontSize = 68.sp, lineHeight = 70.sp, fontWeight = FontWeight.ExtraBold,
            )
            Row(Modifier.padding(horizontal = 8.dp), Arrangement.spacedBy(16.dp)) {
                Stat(format.distance(recording.distanceM), stringResource(R.string.walked), Modifier.weight(1f), 38.sp)
                Stat(format.climb(recording.climbM), stringResource(R.string.climbed), Modifier.weight(1f), 38.sp)
            }
            Quiet(stringResource(R.string.pocket_hint), Modifier.fillMaxWidth(), TextAlign.Center)
            BigButton(stringResource(R.string.finish), { asking = true }, color = Red, height = 92.dp, size = 32.sp)
        }
    }
    if (asking) {
        Question(
            title = stringResource(R.string.finish_question),
            yes = stringResource(R.string.finish_yes),
            no = stringResource(R.string.finish_no),
            onYes = { asking = false; onFinish() },
            onNo = { asking = false },
            yesColor = Red,
        )
    }
}

/** The clock and battery symbols are dark everywhere else. */
@Composable
private fun LightStatusBarIcons() {
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window) {
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        bars.isAppearanceLightStatusBars = false
        onDispose { bars.isAppearanceLightStatusBars = true }
    }
}

@Composable
private fun Notice(text: String, onClick: (() -> Unit)? = null) = Card(Modifier.padding(16.dp), onClick, Yellow) { Text(text, fontWeight = FontWeight.Bold) }

// ---------- Finished ----------

@Composable
fun FinishedScreen(
    walk: WalkSummary,
    hills: Hills?,
    encouragement: Encouragement,
    minutesThisWeek: Int,
    goal: Int,
    onFeeling: (Feeling) -> Unit,
    onMap: () -> Unit,
    onBeginning: () -> Unit,
    onDone: () -> Unit,
) {
    val format = rememberFormat()
    Column(Modifier.fillMaxSize().background(Ground)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Column(Modifier.fillMaxWidth().background(Yellow).statusBarsPadding()) {
                Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp)) {
                    Heading(format.praise(encouragement.praise), size = 38.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(format.highlight(encouragement.highlight), fontSize = 22.sp, lineHeight = 29.sp, fontWeight = FontWeight.SemiBold)
                }
                // With large text on a small screen, the question below matters more than the picture.
                val height = LocalConfiguration.current.screenHeightDp
                if (height / LocalDensity.current.fontScale >= 600) {
                    val space = Modifier.fillMaxWidth().height((height * 0.16f).dp.coerceIn(96.dp, 160.dp))
                    // Without internet the heights are not known yet.
                    if (hills != null) WalkMountain(hills, space) else Summit(space)
                } else {
                    Spacer(Modifier.height(16.dp))
                }
            }
            Column(Modifier.padding(horizontal = 16.dp, vertical = 16.dp), Arrangement.spacedBy(14.dp)) {
                Stats(
                    format.distance(walk.distanceM), format.duration(walk.durationMs), format.climb(walk.climbM),
                    Modifier.padding(horizontal = 8.dp),
                )
                if (walk.climbM == null && walk.distanceM > 0) {
                    Quiet(stringResource(R.string.heights_missing), Modifier.padding(horizontal = 8.dp))
                }
                if (encouragement.medals.isNotEmpty()) NewMedals(encouragement.medals)
                // After the answer, the reply and the fact should both be visible, also with large text.
                val reply = remember { BringIntoViewRequester() }
                val fact = remember { BringIntoViewRequester() }
                LaunchedEffect(walk.feeling) {
                    if (walk.feeling == null) return@LaunchedEffect
                    withFrameNanos {}
                    reply.bringIntoView()
                    if (encouragement.fact != null && walk.feeling != Feeling.WORSE) fact.bringIntoView()
                }
                FeelingCard(walk.feeling, encouragement, onFeeling, Modifier.bringIntoViewRequester(reply))
                if (encouragement.fact != null && walk.feeling != Feeling.WORSE) {
                    Card(Modifier.bringIntoViewRequester(fact)) {
                        Strong(stringResource(R.string.good_to_know))
                        Text(stringResource(encouragement.fact.text.text))
                        Spacer(Modifier.height(4.dp))
                        Quiet(stringResource(R.string.facts_count, encouragement.collected, Fact.entries.size))
                    }
                }
                WeekCard(minutesThisWeek, goal)
            }
        }
        Column(Modifier.navigationBarsPadding().padding(16.dp), Arrangement.spacedBy(10.dp)) {
            BigButton(stringResource(R.string.see_on_map), onMap, icon = R.drawable.ic_map, size = 24.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (walk.line.isNotEmpty()) {
                    val label = if (walk.addedMs > 0) R.string.change_beginning else R.string.add_beginning
                    BigButton(stringResource(label), onBeginning, Modifier.weight(1.6f), Ink, outlined = true, height = 64.dp, size = 18.sp)
                }
                BigButton(stringResource(R.string.done), onDone, Modifier.weight(1f), Ink, outlined = true, height = 64.dp, size = 20.sp)
            }
        }
    }
}

private val Feeling.icon
    get() = when (this) {
        Feeling.BETTER -> R.drawable.ic_feeling_better
        Feeling.SAME -> R.drawable.ic_feeling_same
        Feeling.WORSE -> R.drawable.ic_feeling_worse
    }

/** One tap, and nobody has to answer. The reply takes the place of the question. */
@Composable
private fun FeelingCard(feeling: Feeling?, encouragement: Encouragement, onFeeling: (Feeling) -> Unit, modifier: Modifier) {
    var changing by rememberSaveable { mutableStateOf(false) }
    Card(modifier) {
        if (feeling == null || changing) {
            Strong(stringResource(R.string.feeling_question))
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (f in Feeling.entries) FeelingButton(f, Modifier.weight(1f)) { changing = false; onFeeling(f) }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(feeling.icon), null, Modifier.size(48.dp))
                Column(Modifier.weight(1f)) {
                    val reply = when (feeling) {
                        Feeling.BETTER -> R.string.reply_better
                        Feeling.SAME -> R.string.reply_same
                        Feeling.WORSE -> if (encouragement.oftenWorse) R.string.reply_often_worse else R.string.reply_worse
                    }
                    if (feeling == Feeling.WORSE) Text(stringResource(reply)) else Strong(stringResource(reply))
                    val record = encouragement.record
                    if (record.encouraging && feeling != Feeling.WORSE) Text(stringResource(R.string.feeling_record, record.better, record.answered))
                    Text(
                        stringResource(R.string.change),
                        Modifier.clickable(role = Role.Button) { changing = true }.padding(top = 8.dp, bottom = 8.dp, end = 24.dp),
                        color = Muted, fontSize = 16.sp, textDecoration = TextDecoration.Underline,
                    )
                }
            }
        }
    }
}

@Composable
private fun FeelingButton(feeling: Feeling, modifier: Modifier, onClick: () -> Unit) {
    val label = when (feeling) {
        Feeling.BETTER -> R.string.feeling_better
        Feeling.SAME -> R.string.feeling_same
        Feeling.WORSE -> R.string.feeling_worse
    }
    Surface(onClick, modifier, shape = RoundedCornerShape(16.dp), color = Ground) {
        Column(Modifier.padding(horizontal = 4.dp, vertical = 10.dp), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
            Image(painterResource(feeling.icon), null, Modifier.size(44.dp))
            Text(
                stringResource(label), fontWeight = FontWeight.Bold, maxLines = 1, autoSize = TextAutoSize.StepBased(11.sp, 17.sp),
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun Summit(modifier: Modifier) = Canvas(modifier) {
    fun shape(vararg p: Float) = Path().apply {
        for (i in p.indices step 2) {
            val x = p[i] / 390 * size.width
            val y = p[i + 1] / 178 * size.height
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
    drawPath(shape(150f, 178f, 296f, 34f, 332f, 70f, 352f, 56f, 390f, 92f, 390f, 178f), DarkYellow)
    drawPath(shape(0f, 178f, 58f, 118f, 92f, 138f, 170f, 44f, 212f, 92f, 236f, 80f, 330f, 178f), Green)
    drawPath(shape(170f, 44f, 212f, 92f, 236f, 80f, 330f, 178f, 190f, 178f, 176f, 110f), DarkGreen)
    val x = 170f / 390 * size.width
    drawLine(Ink, Offset(x, 46f / 178 * size.height), Offset(x, 8f / 178 * size.height), 4.dp.toPx(), StrokeCap.Round)
    drawPath(shape(171f, 8f, 206f, 18f, 171f, 29f), Red)
}

// ---------- One walk ----------

@Composable
fun WalkScreen(
    walk: WalkSummary,
    points: List<TrackPoint>,
    routeNote: Highlight?,
    onBack: () -> Unit,
    onBeginning: () -> Unit,
    onDelete: () -> Unit,
    sharing: Boolean = false,
    onShare: () -> Unit = {},
) {
    val format = rememberFormat()
    var asking by rememberSaveable { mutableStateOf(false) }
    val track = remember(points) { points.map { it.position } }
    val hills = remember(points) { if (points.all { it.height != null }) Hills.of(points) else null }
    var position by remember(points.size) { mutableIntStateOf(hills?.top ?: 0) }
    // How much of the way has been walked again. Null if it is not being walked again.
    var again by remember(points.size) { mutableStateOf<Double?>(null) }
    var playing by remember(points.size) { mutableStateOf(false) }
    LaunchedEffect(playing) {
        if (!playing || hills == null) return@LaunchedEffect
        var last = withFrameMillis { it }
        while (true) {
            val now = withFrameMillis { it }
            // About 30 pictures a second are enough, and older phones can keep up.
            if (now - last < 30) continue
            // After a break, for example in another app, it goes on where it was.
            val done = (again ?: 0.0) + (now - last).coerceAtMost(250).toDouble() / WALK_AGAIN_MS
            last = now
            position = hills.indexAt(done)
            again = done.takeIf { it < 1 }
            if (done >= 1) break
        }
        playing = false
    }
    Column(Modifier.fillMaxSize().background(Ground)) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val content = remember(points) {
                val (added, recorded) = points.partition { it.added }
                MapContent(listOf(recorded.map { it.position }), added = (added + recorded.take(1)).map { it.position })
            }
            val ahead = if (again == null) emptyList() else track.subList(position.coerceAtMost(track.size), track.size)
            WalkMap(content.copy(marker = if (hills != null) track.getOrNull(position) else null, ahead = ahead), Modifier.fillMaxSize())
            BackButton(onBack)
            if (track.size > 1) ShareButton(sharing, onShare, Modifier.align(Alignment.TopEnd))
            // Below the back button, which could not be tapped otherwise.
            if (track.isEmpty()) Box(Modifier.statusBarsPadding().padding(top = 72.dp)) { Notice(stringResource(R.string.track_missing)) }
        }
        Column(
            Modifier.weight(1.05f).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(16.dp),
            Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.padding(horizontal = 8.dp)) {
                Heading(format.title(walk.startedAt), size = 28.sp)
                Quiet(format.day(walk.startedAt))
            }
            Stats(
                format.distance(walk.distanceM), format.duration(walk.durationMs), format.climb(walk.climbM),
                Modifier.padding(horizontal = 8.dp), 30.sp,
            )
            if (hills != null) {
                val at = position.coerceIn(hills.heights.indices)
                HillProfile(
                    hills, at, points[at].time, walk.climbM, playing, conquered = again == null || at >= hills.top,
                    onPlay = {
                        if (!playing && again == null) {
                            again = 0.0
                            position = 0
                        }
                        playing = !playing
                    },
                    onMove = {
                        playing = false
                        again = null
                        position = it
                    },
                )
            } else if (track.isNotEmpty()) {
                Quiet(stringResource(R.string.heights_missing), Modifier.padding(horizontal = 8.dp))
            }
            if (routeNote != null) Card(color = Yellow) { Text(format.highlight(routeNote), fontWeight = FontWeight.Bold) }
            if (track.isNotEmpty()) {
                val label = if (walk.addedMs > 0) R.string.change_beginning else R.string.add_beginning
                BigButton(stringResource(label), onBeginning, color = Ink, outlined = true, height = 60.dp, size = 18.sp)
            }
            BigButton(stringResource(R.string.delete), { asking = true }, color = Red, outlined = true, height = 60.dp, size = 18.sp, icon = R.drawable.ic_trash)
        }
    }
    if (asking) {
        Question(
            title = stringResource(R.string.delete_question),
            yes = stringResource(R.string.delete_yes),
            no = stringResource(R.string.delete_no),
            onYes = { asking = false; onDelete() },
            onNo = { asking = false },
            yesColor = Red,
        )
    }
}

@Composable
internal fun BackButton(onClick: () -> Unit) {
    Surface(
        onClick, Modifier.statusBarsPadding().padding(16.dp), shape = RoundedCornerShape(16.dp),
        color = Color.White, contentColor = Ink, shadowElevation = 3.dp,
    ) {
        Row(Modifier.padding(start = 10.dp, end = 20.dp, top = 14.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_back), null, Modifier.size(28.dp))
            Strong(stringResource(R.string.back))
        }
    }
}

private const val WALK_AGAIN_MS = 15_000

@Composable
private fun ShareButton(sharing: Boolean, onClick: () -> Unit, modifier: Modifier) {
    Surface(
        onClick, modifier.statusBarsPadding().padding(16.dp), enabled = !sharing, shape = RoundedCornerShape(16.dp),
        color = Color.White, contentColor = Ink, shadowElevation = 3.dp,
    ) {
        Row(Modifier.padding(start = 14.dp, end = 18.dp, top = 14.dp, bottom = 14.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            if (sharing) CircularProgressIndicator(Modifier.size(26.dp), Ink, 3.dp) else Icon(painterResource(R.drawable.ic_share), null, Modifier.size(26.dp))
            Strong(stringResource(R.string.share))
        }
    }
}

// ---------- All walks ----------

@Composable
fun WalksScreen(walks: List<WalkSummary>, onOpen: (Long) -> Unit, onAllOnMap: () -> Unit, onSaveMap: () -> Unit) {
    val format = rememberFormat()
    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Heading(stringResource(R.string.tab_walks), Modifier.padding(horizontal = 8.dp)) }
        if (walks.isEmpty()) {
            item { Quiet(stringResource(R.string.no_walks), Modifier.padding(horizontal = 8.dp)) }
        } else {
            item { BigButton(stringResource(R.string.all_on_map), onAllOnMap, height = 64.dp, size = 20.sp, icon = R.drawable.ic_map) }
        }
        item { BigButton(stringResource(R.string.map_for_walks), onSaveMap, outlined = true, height = 60.dp, size = 18.sp, icon = R.drawable.ic_download) }
        walks.groupBy { format.month(it.startedAt) }.forEach { (month, inMonth) ->
            item(key = "$month") {
                Column(Modifier.padding(start = 8.dp, end = 8.dp, top = 10.dp)) {
                    Strong(format.month(month), size = 22.sp)
                    Quiet(stringResource(R.string.month_line, format.walkCount(inMonth.size), format.km(inMonth.sumOf { it.distanceM })))
                }
            }
            items(inMonth, key = { it.id }) { WalkRowCard(it) { onOpen(it.id) } }
        }
    }
}

@Composable
private fun WalkRowCard(walk: WalkSummary, onClick: () -> Unit) {
    val format = rememberFormat()
    Surface(onClick, Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = Color.White) {
        Row(Modifier.padding(12.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Thumbnail(walk.line)
            Column(Modifier.weight(1f)) {
                Text(format.day(walk.startedAt), color = Muted, fontSize = 17.sp, maxLines = 1, autoSize = TextAutoSize.StepBased(12.sp, 17.sp))
                StrongLine(format.title(walk.startedAt))
                val distance = format.distance(walk.distanceM)
                val time = format.duration(walk.durationMs)
                Text("${distance.value} ${distance.unit}   ${time.value} ${time.unit}", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun Thumbnail(line: List<LatLon>) {
    Canvas(Modifier.size(84.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFFDCE9D0)).padding(14.dp)) {
        if (line.size < 2) return@Canvas
        val narrow = cos(Math.toRadians(line[0].lat))
        val west = line.minOf { it.lon }
        val north = line.maxOf { it.lat }
        val w = (line.maxOf { it.lon } - west) * narrow
        val h = north - line.minOf { it.lat }
        val scale = size.width / max(max(w, h), 1e-9)
        val shift = Offset(((size.width - w * scale) / 2).toFloat(), ((size.height - h * scale) / 2).toFloat())
        val path = Path().apply {
            line.forEachIndexed { i, p ->
                val x = ((p.lon - west) * narrow * scale).toFloat() + shift.x
                val y = ((north - p.lat) * scale).toFloat() + shift.y
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
        }
        drawPath(path, Ink, style = Stroke(7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(path, Yellow, style = Stroke(3.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun AllOnMapScreen(walks: List<WalkSummary>, onBack: () -> Unit) {
    val tracks = remember(walks) { walks.map { it.line } }
    Box(Modifier.fillMaxSize().navigationBarsPadding()) {
        WalkMap(MapContent(tracks), Modifier.fillMaxSize())
        BackButton(onBack)
    }
}

// ---------- Progress ----------

@Composable
fun ProgressScreen(
    totalClimbM: Int,
    weeks: List<Int>,
    regular: Weeks?,
    record: FeelingRecord,
    goal: Int,
    medals: List<MedalState>,
    nextMedal: MedalState?,
    factsCollected: Int,
    onGoal: (Int) -> Unit,
    onMedals: () -> Unit,
    onFacts: () -> Unit,
) {
    val format = rememberFormat()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(16.dp),
        Arrangement.spacedBy(14.dp),
    ) {
        Heading(stringResource(R.string.progress_title), Modifier.padding(horizontal = 8.dp))
        Card {
            Strong(stringResource(R.string.climbed_total, format.metres(totalClimbM)), size = 24.sp)
            Spacer(Modifier.height(6.dp))
            LandmarkChart(totalClimbM, landmarksAround(totalClimbM))
            Spacer(Modifier.height(4.dp))
            val next = nextLandmark(totalClimbM)
            Text(
                if (next == null) stringResource(R.string.all_landmarks)
                else stringResource(R.string.next_landmark, format.the(next), format.metres(next.heightM - totalClimbM)),
                fontWeight = FontWeight.Bold,
            )
        }
        MedalCard(medals, nextMedal, onMedals)
        Card {
            Strong(stringResource(R.string.hours_each_week))
            regular?.let { Text(format.weeks(it)) }
            Spacer(Modifier.height(10.dp))
            WeekBars(weeks, goal)
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                SquareButton(R.drawable.ic_minus, stringResource(R.string.goal_less), { onGoal(goal - WeeklyGoal.STEP) })
                Strong(stringResource(R.string.goal, format.time(goal)))
                SquareButton(R.drawable.ic_plus, stringResource(R.string.goal_more), { onGoal(goal + WeeklyGoal.STEP) })
            }
        }
        FactsCard(factsCollected, onFacts)
        if (record.encouraging) {
            Card {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Image(painterResource(Feeling.BETTER.icon), null, Modifier.size(48.dp))
                    Strong(stringResource(R.string.feeling_record, record.better, record.answered))
                }
            }
        }
        Text(stringResource(R.string.credits), Modifier.padding(horizontal = 8.dp), color = Muted, fontSize = 13.sp, lineHeight = 18.sp)
    }
}

// ---------- Bottom bar ----------

enum class Tab(val route: String, val icon: Int, val label: Int) {
    WALK("home", R.drawable.ic_walk, R.string.tab_walk),
    WALKS("walks", R.drawable.ic_map, R.string.tab_walks),
    PROGRESS("progress", R.drawable.ic_peak, R.string.tab_progress),
}

@Composable
fun BottomBar(current: Tab, onSelect: (Tab) -> Unit) {
    Surface(color = Color.White) {
        Row(
            Modifier.fillMaxWidth().thinBorder().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp),
            Arrangement.spacedBy(8.dp),
        ) {
            Tab.entries.forEach { tab ->
                val selected = tab == current
                Surface(
                    selected = selected, onClick = { onSelect(tab) }, modifier = Modifier.weight(1f).semantics { role = Role.Tab },
                    shape = RoundedCornerShape(16.dp), color = if (selected) Yellow else Color.Transparent,
                    contentColor = if (selected) Ink else Muted,
                ) {
                    Column(Modifier.padding(vertical = 10.dp), Arrangement.spacedBy(2.dp), Alignment.CenterHorizontally) {
                        Icon(painterResource(tab.icon), null, Modifier.size(28.dp))
                        Text(
                            stringResource(tab.label), fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                            autoSize = TextAutoSize.StepBased(11.sp, 16.sp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TabScaffold(current: Tab, onSelect: (Tab) -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(Ground)) {
        Column(Modifier.weight(1f), content = content)
        BottomBar(current, onSelect)
    }
}
