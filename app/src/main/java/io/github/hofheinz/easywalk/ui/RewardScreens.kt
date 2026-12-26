package io.github.hofheinz.easywalk.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import io.github.hofheinz.easywalk.R
import io.github.hofheinz.easywalk.core.EarnedMedal
import io.github.hofheinz.easywalk.core.Fact
import io.github.hofheinz.easywalk.core.Medal
import io.github.hofheinz.easywalk.core.MedalState
import io.github.hofheinz.easywalk.core.extraLapMinutes
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// ---------- Medals ----------

@Composable
private fun Badge(medal: Medal, earned: Boolean, size: Dp, modifier: Modifier = Modifier) {
    val ring = if (earned) Modifier.background(Yellow, CircleShape).border(size / 28, Ink, CircleShape) else Modifier.background(Color.White, CircleShape).dashedCircle()
    Box(modifier.size(size).then(ring), Alignment.Center) {
        Icon(painterResource(medal.text.icon), null, Modifier.size(size * 0.58f), tint = if (earned) Ink else Empty)
    }
}

@Composable
private fun Stars(level: Int, of: Int, size: Dp) {
    Row(horizontalArrangement = Arrangement.spacedBy(size / 6)) {
        repeat(of) { i ->
            Canvas(Modifier.size(size)) {
                val line = 1.6.dp.toPx()
                val outer = (this.size.minDimension - line) / 2
                val star = Path()
                for (k in 0 until 10) {
                    val r = if (k % 2 == 0) outer else outer * 0.48f
                    val x = center.x + r * sin(k * PI / 5).toFloat()
                    val y = center.y - r * cos(k * PI / 5).toFloat()
                    if (k == 0) star.moveTo(x, y) else star.lineTo(x, y)
                }
                star.close()
                if (i < level) drawPath(star, Yellow)
                drawPath(star, if (i < level) Ink else Empty, style = Stroke(line, join = StrokeJoin.Round))
            }
        }
    }
}

@Composable
private fun ProgressBar(value: Int, of: Int) {
    Box(Modifier.fillMaxWidth().height(18.dp).background(Track, CircleShape).clearAndSetSemantics {}) {
        val share = (value.toFloat() / of).coerceAtMost(1f)
        if (value > 0) Box(Modifier.fillMaxWidth(share).widthIn(min = 18.dp).fillMaxHeight().background(Yellow, CircleShape).border(2.dp, Ink, CircleShape))
    }
}

/** Medals next to each other, with their names. */
@Composable
private fun MedalGrid(medals: List<Pair<Medal, Int>>, badge: Dp, scale: () -> Float = { 1f }, onOpen: ((Medal) -> Unit)? = null) {
    val columns = if (LocalConfiguration.current.screenWidthDp / LocalDensity.current.fontScale >= 340) 3 else 2
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        medals.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((medal, level) in row) {
                    val state = if (level == 0) stringResource(R.string.medal_not_yet) else stringResource(R.string.medal_progress, level, medal.levels.size)
                    val tap = if (onOpen == null) Modifier else Modifier.clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button) { onOpen(medal) }
                    Column(
                        Modifier.weight(1f).then(tap).semantics(mergeDescendants = true) { stateDescription = state }.padding(vertical = 8.dp),
                        Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally,
                    ) {
                        Badge(medal, level > 0, badge, Modifier.graphicsLayer { scaleX = scale(); scaleY = scale() })
                        Stars(level, medal.levels.size, 18.dp)
                        StrongLine(stringResource(medal.text.name), size = 17.sp)
                    }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** The stars that a walk has just earned. The question below should not get too far away. */
@Composable
fun NewMedals(medals: List<EarnedMedal>) {
    val format = rememberFormat()
    val scale = remember { Animatable(0.3f) }
    LaunchedEffect(Unit) { scale.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow)) }
    Card {
        val title = if (medals.all { it.level > 1 }) R.string.medal_new_star else if (medals.size == 1) R.string.medal_new else R.string.medals_new
        Strong(stringResource(title))
        if (medals.size > 2) {
            MedalGrid(medals.map { it.medal to it.level }, 68.dp, { scale.value })
            return@Card
        }
        for (earned in medals) {
            Spacer(Modifier.height(10.dp))
            Row(Modifier.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                Badge(earned.medal, true, 76.dp, Modifier.graphicsLayer { scaleX = scale.value; scaleY = scale.value })
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Strong(stringResource(earned.medal.text.name), size = 22.sp)
                    if (earned.medal.levels.size > 1) Stars(earned.level, earned.medal.levels.size, 22.dp)
                    Text(format.medalTask(earned.medal, earned.level))
                }
            }
        }
    }
}

/** The latest medals and one that is worth aiming for. */
@Composable
fun MedalCard(medals: List<MedalState>, next: MedalState?, onOpen: () -> Unit) {
    val format = rememberFormat()
    val latest = medals.filter { it.level > 0 }.sortedByDescending { it.earned.last().time }.take(4)
    Card {
        Strong(stringResource(R.string.medals_title), size = 24.sp)
        Spacer(Modifier.height(8.dp))
        if (latest.isEmpty()) {
            Text(stringResource(R.string.medals_empty))
        } else {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                latest.forEach {
                    val name = stringResource(it.medal.text.name)
                    Column(Modifier.clearAndSetSemantics { stateDescription = name }, Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
                        Badge(it.medal, true, 64.dp)
                        Stars(it.level, it.medal.levels.size, 16.dp)
                    }
                }
            }
            next?.next?.let { needed ->
                Spacer(Modifier.height(12.dp))
                Strong(stringResource(R.string.medal_next, stringResource(next.medal.text.name)))
                Text(format.medalTask(next.medal, next.level + 1))
                if (next.value > 0) {
                    Spacer(Modifier.height(6.dp))
                    ProgressBar(next.value, needed)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        BigButton(stringResource(R.string.medals_open), onOpen, outlined = true, height = 60.dp, size = 18.sp)
    }
}

@Composable
private fun Page(onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(Ground)) {
        BackButton(onBack)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            Arrangement.spacedBy(14.dp), content = content,
        )
    }
}

