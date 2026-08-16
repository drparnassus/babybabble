package com.drparnassus.babybabble.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.drparnassus.babybabble.R
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private const val DEFAULT_CHILD_NAME = "Child 1"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FirstLaunchScreen(
    onContinue: (displayName: String, birthDateEpochDay: Long?) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(DEFAULT_CHILD_NAME) }
    var birthDateEpochDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    val nameValid = name.trim().isNotEmpty()

    Scaffold { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Spacer(Modifier.height(24.dp))
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(
                text = stringResource(R.string.first_launch_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.child_name_label)) },
                singleLine = true,
                isError = !nameValid,
                supportingText = {
                    if (!nameValid) {
                        Text(stringResource(R.string.child_name_required))
                    }
                },
            )
            OutlinedTextField(
                value = birthDateEpochDay?.let { formatBirthDate(it) }.orEmpty(),
                onValueChange = {},
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showDatePicker = true },
                readOnly = true,
                label = { Text(stringResource(R.string.birth_date_label)) },
                placeholder = { Text(stringResource(R.string.birth_date_optional)) },
                trailingIcon = {
                    if (birthDateEpochDay != null) {
                        IconButton(onClick = { birthDateEpochDay = null }) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.birth_date_clear),
                            )
                        }
                    } else {
                        IconButton(onClick = { showDatePicker = true }) {
                            Icon(
                                imageVector = Icons.Outlined.CalendarMonth,
                                contentDescription = stringResource(R.string.birth_date_pick),
                            )
                        }
                    }
                },
            )
            Button(
                onClick = { onContinue(name, birthDateEpochDay) },
                enabled = nameValid,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.first_launch_continue))
            }
        }
    }

    if (showDatePicker) {
        BirthDatePickerDialog(
            initialEpochDay = birthDateEpochDay,
            onDismiss = { showDatePicker = false },
            onConfirm = { epochDay ->
                birthDateEpochDay = epochDay
                showDatePicker = false
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BirthDatePickerDialog(
    initialEpochDay: Long?,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit,
) {
    val initialMillis = initialEpochDay?.let { LocalDate.ofEpochDay(it).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }
    val datePickerState = rememberDatePickerState(
        initialSelectedDateMillis = initialMillis,
        selectableDates = PastOrTodayDates,
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val millis = datePickerState.selectedDateMillis ?: return@TextButton
                    val epochDay = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()
                    onConfirm(epochDay)
                },
                enabled = datePickerState.selectedDateMillis != null,
            ) {
                Text(stringResource(R.string.birth_date_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.birth_date_cancel))
            }
        },
    ) {
        DatePicker(state = datePickerState)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
private object PastOrTodayDates : SelectableDates {
    override fun isSelectableDate(utcTimeMillis: Long): Boolean {
        val today = LocalDate.now(ZoneOffset.UTC)
        val date = Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate()
        return !date.isAfter(today)
    }
}

private fun formatBirthDate(epochDay: Long): String {
    val date = LocalDate.ofEpochDay(epochDay)
    return DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).format(date)
}
