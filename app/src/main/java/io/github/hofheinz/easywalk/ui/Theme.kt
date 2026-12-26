package io.github.hofheinz.easywalk.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.hofheinz.easywalk.R

val Ink = Color(0xFF12211A)
val Muted = Color(0xFF46564D)
val Green = Color(0xFF17623F)
val GreenPale = Color(0xFFCFE3D7)
val DarkGreen = Color(0xFF0E4229)
val Yellow = Color(0xFFFFCC00)
val DarkYellow = Color(0xFFE0AE00)
val Red = Color(0xFFB3261E)
val Blue = Color(0xFF1F5C80)
internal val Track = Color(0xFFE1E9E3)
val Ground = Color(0xFFF1F5F2)
val Line = Color(0xFFD3DCD6)
val Empty = Color(0xFF7C8C83)

@OptIn(ExperimentalTextApi::class)
private fun overpass(weight: FontWeight) = Font(
    R.font.overpass, weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
)

internal val Overpass = FontFamily(
    overpass(FontWeight.Normal), overpass(FontWeight.SemiBold), overpass(FontWeight.Bold), overpass(FontWeight.ExtraBold),
)

private val Body = TextStyle(fontFamily = Overpass, fontSize = 18.sp, lineHeight = 24.sp)

/** Always light: a bright background is easiest to read outdoors. */
@Composable
fun EasyWalkTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Green, onPrimary = Color.White, background = Ground, onBackground = Ink, surface = Color.White, onSurface = Ink,
        ),
        typography = Typography(bodyLarge = Body, bodyMedium = Body, labelLarge = Body, headlineSmall = Body),
    ) {
        CompositionLocalProvider(LocalTextStyle provides Body, LocalContentColor provides Ink, content = content)
    }
}

@Composable
fun rememberFormat(): Format {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    return remember(context, configuration) { Format(context) }
}

@Composable
fun Heading(text: String, modifier: Modifier = Modifier, size: TextUnit = 34.sp, align: TextAlign? = null, color: Color = Ink) =
    Text(text, modifier, color = color, fontSize = size, lineHeight = size * 1.15f, fontWeight = FontWeight.ExtraBold, textAlign = align)

@Composable
fun Strong(text: String, modifier: Modifier = Modifier, size: TextUnit = 20.sp) =
    Text(text, modifier, fontSize = size, lineHeight = size * 1.25f, fontWeight = FontWeight.ExtraBold)

/** One line that gets smaller rather than breaking a long word when the text is set to large. */
@Composable
fun StrongLine(text: String, modifier: Modifier = Modifier, size: TextUnit = 20.sp) = Text(
    text, modifier, fontSize = size, lineHeight = size * 1.25f, fontWeight = FontWeight.ExtraBold, maxLines = 1,
    autoSize = TextAutoSize.StepBased(13.sp, size),
)

@Composable
fun Quiet(text: String, modifier: Modifier = Modifier, align: TextAlign? = null) = Text(text, modifier, color = Muted, textAlign = align)

@Composable
fun BigButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = Green,
    outlined: Boolean = false,
    height: Dp = 80.dp,
    size: TextUnit = 26.sp,
    icon: Int? = null,
) {
    Button(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().heightIn(min = height),
        shape = RoundedCornerShape(24.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (outlined) Color.White else color,
            contentColor = if (outlined) color else Color.White,
        ),
        border = if (outlined) BorderStroke(3.dp, color) else null,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
    ) {
        if (icon != null) {
            Icon(painterResource(icon), null, Modifier.size(30.dp))
            Spacer(Modifier.width(12.dp))
        }
        Text(text, fontSize = size, lineHeight = size * 1.15f, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
    }
}

@Composable
fun Card(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, color: Color = Color.White, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    val inside: @Composable () -> Unit = { Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), content = content) }
    if (onClick == null) Surface(modifier.fillMaxWidth(), shape, color, content = inside)
    else Surface(onClick, modifier.fillMaxWidth(), shape = shape, color = color, content = inside)
}

