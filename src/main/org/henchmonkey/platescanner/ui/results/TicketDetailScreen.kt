package org.henchmonkey.platescanner.ui.results

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.henchmonkey.platescanner.domain.PlateState
import org.henchmonkey.platescanner.domain.Violation

/** Shows everything the dataset has about one ticket. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TicketDetailScreen(violation: Violation, onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.ticket_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painter = painterResource(R.drawable.results_back),
                            contentDescription = stringResource(R.string.ticket_back),
                        )
                    }
                },
            )
        },
    ) { padding ->
        // Lets the user copy the summons number, for example to look it up elsewhere.
        SelectionContainer(modifier = Modifier.padding(padding)) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(typeName(violation.type), style = MaterialTheme.typography.headlineSmall)
                Details(violation)
                HorizontalDivider()
                Amounts(violation)
                violation.imageUrl?.let { ImageLink(it) }
            }
        }
    }
}

@Composable
private fun Details(violation: Violation) {
    Field(R.string.ticket_summons_number, violation.summonsNumber)
    Field(R.string.ticket_date, violation.formatDate())
    Field(R.string.ticket_time, violation.formatTime())
    Field(R.string.ticket_borough, violation.formatBorough())
    Field(R.string.ticket_precinct, violation.precinct)
    Field(R.string.ticket_agency, violation.issuingAgency)
    Field(R.string.ticket_plate, violation.plate)
    Field(
        R.string.ticket_state,
        violation.state?.let { PlateState.fromCode(it)?.name ?: it },
    )
    Field(R.string.ticket_license_type, violation.licenseType)
    Field(R.string.ticket_status, violation.status)
    Field(R.string.ticket_judgment_date, violation.formatJudgmentDate())
}

/** Always shows every amount, because leaving one out could look like it is $0. */
@Composable
private fun Amounts(violation: Violation) {
    Field(R.string.ticket_fine, dollars(violation.fineAmount))
    Field(R.string.ticket_penalty, dollars(violation.penaltyAmount))
    Field(R.string.ticket_interest, dollars(violation.interestAmount))
    Field(R.string.ticket_reduction, dollars(violation.reductionAmount))
    Field(R.string.ticket_payment, dollars(violation.paymentAmount))
    Field(R.string.ticket_due, dollars(violation.amountDue))
}

/** Shows nothing if there is no value. */
@Composable
private fun Field(nameId: Int, value: String?) {
    if (value == null) return
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(nameId), modifier = Modifier.weight(1f))
        Text(value, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
    }
}

@Composable
private fun ImageLink(url: String) {
    val uriHandler = LocalUriHandler.current
    Button(onClick = { uriHandler.openUri(url) }, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.ticket_image))
    }
    Text(
        stringResource(R.string.ticket_image_note),
        style = MaterialTheme.typography.bodySmall,
    )
}
