package com.lumen.ui.components

import dev.cluvex.zedsecure.ui.glass.sheetOpaque
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * App-styled replacement for the stock Material AlertDialog: rounded card,
 * app surface colors and Lumen accent buttons.
 */
@Composable
fun LumenDialog(
    title: String,
    onDismissRequest: () -> Unit,
    message: String? = null,
    busy: Boolean = false,
    confirmText: String? = null,
    onConfirm: (() -> Unit)? = null,
    dismissText: String? = null,
    onDismiss: (() -> Unit)? = null,
    destructive: Boolean = false,
    content: (@Composable () -> Unit)? = null
) {
    if (dev.cluvex.zedsecure.ui.glass.Glass.active) {
        GlassAlert(title, onDismissRequest, message, busy, confirmText, onConfirm, dismissText, onDismiss, destructive, content)
        return
    }
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            dismissOnBackPress = !busy,
            dismissOnClickOutside = !busy,
            usePlatformDefaultWidth = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .clip(RoundedCornerShape(28.dp)),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(28.dp),
            tonalElevation = 0.dp
        ) {
            Column(Modifier.padding(horizontal = 22.dp, vertical = 20.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                if (busy) {
                    Spacer(Modifier.height(18.dp))
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(34.dp),
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 3.dp
                        )
                    }
                } else {
                    if (!message.isNullOrBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (content != null) {
                        Spacer(Modifier.height(14.dp))
                        content()
                    }
                }

                if (!busy && (confirmText != null || dismissText != null)) {
                    Spacer(Modifier.height(20.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (dismissText != null) {
                            DialogButton(
                                label = dismissText,
                                filled = false,
                                modifier = Modifier.weight(1f),
                                onClick = { (onDismiss ?: onDismissRequest)() }
                            )
                        }
                        if (confirmText != null) {
                            DialogButton(
                                label = confirmText,
                                filled = true,
                                destructive = destructive,
                                modifier = Modifier.weight(1f),
                                onClick = { (onConfirm ?: onDismissRequest)() }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DialogButton(label: String, filled: Boolean, modifier: Modifier = Modifier,
    destructive: Boolean = false, onClick: () -> Unit) {
    ExpressiveAction(label, onClick, modifier,
        container = if (filled) {
            if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
        } else MaterialTheme.colorScheme.surfaceContainer,
        content = if (filled) {
            if (destructive) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary
        } else MaterialTheme.colorScheme.onSurface)
}

/** Liquid Glass: an iOS-style alert on ZedSecure's glass sheet colours, buttons split by hairlines. */
@Composable
private fun GlassAlert(
    title: String, onDismissRequest: () -> Unit, message: String?, busy: Boolean,
    confirmText: String?, onConfirm: (() -> Unit)?, dismissText: String?, onDismiss: (() -> Unit)?,
    destructive: Boolean, content: (@Composable () -> Unit)?,
) {
    val c = dev.cluvex.zedsecure.ui.glass.Glass.colors
    val type = dev.cluvex.zedsecure.ui.glass.GlassType
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(dismissOnBackPress = !busy, dismissOnClickOutside = !busy, usePlatformDefaultWidth = false)
    ) {
        Column(
            Modifier
                .fillMaxWidth(0.82f)
                .clip(RoundedCornerShape(26.dp))
                .background(c.sheetOpaque)
                .border(0.5.dp, c.separator, RoundedCornerShape(26.dp))
        ) {
            Column(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(title, style = type.headline(), color = c.label, textAlign = TextAlign.Center)
                if (busy) {
                    Spacer(Modifier.height(16.dp))
                    dev.cluvex.zedsecure.ui.glass.GlassSpinner(c.label2, Modifier.size(24.dp))
                } else {
                    if (!message.isNullOrBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(message, style = type.footnote(), color = c.label2, textAlign = TextAlign.Center)
                    }
                    if (content != null) {
                        Spacer(Modifier.height(12.dp))
                        Box(Modifier.fillMaxWidth()) { content() }
                    }
                }
            }
            if (!busy && (confirmText != null || dismissText != null)) {
                Box(Modifier.fillMaxWidth().height(0.5.dp).background(c.separator))
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                    if (dismissText != null) {
                        GlassAlertButton(dismissText, c.tint, bold = false, modifier = Modifier.weight(1f)) {
                            (onDismiss ?: onDismissRequest)()
                        }
                    }
                    if (dismissText != null && confirmText != null) {
                        Box(Modifier.width(0.5.dp).fillMaxHeight().background(c.separator))
                    }
                    if (confirmText != null) {
                        GlassAlertButton(confirmText, if (destructive) c.red else c.tint, bold = true, modifier = Modifier.weight(1f)) {
                            (onConfirm ?: onDismissRequest)()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassAlertButton(label: String, color: androidx.compose.ui.graphics.Color, bold: Boolean,
    modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .heightIn(min = 48.dp)
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, style = dev.cluvex.zedsecure.ui.glass.GlassType.body()
            .copy(fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal),
            color = color, maxLines = 1, textAlign = TextAlign.Center)
    }
}
