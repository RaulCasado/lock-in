package com.raul.lockin.ui.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.raul.lockin.R

@Composable
internal fun WeeklyReviewDialog(
    review: WeeklyReviewUi?,
    weekLabel: String,
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> Unit,
) {
    var achievement by rememberSaveable { mutableStateOf(review?.achievement.orEmpty()) }
    var pattern by rememberSaveable { mutableStateOf(review?.pattern.orEmpty()) }
    var experiment by rememberSaveable { mutableStateOf(review?.experiment.orEmpty()) }
    var error by rememberSaveable { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(R.string.progress_review_dialog_title),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineSmall,
            )
        },
        text = {
            val muted = MaterialTheme.colorScheme.onSurfaceVariant
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).heightIn(max = 520.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    stringResource(R.string.progress_review_dialog_body, weekLabel),
                    style = MaterialTheme.typography.bodyMedium,
                    color = muted,
                )
                ReviewField(achievement, { achievement = it.take(MAX_REVIEW_LENGTH) }, R.string.progress_review_achievement)
                ReviewField(pattern, { pattern = it.take(MAX_REVIEW_LENGTH) }, R.string.progress_review_pattern)
                ReviewField(experiment, { experiment = it.take(MAX_REVIEW_LENGTH) }, R.string.progress_review_experiment)
                if (error) {
                    Text(
                        stringResource(R.string.progress_review_invalid),
                        modifier = Modifier.padding(top = 4.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (achievement.isBlank() || pattern.isBlank() || experiment.isBlank()) {
                        error = true
                    } else {
                        error = false
                        onSave(achievement, pattern, experiment)
                    }
                },
            ) {
                Text(stringResource(R.string.progress_review_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
private fun ReviewField(value: String, onValueChange: (String) -> Unit, labelRes: Int) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(stringResource(labelRes)) },
        minLines = 2,
        modifier = Modifier.fillMaxWidth(),
    )
}

private const val MAX_REVIEW_LENGTH = 300
