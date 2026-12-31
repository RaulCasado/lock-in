package com.raul.lockin.ui.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.raul.lockin.R
import com.raul.lockin.core.designsystem.theme.LockInTheme

/** Honest banner shown when the last sync failed and old data is still visible. */
@Composable
fun ImportErrorCard(lastSyncLabel: String?, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.import_error_title),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
            color = LockInTheme.colors.warning,
        )
        Text(
            text = if (lastSyncLabel != null) {
                stringResource(R.string.import_error_body, lastSyncLabel)
            } else {
                stringResource(R.string.import_error_body_no_date)
            },
            modifier = Modifier.padding(top = 4.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
