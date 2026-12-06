package com.dudumusic.app.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ---- Palette: near-black, soft violet -> pink accent ----
internal val Bg = Color(0xFF08090D)
internal val Panel = Color(0xFF13141B)
internal val Panel2 = Color(0xFF1D1F29)
internal val Line = Color(0x17FFFFFF)
internal val Dim = Color(0xFF9A9DAB)
internal val Accent = Color(0xFFBBA2FF)
internal val AccentA = Color(0xFF8B5CF6)
internal val AccentB = Color(0xFFEC4899)
internal val Red = Color(0xFFFF6B81)
internal val AccentBrush = Brush.linearGradient(listOf(AccentA, AccentB))
internal val NavBrush = Brush.horizontalGradient(listOf(AccentA.copy(alpha = 0.95f), AccentB.copy(alpha = 0.8f)))

/** Soft violet glow in the top-left corner over the black background. */
internal val GlowBrush = Brush.radialGradient(
    listOf(Color(0x3A5B2BC9), Color(0x00000000)), center = Offset(0f, 0f), radius = 1400f
)

@Composable
internal fun DuduTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = darkColorScheme(
        primary = AccentA, onPrimary = Color.White, secondary = AccentB,
        background = Bg, surface = Panel, surfaceVariant = Panel2, outline = Line,
    ),
    content = content,
)

// ---- Generated cover art: each song/playlist gets a stable gradient ----
private val artPairs = listOf(
    0xFF8B5CF6 to 0xFFEC4899, 0xFF3B82F6 to 0xFF06B6D4, 0xFFF97316 to 0xFFE11D48,
    0xFF10B981 to 0xFF0EA5E9, 0xFF6366F1 to 0xFFA855F7, 0xFFF43F5E to 0xFFF59E0B,
    0xFF14B8A6 to 0xFF6366F1, 0xFFD946EF to 0xFF6366F1, 0xFF0EA5E9 to 0xFF8B5CF6,
)

internal fun artBrush(key: String): Brush {
    val (a, b) = artPairs[(key.hashCode() and 0x7fffffff) % artPairs.size]
    return Brush.linearGradient(listOf(Color(a), Color(b)))
}

@Composable
internal fun Art(key: String, size: Dp, corner: Dp = 14.dp, icon: ImageVector = Icons.Filled.MusicNote) {
    Box(Modifier.size(size).clip(RoundedCornerShape(corner)).background(artBrush(key)), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = Color.White.copy(alpha = 0.92f), modifier = Modifier.size(size * 0.46f))
    }
}

// ---- Shared building blocks ----
@Composable
internal fun Field(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier,
                  number: Boolean = false, password: Boolean = false, leading: ImageVector? = null) {
    OutlinedTextField(
        value = value, onValueChange = onChange, singleLine = true, label = { Text(label) },
        textStyle = MaterialTheme.typography.titleLarge, modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        leadingIcon = leading?.let { { Icon(it, null, tint = Dim, modifier = Modifier.size(26.dp)) } },
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = AccentA, unfocusedBorderColor = Color(0xFF2A2D3A),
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
    val shape = RoundedCornerShape(50)
    Row(
        modifier.height(60.dp).clip(shape)
            .then(if (primary) Modifier.background(AccentBrush) else Modifier.background(Panel2).border(1.dp, Line, shape))
            .clickable(onClick = onClick).padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(text, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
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

/** Round icon button; [filled] = gradient circle (main action). */
@Composable
internal fun RoundIcon(icon: ImageVector, size: Dp, filled: Boolean = false, active: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.size(size).clip(CircleShape)
            .then(if (filled) Modifier.background(AccentBrush) else Modifier.background(Color.Transparent))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, null, tint = if (filled) Color.White else if (active) Accent else Color.White,
            modifier = Modifier.size(size * if (filled) 0.5f else 0.58f))
    }
}

/** Big tappable playlist tile with generated art. */
@Composable
internal fun Tile(title: String, sub: String, modifier: Modifier = Modifier, icon: ImageVector = Icons.Filled.MusicNote,
                 onClick: () -> Unit) {
    Box(modifier.height(124.dp).clip(RoundedCornerShape(22.dp)).background(artBrush(title)).clickable(onClick = onClick)) {
        Icon(icon, null, tint = Color.White.copy(alpha = 0.18f),
            modifier = Modifier.size(96.dp).align(Alignment.TopEnd).padding(top = 8.dp, end = 8.dp))
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x66000000)))))
        Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
            Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, lineHeight = 23.sp)
            Text(sub, color = Color.White.copy(alpha = 0.8f), fontSize = 15.sp)
        }
    }
}