@Composable
fun MedalsScreen(medals: List<MedalState>, onOpen: (Medal) -> Unit, onBack: () -> Unit) = Page(onBack) {
    Heading(stringResource(R.string.medals_title), Modifier.padding(horizontal = 8.dp))
    MedalGrid(medals.map { it.medal to it.level }, 84.dp, onOpen = onOpen)
}

/** What a medal is for. [usual] is how many minutes the walker's usual walk takes, if that is known. */
@Composable
fun MedalScreen(state: MedalState, goal: Int, usual: Int?, onBack: () -> Unit) = Page(onBack) {
    val format = rememberFormat()
    val medal = state.medal
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
        Badge(medal, state.level > 0, 140.dp)
        Heading(stringResource(medal.text.name), align = TextAlign.Center)
    }
    medal.levels.forEachIndexed { i, needed ->
        val star = i + 1
        Card {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Stars(if (star <= state.level) star else 0, star, 28.dp)
                Strong(format.medalTask(medal, star))
                val earned = state.earned.find { it.level == star }
                when {
                    earned != null -> Quiet(format.date(earned.time))
                    star == state.level + 1 && state.value > 0 -> {
                        ProgressBar(state.value, needed)
                        Quiet(stringResource(R.string.medal_progress, state.value, needed))
                    }
                }
            }
        }
    }
    val about = when (medal) {
        Medal.KEPT_PROMISE -> stringResource(R.string.medal_about_kept_promise, format.time(goal))
        Medal.EXTRA_LAP ->
            if (usual == null) stringResource(R.string.medal_about_extra_lap_unknown)
            else stringResource(R.string.medal_about_extra_lap, usual, extraLapMinutes(usual))
        Medal.HOLIDAY -> stringResource(R.string.medal_about_holiday)
        Medal.LONG_DISTANCE -> stringResource(R.string.medal_about_long_distance)
        Medal.NEW_START -> stringResource(R.string.medal_about_new_start)
        else -> null
    }
    about?.let { Text(it, Modifier.padding(horizontal = 8.dp)) }
    if (state.next == null && medal.levels.size > 1) Strong(stringResource(R.string.medal_all_stars), Modifier.padding(horizontal = 8.dp))
}

// ---------- Good to know ----------

@Composable
fun FactsCard(collected: Int, onOpen: () -> Unit) = Card {
    Strong(stringResource(R.string.facts_title), size = 24.sp)
    if (collected == 0) {
        Text(stringResource(R.string.facts_empty))
    } else {
        Text(stringResource(R.string.facts_count, collected, Fact.entries.size))
        Spacer(Modifier.height(14.dp))
        BigButton(stringResource(R.string.facts_open), onOpen, outlined = true, height = 60.dp, size = 18.sp)
    }
}

/** Everything that was shown after a walk so far. [facts] has the newest first. */
@Composable
fun FactsScreen(facts: List<Fact>, onOpen: (Fact) -> Unit, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Ground)) {
        BackButton(onBack)
        LazyColumn(
            Modifier.fillMaxSize().navigationBarsPadding(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column(Modifier.padding(horizontal = 8.dp), Arrangement.spacedBy(6.dp)) {
                    Heading(stringResource(R.string.facts_title))
                    Strong(stringResource(R.string.facts_count, facts.size, Fact.entries.size))
                    Quiet(stringResource(if (facts.size == Fact.entries.size) R.string.facts_all else R.string.facts_empty))
                }
            }
            items(facts, key = { it.name }) { fact ->
                Card(onClick = { onOpen(fact) }) {
                    Strong(stringResource(fact.text.title), size = 22.sp)
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(fact.text.text))
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.facts_read_more), color = Green, fontWeight = FontWeight.ExtraBold)
                }
            }
            item { Quiet(stringResource(R.string.fact_note), Modifier.padding(horizontal = 8.dp)) }
        }
    }
}

@Composable
fun FactScreen(fact: Fact, onBack: () -> Unit) = Page(onBack) {
    val context = LocalContext.current
    Heading(stringResource(fact.text.title), Modifier.padding(horizontal = 8.dp), size = 30.sp)
    Card(color = GreenPale) { Text(stringResource(fact.text.text), fontSize = 20.sp, lineHeight = 27.sp, fontWeight = FontWeight.SemiBold) }
    Card {
        Strong(stringResource(R.string.fact_background))
        Spacer(Modifier.height(4.dp))
        Text(stringResource(fact.text.more))
    }
    Card {
        Strong(stringResource(R.string.fact_source))
        Spacer(Modifier.height(4.dp))
        Text(fact.source)
        Spacer(Modifier.height(12.dp))
        BigButton(
            stringResource(R.string.fact_open_source),
            {
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, fact.link.toUri()))
                } catch (_: ActivityNotFoundException) {
                    // Without a browser, the name of the source has to do.
                }
            },
            outlined = true, height = 60.dp, size = 18.sp,
        )
    }
    Quiet(stringResource(R.string.fact_note), Modifier.padding(horizontal = 8.dp))
}
