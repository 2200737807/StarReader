package com.starreader.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun Modifier.eInkClickable(onClick: () -> Unit): Modifier = this.clickable(
    interactionSource = remember { MutableInteractionSource() },
    indication = null,
    onClick = onClick,
)

@Composable
fun EInkDivider(thickness: Dp = 1.dp, color: Color = LocalEInkColors.current.line) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(thickness)
            .background(color),
    )
}

@Composable
fun EInkHairline() {
    EInkDivider(1.dp, LocalEInkColors.current.hairline)
}

@Composable
fun EInkTopBar(
    title: String,
    eyebrow: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val c = LocalEInkColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            EInkIconButton(EInkIconType.BACK, onClick = onBack)
            Spacer(Modifier.width(2.dp))
        } else {
            Spacer(Modifier.width(8.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            if (!eyebrow.isNullOrBlank()) {
                Text(eyebrow, color = c.muted, style = EInkType.eyebrow, maxLines = 1)
                Spacer(Modifier.height(2.dp))
            }
            Text(
                title,
                color = c.fg,
                style = EInkType.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, content = actions)
    }
    EInkDivider()
}

@Composable
fun EInkScreen(
    title: String,
    onBack: (() -> Unit)? = null,
    eyebrow: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = LocalEInkColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg),
    ) {
        EInkTopBar(title = title, eyebrow = eyebrow, onBack = onBack, actions = actions)
        Column(modifier = Modifier.fillMaxWidth().weight(1f), content = content)
    }
}

