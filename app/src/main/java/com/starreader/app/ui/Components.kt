package com.starreader.app.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 无涟漪点击：墨水屏不做任何动画与高亮反馈。 */
@Composable
fun Modifier.eInkClickable(onClick: () -> Unit): Modifier = this.clickable(
    interactionSource = remember { MutableInteractionSource() },
    indication = null,
    onClick = onClick,
)

@Composable
fun EInkDivider(thickness: Dp = 1.dp, color: Color = LocalEInkColors.current.hairline) {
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
            .height(56.dp)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            EInkIconButton(EInkIconType.BACK, onClick = onBack, size = 40.dp)
        } else {
            Spacer(Modifier.width(10.dp))
        }
        Text(
            text = title,
            color = c.fg,
            style = EInkType.title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Row(verticalAlignment = Alignment.CenterVertically, content = actions)
        Spacer(Modifier.width(6.dp))
    }
    EInkHairline()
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

/** 主页面头部：一行标题 + 右侧操作，下方可选副标题，底部细分隔线。 */
@Composable
fun EInkMainHeader(
    eyebrow: String = "",
    title: String,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val c = LocalEInkColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 14.dp, top = 18.dp, bottom = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                color = c.fg,
                style = EInkType.display,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Row(verticalAlignment = Alignment.CenterVertically, content = actions)
        }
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
    EInkHairline()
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
            .padding(start = 20.dp, end = 14.dp, top = 22.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title.uppercase(),
            color = c.muted,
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
            .background(if (filled) c.fg else c.bg, RoundedCornerShape(4.dp))
            .border(1.dp, if (filled) c.fg else c.hairline, RoundedCornerShape(4.dp))
            .eInkClickable(onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (filled) c.bg else c.fg,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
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
    size: Dp = 40.dp,
) {
    val c = LocalEInkColors.current
    val active = selected || filled
    Box(
        modifier = modifier
            .size(size)
            .background(if (active) c.fg else c.bg, RoundedCornerShape(4.dp))
            .eInkClickable(onClick),
        contentAlignment = Alignment.Center,
    ) {
        EInkIcon(type = icon, color = if (active) c.bg else c.fg, iconSize = 19.dp, strokeWidth = 1.5.dp)
    }
}

/** 文字型轻按钮：无边框、仅有文字的点击热区，用于头部与工具条。 */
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
            .background(if (selected) c.fg else c.bg, RoundedCornerShape(4.dp))
            .border(1.dp, if (selected) c.fg else c.hairline, RoundedCornerShape(4.dp))
            .eInkClickable(onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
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
    val shape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .background(if (selected) c.fg else c.bg, shape)
            .border(1.dp, if (selected) c.fg else c.hairline, shape)
            .eInkClickable(onClick)
            .padding(horizontal = 13.dp, vertical = 7.dp),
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
    val shape = RoundedCornerShape(3.dp)
    Box(
        modifier = modifier
            .background(if (active) c.fg else c.bg, shape)
            .border(1.dp, if (active) c.fg else c.hairline, shape)
            .padding(horizontal = 5.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (active) c.bg else c.muted,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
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
            .padding(horizontal = 20.dp, vertical = 13.dp),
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
            .padding(horizontal = 20.dp, vertical = 13.dp),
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
            .background(if (checked) c.fg else c.bg, RoundedCornerShape(3.dp))
            .border(1.dp, if (checked) c.fg else c.hairline, RoundedCornerShape(3.dp)),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) EInkIcon(EInkIconType.CHECK, color = c.bg, iconSize = size * 0.66f, strokeWidth = 2.dp)
    }
}

/** 底线式输入框：无外框，聚焦时底线加深。 */
@Composable
fun EInkField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    singleLine: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val c = LocalEInkColors.current
    var focused by remember { mutableStateOf(false) }
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = label,
            color = if (focused) c.fg else c.muted,
            fontSize = 11.sp,
            letterSpacing = 0.3.sp,
        )
        Spacer(Modifier.height(5.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            textStyle = TextStyle(fontSize = 15.sp, color = c.fg, lineHeight = 22.sp),
            cursorBrush = SolidColor(c.fg),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { focused = it.isFocused },
        )
        Spacer(Modifier.height(6.dp))
        EInkDivider(1.dp, if (focused) c.fg else c.hairline)
    }
}

@Composable
fun EInkDialog(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = LocalEInkColors.current
    BackHandler { onDismiss() }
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
                .background(c.bg, RoundedCornerShape(8.dp))
                .border(1.dp, c.hairline, RoundedCornerShape(8.dp))
                .eInkClickable({})
                .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 18.dp),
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
                EInkIconButton(EInkIconType.CLOSE, onClick = onDismiss, size = 32.dp)
            }
            Spacer(Modifier.height(10.dp))
            EInkHairline()
            Spacer(Modifier.height(14.dp))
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
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
    )
}

@Composable
fun EInkStat(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val c = LocalEInkColors.current
    Column(modifier = modifier.padding(horizontal = 0.dp, vertical = 4.dp)) {
        Text(label, color = c.muted, style = EInkType.section, maxLines = 1)
        Spacer(Modifier.height(5.dp))
        Text(
            text = value,
            color = c.fg,
            fontSize = 19.sp,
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
            .padding(horizontal = 28.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        EInkIcon(icon, color = c.muted, iconSize = 30.dp, strokeWidth = 1.2.dp)
        Spacer(Modifier.height(16.dp))
        Text(
            text = title,
            color = c.fg,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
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
            Spacer(Modifier.height(18.dp))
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
            .background(c.bg, RoundedCornerShape(3.dp))
            .border(1.dp, c.hairline, RoundedCornerShape(3.dp)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(if (compact) 5.dp else 9.dp),
        ) {
            Text(
                text = (index + 1).toString().padStart(2, '0'),
                color = c.muted,
                fontSize = if (compact) 6.sp else 7.sp,
                letterSpacing = 0.6.sp,
            )
            Spacer(Modifier.height(3.dp))
            EInkDivider(1.dp, c.hairline)
            Spacer(Modifier.height(if (compact) 5.dp else 9.dp))
            Text(
                text = title,
                color = c.fg,
                fontSize = if (compact) 9.sp else 14.sp,
                lineHeight = if (compact) 12.sp else 19.sp,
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
