package dev.caraalink.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.aditixl7.R
import dev.caraalink.diagnostics.ConnectionDoctor
import dev.caraalink.diagnostics.DiagnosisAction
import dev.caraalink.diagnostics.DiagnosisCheck
import dev.caraalink.diagnostics.DiagnosisCheckId
import dev.caraalink.diagnostics.DiagnosisInputs
import dev.caraalink.diagnostics.DiagnosisStatus

@Composable
fun SelfDiagnosisDialog(
    inputs: DiagnosisInputs,
    onDismiss: () -> Unit,
    onAction: (DiagnosisAction) -> Unit,
) {
    val result = remember(inputs) { ConnectionDoctor.diagnose(inputs) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.diag_title)) },
        text = {
            Column(Modifier.fillMaxWidth()) {
                result.checks.forEach { check ->
                    DiagnosisCheckRow(check)
                }
                if (result.stalled) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.diag_stalled),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.Red,
                    )
                }
            }
        },
        confirmButton = {
            DiagnosisConfirmButton(result.primaryAction, onAction, onDismiss)
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
        },
    )
}

@Composable
private fun DiagnosisCheckRow(check: DiagnosisCheck) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "●",
            color = statusColor(check.status),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = diagnosisCheckLabel(check.id),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = statusText(check.status),
            style = MaterialTheme.typography.bodySmall,
            color = statusColor(check.status),
        )
    }
}

@Composable
private fun DiagnosisConfirmButton(
    action: DiagnosisAction,
    onAction: (DiagnosisAction) -> Unit,
    onDismiss: () -> Unit,
) {
    if (action == DiagnosisAction.NONE || action == DiagnosisAction.WAIT) {
        TextButton(onClick = onDismiss) { Text(stringResource(R.string.diag_ok)) }
        return
    }
    TextButton(onClick = { onAction(action) }) {
        Text(diagnosisActionLabel(action))
    }
}

@Composable
private fun statusColor(status: DiagnosisStatus): Color = when (status) {
    DiagnosisStatus.OK -> MaterialTheme.colorScheme.primary
    DiagnosisStatus.WARN -> MaterialTheme.colorScheme.tertiary
    DiagnosisStatus.FAIL -> MaterialTheme.colorScheme.error
}

@Composable
private fun statusText(status: DiagnosisStatus): String = when (status) {
    DiagnosisStatus.OK -> stringResource(R.string.diag_ok)
    DiagnosisStatus.WARN -> stringResource(R.string.diag_warn)
    DiagnosisStatus.FAIL -> stringResource(R.string.diag_fail)
}

@Composable
private fun diagnosisCheckLabel(id: DiagnosisCheckId): String = when (id) {
    DiagnosisCheckId.AA_PACKAGE -> stringResource(R.string.diag_aa_package)
    DiagnosisCheckId.AA_SERVER -> stringResource(R.string.diag_aa_server)
    DiagnosisCheckId.NETWORK_MODE -> stringResource(R.string.diag_network)
    DiagnosisCheckId.BLUETOOTH -> stringResource(R.string.diag_bluetooth)
    DiagnosisCheckId.WIFI -> stringResource(R.string.diag_wifi)
    DiagnosisCheckId.LINK -> stringResource(R.string.diag_link)
    DiagnosisCheckId.AA_SESSION -> stringResource(R.string.diag_aa_session)
    DiagnosisCheckId.VIDEO -> stringResource(R.string.diag_video)
}

@Composable
private fun diagnosisActionLabel(action: DiagnosisAction): String = when (action) {
    DiagnosisAction.OPEN_AA_SETTINGS -> stringResource(R.string.diag_action_open_aa)
    DiagnosisAction.OPEN_WIFI_SETTINGS -> stringResource(R.string.diag_action_open_wifi)
    DiagnosisAction.OPEN_BLUETOOTH_SETTINGS -> stringResource(R.string.diag_action_open_bt)
    DiagnosisAction.RETRY_CONNECT -> stringResource(R.string.diag_action_retry)
    DiagnosisAction.RESTART_AA_SERVER -> stringResource(R.string.diag_action_restart_aa)
    DiagnosisAction.SEND_LOGS -> stringResource(R.string.diag_action_send_logs)
    DiagnosisAction.WAIT -> stringResource(R.string.diag_action_wait)
    DiagnosisAction.NONE -> stringResource(R.string.diag_ok)
}
