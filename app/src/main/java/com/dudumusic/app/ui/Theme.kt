package com.dudumusic.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal val Bg = Color(0xFF101116)
internal val Panel = Color(0xFF181B22)
internal val Panel2 = Color(0xFF232730)
internal val Line = Color(0x22E8EDF5)
internal val Dim = Color(0xFFADB3BF)
internal val Ink = Color(0xFF211A12)
internal val Accent = Color(0xFFF1D5A7)
internal val AccentA = Color(0xFFD9AE77)
internal val AccentB = Color(0xFFAFBDD3)
internal val Red = Color(0xFFFF8590)
internal val AccentBrush = Brush.linearGradient(listOf(Accent, AccentA))
internal val RailSelection = Color(0xFF302A24)
internal val SceneBrush = Brush.verticalGradient(listOf(Color(0xFF1B202A), Bg, Bg))

@Composable
internal fun DuduTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = darkColorScheme(
        primary = Accent, onPrimary = Ink, primaryContainer = RailSelection, onPrimaryContainer = Accent,
        secondary = AccentB, background = Bg, surface = Panel, surfaceVariant = Panel2,
        onSurface = Color.White, onSurfaceVariant = Dim, outline = Dim, outlineVariant = Line,
        error = Red,
    ),
    content = content,
)

private val artColors = listOf(
    0xFFD7A76C, 0xFF8EA9C8, 0xFFB4919F, 0xFF7AAEA9, 0xFFC39F81, 0xFFA5A0C9,
)

@Composable
internal fun RecordArtwork(key: String, modifier: Modifier = Modifier, thumbnail: Boolean = false) {
    val tone = Color(artColors[(key.hashCode() and Int.MAX_VALUE) % artColors.size])
    Canvas(modifier) {
        val scale = size.minDimension
        if (scale == 0f) return@Canvas
        val spindle = Offset(size.width * 0.66f, size.height * 0.47f)
        val radius = scale * 0.60f
        drawRect(Color(0xFF12151D))
        drawRect(Brush.radialGradient(
            listOf(tone.copy(alpha = 0.62f), tone.copy(alpha = 0.15f), Color.Transparent),
            center = spindle, radius = size.maxDimension * 0.66f,
        ))
        drawCircle(Color(0xFF141820), radius, spindle)
        drawCircle(
            Brush.linearGradient(
                listOf(tone.copy(alpha = 0.60f), Color(0xFF141820), tone.copy(alpha = 0.42f)),
                start = spindle - Offset(radius, radius),
                end = spindle + Offset(radius, radius),
            ),
            radius, spindle,
        )
        val grooveCount = if (thumbnail) 7 else 24
        for (groove in 0..grooveCount) {
            val phase = groove.toFloat() / grooveCount
            drawCircle(
                color = tone.copy(alpha = if (groove % 4 == 0) 0.48f else 0.19f),
                radius = radius * (0.36f + phase * 0.64f),
                center = spindle,
                style = Stroke(maxOf(0.5f, scale * 0.0028f)),
            )
        }
        drawCircle(Color(0xFF151923), scale * 0.195f, spindle)
        drawCircle(tone, scale * 0.184f, spindle)
        drawCircle(Color(0xFF12151D), scale * 0.020f, spindle)
    }
}

@Composable
internal fun Art(key: String, size: Dp, corner: Dp = 14.dp, icon: ImageVector = Icons.Filled.MusicNote) {
    val shape = RoundedCornerShape(corner)
    Box(Modifier.size(size).clip(shape).border(1.dp, Line, shape), contentAlignment = Alignment.Center) {
        RecordArtwork(key, Modifier.matchParentSize(), thumbnail = size < 100.dp)
        if (size < 100.dp) {
            Box(Modifier.size(size * 0.58f).clip(CircleShape).background(Bg.copy(alpha = 0.88f)),
                contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = Accent, modifier = Modifier.size(size * 0.32f))
            }
        }
    }
}

// ---- Shared building blocks ----
@Composable
internal fun Field(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier,
                  number: Boolean = false, password: Boolean = false, leading: ImageVector? = null) {
    OutlinedTextField(
        value = value, onValueChange = onChange, singleLine = true, label = { Text(label) },
        textStyle = MaterialTheme.typography.titleLarge, modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        leadingIcon = leading?.let { { Icon(it, null, tint = Dim, modifier = Modifier.size(26.dp)) } },
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = AccentA, unfocusedBorderColor = Line,
            focusedContainerColor = Panel, unfocusedContainerColor = Panel,
            focusedLabelColor = Accent, unfocusedLabelColor = Dim, cursorColor = Accent,
        ),
        keyboardOptions = KeyboardOptions(keyboardType = when {
            password -> KeyboardType.Password; number -> KeyboardType.Number; else -> KeyboardType.Text
        }),
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None
    )
}

@Composable
internal fun Btn(text: String, modifier: Modifier = Modifier, primary: Boolean = true, icon: ImageVector? = null,
                onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    val foreground = if (primary) Ink else Color.White
    Row(
        modifier.heightIn(min = 60.dp).clip(shape)
            .then(if (primary) Modifier.background(AccentBrush) else Modifier.background(Panel2).border(1.dp, Line, shape))
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(icon, null, tint = foreground, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(text, color = foreground, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Column(modifier.clip(shape).background(Panel).border(BorderStroke(1.dp, Line), shape).padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
}

@Composable
internal fun SectionTitle(text: String, modifier: Modifier = Modifier) =
    Text(text, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = modifier)

@Composable
internal fun RoundIcon(
    icon: ImageVector,
    size: Dp,
    label: String,
    filled: Boolean = false,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        Modifier.size(size).clip(CircleShape)
            .then(when {
                filled -> Modifier.background(AccentBrush)
                active -> Modifier.background(RailSelection).border(1.dp, AccentA.copy(alpha = 0.55f), CircleShape)
                else -> Modifier.background(Panel2).border(1.dp, Line, CircleShape)
            })
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = if (filled) Ink else if (active) Accent else Color.White,
            modifier = Modifier.size(size * 0.47f))
    }
}

@Composable
internal fun Tile(title: String, sub: String, modifier: Modifier = Modifier, icon: ImageVector = Icons.Filled.MusicNote,
                  onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier.heightIn(min = 96.dp).clip(shape).background(Panel).border(1.dp, Line, shape)
            .clickable(role = Role.Button, onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Art(title, 58.dp, corner = 11.dp, icon = icon)
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 22.sp)
            Text(sub, color = Dim, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
