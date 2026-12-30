package com.starreader.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.text.font.FontWeight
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
fun EInkDivider(thickness: Dp = 1.dp) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(thickness)
            .background(LocalEInkColors.current.line),
    )
}

@Composable
fun EInkScreen(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = LocalEInkColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.bg),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                Text(
                    text = "<",
                    color = c.fg,
                    fontSize = 22.sp,
                    modifier = Modifier
                        .width(40.dp)
                        .eInkClickable(onBack),
                )
            }
            Text(
                text = title,
                color = c.fg,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Row(verticalAlignment = Alignment.CenterVertically, content = actions)
        }
        EInkDivider()
        Column(modifier = Modifier.fillMaxWidth(), content = content)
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
            .padding(horizontal = 14.dp, vertical = 9.dp),
    ) {
        Text(text = text, color = if (filled) c.bg else c.fg, fontSize = 14.sp)
    }
}

@Composable
fun EInkMiniButton(
    text: String,
    onClick: () -> Unit,
    selected: Boolean = false,
) {
    val c = LocalEInkColors.current
    Box(
        modifier = Modifier
            .border(1.dp, c.line, RoundedCornerShape(0.dp))
            .background(if (selected) c.fg else c.bg)
            .eInkClickable(onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
    ) {
        Text(text = text, color = if (selected) c.bg else c.fg, fontSize = 12.sp)
    }
}

@Composable
fun EInkChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val c = LocalEInkColors.current
    Box(
        modifier = Modifier
            .border(1.dp, c.line, RoundedCornerShape(0.dp))
            .background(if (selected) c.fg else c.bg)
            .eInkClickable(onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Text(text = text, color = if (selected) c.bg else c.fg, fontSize = 13.sp)
    }
}

@Composable
fun EInkRow(
    title: String,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
) {
    val c = LocalEInkColors.current
    val mod = if (onClick != null) Modifier.eInkClickable(onClick) else Modifier
    Row(
        modifier = mod
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = c.fg, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(subtitle, color = c.muted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
    EInkDivider()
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
        Text(title, color = c.fg, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Box(
            modifier = Modifier
                .width(20.dp)
                .height(20.dp)
                .border(1.dp, c.line, RoundedCornerShape(0.dp))
                .background(if (checked) c.fg else c.bg),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) Text("x", color = c.bg, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
    EInkDivider()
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
            .background(Color(0x80000000))
            .eInkClickable(onDismiss)
            .padding(24.dp),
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
            Text(title, color = c.fg, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            EInkDivider()
            Spacer(Modifier.height(8.dp))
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
        fontSize = 12.sp,
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
    )
}
