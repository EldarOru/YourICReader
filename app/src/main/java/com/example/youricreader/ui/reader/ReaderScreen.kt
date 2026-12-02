package com.example.youricreader.ui.reader

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.dp
import com.example.youricreader.R
import com.example.youricreader.data.ScanRecord
import com.example.youricreader.ui.theme.YourICReaderTheme
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date
import java.util.Locale

@Composable
fun ReaderScreen(
    state: ReaderUiState,
    onEvent: (ReaderEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(modifier = modifier.fillMaxSize()) { insets ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(insets),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = stringResource(R.string.reader_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item { ScanStatusCard(
                    state = state.scanState,
                    onReset = { onEvent(ReaderEvent.ResetClick) },
                    onOpenNfcSettings = { onEvent(ReaderEvent.OpenNfcSettingsClick) },
                ) }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.history_title),
                        modifier = Modifier.weight(1f).semantics { heading() },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    TextButton(
                        onClick = { onEvent(ReaderEvent.ClearHistoryClick) },
                        enabled = state.history.isNotEmpty() && !state.isHistoryLoading &&
                            state.scanState != ScanState.Processing &&
                            state.historyClearState == HistoryClearState.Hidden,
                    ) {
                        Text(stringResource(R.string.clear_history))
                    }
                }
            }
            when {
                state.historyUnavailable -> item {
                    HistoryMessage(stringResource(R.string.history_unavailable))
                    TextButton(onClick = { onEvent(ReaderEvent.RetryHistoryClick) }) {
                        Text(stringResource(R.string.try_again))
                    }
                }
                state.isHistoryLoading -> item { HistoryMessage(stringResource(R.string.history_loading)) }
                state.history.isEmpty() -> item { HistoryMessage(stringResource(R.string.history_empty)) }
            }
            items(state.history, key = { it.id }) { scan -> HistoryRow(scan) }
            if (state.history.isNotEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.history_footnote),
                        modifier = Modifier.padding(top = 4.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
    if (state.historyClearState != HistoryClearState.Hidden) {
        ClearHistoryDialog(
            state = state.historyClearState,
            onDismiss = { onEvent(ReaderEvent.DismissClearHistoryClick) },
            onConfirm = { onEvent(ReaderEvent.ConfirmClearHistoryClick) },
        )
    }
}

@Composable
private fun ClearHistoryDialog(
    state: HistoryClearState,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val isClearing = state == HistoryClearState.Clearing
    AlertDialog(
        onDismissRequest = { if (!isClearing) onDismiss() },
        title = { Text(stringResource(R.string.clear_history_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.clear_history_description))
                if (state == HistoryClearState.Failed) {
                    Text(
                        text = stringResource(R.string.clear_history_failed),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = !isClearing) {
                if (isClearing) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Text(stringResource(R.string.clear_history), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isClearing) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
private fun ScanStatusCard(state: ScanState, onReset: () -> Unit, onOpenNfcSettings: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val background by animateColorAsState(
        targetValue = when (state) {
            is ScanState.Success -> colors.primaryContainer
            is ScanState.Failure -> colors.errorContainer
            else -> colors.surfaceVariant.copy(alpha = 0.55f)
        },
        label = "Status background",
    )
    Surface(
        color = background,
        shape = RoundedCornerShape(32.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 20.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        AnimatedContent(targetState = state, label = "Scan status") { current ->
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(min = 360.dp).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            ) {
                StatusSymbol(current)
                when (current) {
                    ScanState.Default -> {
                        StatusTitle(stringResource(R.string.scan_default_title))
                        StatusDescription(stringResource(R.string.scan_default_description))
                    }
                    ScanState.Processing -> {
                        StatusTitle(stringResource(R.string.scan_processing_title))
                        StatusDescription(stringResource(R.string.scan_processing_description))
                    }
                    is ScanState.Success -> {
                        StatusDescription(stringResource(R.string.scan_success_title))
                        Text(
                            text = formatYen(current.scan.balanceYen),
                            style = MaterialTheme.typography.displayMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.onPrimaryContainer,
                            textAlign = TextAlign.Center,
                        )
                        StatusDescription(
                            text = stringResource(
                                if (current.savedToHistory) {
                                    R.string.scan_success_description
                                } else {
                                    R.string.history_save_failed
                                },
                            ),
                        )
                        TextButton(onClick = onReset) { Text(stringResource(R.string.scan_again)) }
                    }
                    is ScanState.Failure -> {
                        StatusTitle(stringResource(current.reason.titleResource()))
                        StatusDescription(stringResource(current.reason.descriptionResource()))
                        when (current.reason) {
                            FailureReason.NfcDisabled -> Button(onClick = onOpenNfcSettings) {
                                Text(stringResource(R.string.open_nfc_settings))
                            }
                            FailureReason.NfcUnavailable -> Unit
                            else -> TextButton(onClick = onReset) { Text(stringResource(R.string.try_again)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun StatusDescription(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
}

@Composable
private fun StatusSymbol(state: ScanState) {
    val tint = when (state) {
        is ScanState.Failure -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.primary
    }
    Surface(color = tint.copy(alpha = 0.10f), shape = CircleShape) {
        Box(Modifier.size(104.dp), contentAlignment = Alignment.Center) {
            if (state == ScanState.Processing) {
                CircularProgressIndicator(modifier = Modifier.size(56.dp), color = tint)
            } else {
                Canvas(Modifier.size(56.dp)) {
                    val stroke = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                    when (state) {
                        is ScanState.Success -> drawPath(
                            path = Path().apply {
                                moveTo(size.width * 0.18f, size.height * 0.52f)
                                lineTo(size.width * 0.42f, size.height * 0.75f)
                                lineTo(size.width * 0.84f, size.height * 0.26f)
                            }, color = tint, style = stroke,
                        )
                        is ScanState.Failure -> {
                            drawLine(tint, Offset(center.x, size.height * 0.2f),
                                Offset(center.x, size.height * 0.6f), stroke.width, StrokeCap.Round)
                            drawCircle(tint, radius = stroke.width / 2,
                                center = Offset(center.x, size.height * 0.8f))
                        }
                        else -> {
                            drawRoundRect(color = tint,
                                topLeft = Offset(size.width * 0.06f, size.height * 0.2f),
                                size = Size(size.width * 0.88f, size.height * 0.6f),
                                cornerRadius = CornerRadius(6.dp.toPx()), style = stroke)
                            drawLine(tint, Offset(size.width * 0.1f, size.height * 0.4f),
                                Offset(size.width * 0.9f, size.height * 0.4f), stroke.width)
                            drawLine(tint, Offset(size.width * 0.23f, size.height * 0.63f),
                                Offset(size.width * 0.43f, size.height * 0.63f), stroke.width, StrokeCap.Round)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryMessage(text: String) {
    Text(
        text = text,
        modifier = Modifier.padding(vertical = 12.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun HistoryRow(scan: ScanRecord) {
    val dateFormatter = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.MEDIUM) }
    Surface(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        shape = RoundedCornerShape(20.dp)) {
        Row(modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.history_scan), style = MaterialTheme.typography.labelLarge)
                Text(dateFormatter.format(Date(scan.scannedAtMillis)),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(formatYen(scan.balanceYen), style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold)
        }
    }
}

private fun formatYen(amount: Int): String = "¥${NumberFormat.getIntegerInstance(Locale.JAPAN).format(amount)}"

private fun FailureReason.titleResource(): Int = when (this) {
    FailureReason.NfcUnavailable -> R.string.nfc_unavailable_title
    FailureReason.NfcDisabled -> R.string.nfc_disabled_title
    FailureReason.UnsupportedCard -> R.string.unsupported_card_title
    FailureReason.CardRemoved -> R.string.card_removed_title
    FailureReason.ReadFailed -> R.string.read_failed_title
}

private fun FailureReason.descriptionResource(): Int = when (this) {
    FailureReason.NfcUnavailable -> R.string.nfc_unavailable_description
    FailureReason.NfcDisabled -> R.string.nfc_disabled_description
    FailureReason.UnsupportedCard -> R.string.unsupported_card_description
    FailureReason.CardRemoved -> R.string.card_removed_description
    FailureReason.ReadFailed -> R.string.read_failed_description
}

@Preview(showBackground = true, locale = "ru")
@Preview(showBackground = true, locale = "ru", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ReaderPreview(
    @PreviewParameter(ReaderPreviewProvider::class) state: ReaderUiState,
) {
    YourICReaderTheme {
        ReaderScreen(state = state, onEvent = {})
    }
}

internal class ReaderPreviewProvider : PreviewParameterProvider<ReaderUiState> {
    private val scan = ScanRecord("preview", 1_794_557_100_000, 2380)
    override val values: Sequence<ReaderUiState> = sequenceOf(
        ReaderUiState(isHistoryLoading = false),
        ReaderUiState(scanState = ScanState.Processing, isHistoryLoading = false),
        ReaderUiState(scanState = ScanState.Success(scan), history = listOf(scan), isHistoryLoading = false),
        ReaderUiState(scanState = ScanState.Failure(FailureReason.CardRemoved), isHistoryLoading = false),
        ReaderUiState(
            history = listOf(scan),
            isHistoryLoading = false,
            historyClearState = HistoryClearState.Confirming,
        ),
        ReaderUiState(isHistoryLoading = false, historyUnavailable = true),
    )
}