@Composable
fun EInkMainHeader(
    eyebrow: String,
    title: String,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val c = LocalEInkColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 12.dp, top = 16.dp, bottom = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            EInkIcon(EInkIconType.STAR, iconSize = 11.dp, color = c.fg)
            Spacer(Modifier.width(6.dp))
            Text(
                text = eyebrow,
                color = c.muted,
                style = EInkType.eyebrow,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            Row(verticalAlignment = Alignment.CenterVertically, content = actions)
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = title,
            color = c.fg,
            style = EInkType.display,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                color = c.muted,
                style = EInkType.caption,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    EInkDivider()
}

@Composable
fun EInkSectionHeader(
    title: String,
    index: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val c = LocalEInkColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 12.dp, top = 16.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (index != null) {
            Text(index, color = c.muted, style = EInkType.eyebrow)
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = title,
            color = c.fg,
            style = EInkType.section,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        if (trailing != null) trailing()
    }
}

@Composable
fun EInkButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
) {
    val c = LocalEInkColors.current
    Box(
        modifier = modifier
            .border(1.dp, c.line, RoundedCornerShape(0.dp))
            .background(if (filled) c.fg else c.bg)
            .eInkClickable(onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (filled) c.bg else c.fg,
            fontSize = 13.sp,
            fontWeight = if (filled) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
fun EInkIconButton(
    icon: EInkIconType,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    filled: Boolean = false,
    size: Dp = 38.dp,
) {
    val c = LocalEInkColors.current
    val active = selected || filled
    Box(
        modifier = modifier
            .size(size)
            .background(if (active) c.fg else c.bg)
            .then(if (selected) Modifier.border(1.dp, c.line, RoundedCornerShape(0.dp)) else Modifier)
            .eInkClickable(onClick),
        contentAlignment = Alignment.Center,
    ) {
        EInkIcon(type = icon, color = if (active) c.bg else c.fg, iconSize = 18.dp)
    }
}

@Composable
fun EInkMiniButton(
    text: String,
    onClick: () -> Unit,
    selected: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val c = LocalEInkColors.current
    Box(
        modifier = modifier
            .border(1.dp, c.line, RoundedCornerShape(0.dp))
            .background(if (selected) c.fg else c.bg)
            .eInkClickable(onClick)
            .padding(horizontal = 9.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (selected) c.bg else c.fg,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
fun EInkChip(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val c = LocalEInkColors.current
    Box(
        modifier = modifier
            .border(1.dp, if (selected) c.line else c.hairline, RoundedCornerShape(0.dp))
            .background(if (selected) c.fg else c.bg)
            .eInkClickable(onClick)
            .padding(horizontal = 11.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (selected) c.bg else c.fg,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
        )
    }
}

@Composable
fun EInkTag(
    text: String,
    active: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val c = LocalEInkColors.current
    Box(
        modifier = modifier
            .border(1.dp, if (active) c.line else c.hairline, RoundedCornerShape(0.dp))
            .background(if (active) c.fg else c.bg)
            .padding(horizontal = 5.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (active) c.bg else c.muted,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
fun EInkRow(
    title: String,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
) {
    val c = LocalEInkColors.current
    val base = if (onClick != null) Modifier.eInkClickable(onClick) else Modifier
    Row(
        modifier = base
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = c.fg,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    color = c.muted,
                    style = EInkType.caption,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
    EInkHairline()
}

@Composable
fun EInkCheckRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val c = LocalEInkColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .eInkClickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            color = c.fg,
            fontSize = 15.sp,
            modifier = Modifier.weight(1f),
        )
        EInkCheckMark(checked)
    }
    EInkHairline()
}

@Composable
fun EInkCheckMark(checked: Boolean, size: Dp = 20.dp) {
    val c = LocalEInkColors.current
    Box(
        modifier = Modifier
            .size(size)
            .border(1.dp, c.line, RoundedCornerShape(0.dp))
            .background(if (checked) c.fg else c.bg),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) EInkIcon(EInkIconType.CHECK, color = c.bg, iconSize = size * 0.66f, strokeWidth = 2.dp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EInkField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    singleLine: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val c = LocalEInkColors.current
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, color = c.muted, fontSize = 12.sp) },
        singleLine = singleLine,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(0.dp),
        textStyle = TextStyle(fontSize = 14.sp, color = c.fg),
        colors = TextFieldDefaults.colors(
            focusedTextColor = c.fg,
            unfocusedTextColor = c.fg,
            focusedIndicatorColor = c.line,
            unfocusedIndicatorColor = c.line,
            cursorColor = c.fg,
            focusedLabelColor = c.muted,
            unfocusedLabelColor = c.muted,
            focusedContainerColor = c.bg,
            unfocusedContainerColor = c.bg,
        ),
    )
}

@Composable
fun EInkDialog(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = LocalEInkColors.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x99000000))
            .eInkClickable(onDismiss)
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.bg)
                .border(1.dp, c.line, RoundedCornerShape(0.dp))
                .eInkClickable({})
                .padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    color = c.fg,
                    style = EInkType.title,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                EInkIconButton(EInkIconType.CLOSE, onClick = onDismiss, size = 30.dp)
            }
            Spacer(Modifier.height(10.dp))
            EInkDivider()
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
fun EInkLabel(text: String) {
    val c = LocalEInkColors.current
    Text(
        text = text,
        color = c.muted,
        style = EInkType.caption,
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
    )
}

@Composable
fun EInkStat(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val c = LocalEInkColors.current
    Column(
        modifier = modifier
            .border(1.dp, c.hairline, RoundedCornerShape(0.dp))
            .padding(horizontal = 10.dp, vertical = 10.dp),
    ) {
        Text(label, color = c.muted, style = EInkType.eyebrow, maxLines = 1)
        Spacer(Modifier.height(6.dp))
        Text(
            text = value,
            color = c.fg,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun EInkProgress(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 2.dp,
) {
    val c = LocalEInkColors.current
    val value = progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(c.hairline),
    ) {
        if (value > 0f) {
            Box(
                Modifier
                    .fillMaxWidth(value)
                    .height(height)
                    .background(c.fg),
            )
        }
    }
}

@Composable
fun EInkEmpty(
    icon: EInkIconType,
    title: String,
    hint: String? = null,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val c = LocalEInkColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 44.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .border(1.dp, c.hairline, RoundedCornerShape(0.dp)),
            contentAlignment = Alignment.Center,
        ) {
            EInkIcon(icon, color = c.muted, iconSize = 26.dp)
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = title,
            color = c.fg,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        if (!hint.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = hint,
                color = c.muted,
                style = EInkType.caption,
                textAlign = TextAlign.Center,
            )
        }
        if (actionText != null && onAction != null) {
            Spacer(Modifier.height(16.dp))
            EInkButton(text = actionText, onClick = onAction)
        }
    }
}

@Composable
fun EInkCover(
    title: String,
    author: String,
    source: String,
    index: Int,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val c = LocalEInkColors.current
    Box(
        modifier = modifier
            .background(c.bg)
            .border(1.dp, c.line, RoundedCornerShape(0.dp)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(if (compact) 4.dp else 8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                EInkIcon(
                    EInkIconType.STAR,
                    iconSize = if (compact) 6.dp else 8.dp,
                    color = c.fg,
                )
                Spacer(Modifier.width(3.dp))
                Text(
                    text = "SR",
                    color = c.muted,
                    fontSize = if (compact) 6.sp else 7.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = (index + 1).toString().padStart(2, '0'),
                    color = c.muted,
                    fontSize = if (compact) 6.sp else 7.sp,
                )
            }
            Spacer(Modifier.height(4.dp))
            EInkDivider(1.dp, c.hairline)
            Spacer(Modifier.height(if (compact) 4.dp else 8.dp))
            Text(
                text = title,
                color = c.fg,
                fontSize = if (compact) 9.sp else 13.sp,
                lineHeight = if (compact) 11.sp else 17.sp,
                fontWeight = FontWeight.Bold,
                maxLines = if (compact) 3 else 4,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (!compact) {
                Text(
                    text = author.ifBlank { source },
                    color = c.muted,
                    fontSize = 9.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
