package com.philkes.notallyx.desktop.reminder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.philkes.notallyx.Res
import com.philkes.notallyx.core.preference.Theme
import com.philkes.notallyx.core.ui.theme.NotallyXTheme
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.open_note
import com.philkes.notallyx.reminders
import com.philkes.notallyx.sync_dismiss
import org.jetbrains.compose.resources.stringResource

/**
 * Stateless Compose Material 3 fallback overlay showing due reminder alerts when native OS desktop
 * notifications are unavailable or failed.
 */
@Composable
fun DesktopReminderAlertOverlay(
    alerts: List<DesktopReminderAlert>,
    onOpenAlert: (DesktopReminderAlert) -> Unit,
    onDismissAlert: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (alerts.isEmpty()) return

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.widthIn(min = 280.dp, max = 380.dp).testTag(TAG_OVERLAY),
    ) {
        alerts.take(MAX_VISIBLE_ALERTS).forEach { alert ->
            key(alert.id) {
                DesktopReminderAlertCard(
                    alert = alert,
                    onOpen = { onOpenAlert(alert) },
                    onDismiss = { onDismissAlert(alert.id) },
                )
            }
        }
    }
}

@Composable
private fun DesktopReminderAlertCard(
    alert: DesktopReminderAlert,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val openButtonLabel =
        when (alert.target) {
            is DesktopReminderNavigationTarget.OpenNote -> stringResource(Res.string.open_note)
            DesktopReminderNavigationTarget.OpenRemindersOverview ->
                stringResource(Res.string.reminders)
        }

    ElevatedCard(
        colors =
            CardDefaults.elevatedCardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            ),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 6.dp),
        modifier = modifier.fillMaxWidth().testTag("${TAG_CARD_PREFIX}${alert.id}"),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    imageVector = Icons.Default.Notifications,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = alert.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = onDismiss,
                    modifier =
                        Modifier.size(28.dp)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .testTag("${TAG_CLOSE_PREFIX}${alert.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(Res.string.sync_dismiss),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            if (alert.body.isNotBlank()) {
                Text(
                    text = alert.body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }

            Row(
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier =
                        Modifier.pointerHoverIcon(PointerIcon.Hand)
                            .testTag("${TAG_DISMISS_PREFIX}${alert.id}"),
                ) {
                    Text(text = stringResource(Res.string.sync_dismiss))
                }
                Spacer(Modifier.width(8.dp))
                FilledTonalButton(
                    onClick = onOpen,
                    modifier =
                        Modifier.pointerHoverIcon(PointerIcon.Hand)
                            .testTag("${TAG_OPEN_PREFIX}${alert.id}"),
                ) {
                    Text(text = openButtonLabel)
                }
            }
        }
    }
}

const val MAX_VISIBLE_ALERTS = 5
const val TAG_OVERLAY = "desktop_reminder_alert_overlay"
const val TAG_CARD_PREFIX = "desktop_reminder_alert_card_"
const val TAG_OPEN_PREFIX = "desktop_reminder_alert_open_"
const val TAG_DISMISS_PREFIX = "desktop_reminder_alert_dismiss_"
const val TAG_CLOSE_PREFIX = "desktop_reminder_alert_close_"

@Preview
@Composable
private fun DesktopReminderAlertOverlayLightPreview() {
    NotallyXTheme(theme = Theme.LIGHT) {
        DesktopReminderAlertOverlay(
            alerts = samplePreviewAlerts(),
            onOpenAlert = {},
            onDismissAlert = {},
            modifier = Modifier.padding(16.dp),
        )
    }
}

@Preview
@Composable
private fun DesktopReminderAlertOverlayDarkPreview() {
    NotallyXTheme(theme = Theme.DARK) {
        DesktopReminderAlertOverlay(
            alerts = samplePreviewAlerts(),
            onOpenAlert = {},
            onDismissAlert = {},
            modifier = Modifier.padding(16.dp),
        )
    }
}

private fun samplePreviewAlerts(): List<DesktopReminderAlert> =
    listOf(
        DesktopReminderAlert(
            id = "note:1:reminder:1:1000",
            title = "Dentist Appointment",
            body = "Bring insurance card and arrive 10 minutes early.",
            target = DesktopReminderNavigationTarget.OpenNote(noteId = 1L, noteType = Type.NOTE),
        ),
        DesktopReminderAlert(
            id = "missed-summary:2000",
            title = "Missed Reminders",
            body = "4 missed reminders (Groceries, Weekly Standup, Pay Rent)",
            target = DesktopReminderNavigationTarget.OpenRemindersOverview,
            isMissedCatchUp = true,
        ),
    )