@Composable
fun Stat(quantity: Quantity, label: String, modifier: Modifier = Modifier, size: TextUnit = 32.sp) {
    Column(modifier.semantics(mergeDescendants = true) {}) {
        Text(
            buildAnnotatedString {
                append(quantity.value)
                withStyle(SpanStyle(fontSize = 0.6.em, fontWeight = FontWeight.Bold)) { append("\u00A0${quantity.unit}") }
            },
            fontSize = size, lineHeight = size * 1.1f, fontWeight = FontWeight.ExtraBold, maxLines = 1,
            autoSize = TextAutoSize.StepBased(16.sp, size),
        )
        Text(label, color = Muted, fontSize = 17.sp, lineHeight = 22.sp, maxLines = 1, autoSize = TextAutoSize.StepBased(12.sp, 17.sp))
    }
}

@Composable
fun Stats(distance: Quantity, duration: Quantity, climb: Quantity, modifier: Modifier = Modifier, size: TextUnit = 32.sp) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Stat(distance, stringResource(R.string.walked), Modifier.weight(1f), size)
        Stat(duration, stringResource(R.string.on_foot), Modifier.weight(1.15f), size)
        Stat(climb, stringResource(R.string.climbed), Modifier.weight(1f), size)
    }
}

fun Modifier.dashedCircle(width: Dp = 2.5.dp) = drawBehind {
    val stroke = width.toPx()
    drawCircle(
        Empty, radius = (size.minDimension - stroke) / 2, center = Offset(size.width / 2, size.height / 2),
        style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(stroke * 2, stroke * 1.6f))),
    )
}

/** The time on foot this week as a bar that fills up. Both numbers are minutes. */
@Composable
fun WeekCard(minutes: Int, goal: Int, modifier: Modifier = Modifier) {
    val format = rememberFormat()
    val reached = minutes >= goal
    Card(modifier) {
        FlowRow(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, Arrangement.SpaceBetween) {
            Strong(stringResource(R.string.this_week), Modifier.padding(end = 12.dp))
            Text(
                when {
                    reached -> stringResource(R.string.goal_reached, format.time(minutes))
                    minutes == 0 -> stringResource(R.string.goal, format.time(goal))
                    else -> stringResource(R.string.time_of_goal, format.time(minutes), format.time(goal))
                },
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.clearAndSetSemantics {}, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Box(Modifier.weight(1f).height(24.dp).background(Track, CircleShape)) {
                val share = (minutes.toFloat() / goal).coerceAtMost(1f)
                if (minutes > 0) Box(Modifier.fillMaxWidth(share).widthIn(min = 24.dp).fillMaxHeight().background(Yellow, CircleShape).border(2.dp, Ink, CircleShape))
            }
            if (reached) {
                Box(Modifier.size(36.dp).background(Yellow, CircleShape).border(2.dp, Ink, CircleShape), Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_check), null, Modifier.size(22.dp), tint = Ink)
                }
            } else {
                Box(Modifier.size(36.dp).dashedCircle())
            }
        }
    }
}

@Composable
fun SquareButton(icon: Int, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick, modifier.size(56.dp).semantics { contentDescription = label },
        shape = RoundedCornerShape(16.dp), color = Color.White, contentColor = Ink, shadowElevation = 3.dp,
    ) {
        Box(contentAlignment = Alignment.Center) { Icon(painterResource(icon), null, Modifier.size(28.dp)) }
    }
}

/** A question with two big, clearly worded answers. */
@Composable
fun Question(
    title: String,
    text: String? = null,
    yes: String,
    no: String,
    onYes: () -> Unit,
    onNo: () -> Unit,
    yesColor: Color = Green,
) {
    AlertDialog(
        onDismissRequest = onNo,
        containerColor = Color.White,
        title = { Heading(title, size = 26.sp) },
        text = text?.let { { Text(it) } },
        confirmButton = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                BigButton(yes, onYes, color = yesColor, height = 72.dp, size = 22.sp)
                BigButton(no, onNo, color = Green, outlined = true, height = 72.dp, size = 22.sp)
            }
        },
    )
}

fun Modifier.thinBorder() = border(1.dp, Line)
