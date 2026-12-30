package org.henchmonkey.platescanner.ui.results

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.math.BigDecimal
import org.henchmonkey.platescanner.domain.CameraCategory
import org.henchmonkey.platescanner.domain.Violation
import org.henchmonkey.platescanner.domain.ViolationSummary
import org.henchmonkey.platescanner.domain.ViolationSummary.CameraCount
import org.henchmonkey.platescanner.domain.ViolationSummary.TypeCount
import org.henchmonkey.platescanner.ui.accessibility.readTogether

/** The summary, then the number of tickets of each type, then every ticket. */
@Composable
internal fun TicketList(uiState: ResultsUiState.Loaded, onOpenTicket: (Violation) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
    ) {
        item { SummaryCard(uiState) }
        item {
            Text(
                stringResource(R.string.results_note),
                modifier = Modifier.padding(vertical = 12.dp),
                style = MaterialTheme.typography.bodySmall,
            )
        }

        item { Heading(stringResource(R.string.results_types)) }
        items(uiState.summary.types) { TypeRow(it) }

        item { Heading(stringResource(R.string.results_tickets)) }
        items(uiState.violations, key = { it.summonsNumber }) { violation ->
            TicketRow(violation, onClick = { onOpenTicket(violation) })
            HorizontalDivider()
        }
    }
}

@Composable
private fun SummaryCard(uiState: ResultsUiState.Loaded) {
    val summary = uiState.summary
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                pluralStringResource(R.plurals.results_count, summary.count, summary.count),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineSmall,
            )
            AmountDue(summary.amountDue)
            Camera(
                stringResource(R.string.results_speed_cameras),
                summary.cameras.getValue(CameraCategory.SCHOOL_ZONE_SPEED),
            )
            Camera(
                stringResource(R.string.results_red_light_cameras),
                summary.cameras.getValue(CameraCategory.RED_LIGHT),
            )
            Text(
                stringResource(R.string.results_looked_up, uiState.lookedUpAt.format()),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun AmountDue(amountDue: ViolationSummary.AmountDue) {
    Column(modifier = Modifier.readTogether()) {
        Text(
            stringResource(R.string.results_total_due, dollars(amountDue.total)),
            style = MaterialTheme.typography.titleMedium,
        )
        // If the total is not available, that already says it.
        if (amountDue.total != null && amountDue.unknownCount > 0) {
            Text(
                pluralStringResource(
                    R.plurals.results_unknown_amounts,
                    amountDue.unknownCount,
                    amountDue.unknownCount,
                ),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun Camera(name: String, count: CameraCount) {
    Column(modifier = Modifier.readTogether()) {
        Text(name, style = MaterialTheme.typography.labelLarge)
        Text(stringResource(R.string.results_camera_count, count.allTime, count.last12Months))
    }
}

@Composable
private fun Heading(text: String) {
    Text(
        text,
        modifier = Modifier.padding(vertical = 12.dp).semantics { heading() },
        style = MaterialTheme.typography.titleLarge,
    )
}

@Composable
private fun TypeRow(type: TypeCount) {
    Row(
        modifier = Modifier.padding(vertical = 6.dp).readTogether(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(typeName(type.type), modifier = Modifier.weight(1f))
        Text(type.count.toString())
    }
}

@Composable
private fun TicketRow(violation: Violation, onClick: () -> Unit) {
    Row(
        modifier = Modifier.clickable(onClick = onClick).padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(typeName(violation.type))
            Text(
                listOfNotNull(
                    violation.formatDate(),
                    violation.formatTime(),
                    violation.formatBorough(),
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Text(stringResource(R.string.results_ticket_due, dollars(violation.amountDue)))
    }
}

@Composable
internal fun typeName(type: String?) = type ?: stringResource(R.string.results_unknown_type)

@Composable
internal fun dollars(amount: BigDecimal?) =
    amount?.formatDollars() ?: stringResource(R.string.results_not_available)
