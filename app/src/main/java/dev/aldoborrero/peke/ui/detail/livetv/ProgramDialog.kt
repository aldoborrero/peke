package dev.aldoborrero.peke.ui.detail.livetv

import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import androidx.tv.material3.surfaceColorAtElevation
import dev.aldoborrero.peke.R
import dev.aldoborrero.peke.data.model.BaseItem
import dev.aldoborrero.peke.ui.components.CircularProgress
import dev.aldoborrero.peke.ui.components.ErrorMessage
import dev.aldoborrero.peke.ui.components.TextButton
import dev.aldoborrero.peke.ui.seasonEpisode
import dev.aldoborrero.peke.ui.tryRequestFocus
import dev.aldoborrero.peke.util.DataLoadingState
import java.time.LocalDateTime
import java.time.ZoneId

@Composable
fun ProgramDialog(
    state: DataLoadingState<BaseItem>,
    onDismissRequest: () -> Unit,
    onWatch: (BaseItem) -> Unit,
) {
    val context = LocalContext.current
    Dialog(
        onDismissRequest = onDismissRequest,
    ) {
        val focusRequester = remember { FocusRequester() }
        Box(
            modifier =
                Modifier
                    .background(
                        MaterialTheme.colorScheme.surfaceColorAtElevation(5.dp),
                        shape = RoundedCornerShape(16.dp),
                    ).focusRequester(focusRequester),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier =
                    Modifier
                        .padding(16.dp),
            ) {
                when (val st = state) {
                    is DataLoadingState.Error -> {
                        ErrorMessage(st)
                    }

                    DataLoadingState.Loading,
                    DataLoadingState.Pending,
                    -> {
                        CircularProgress(
                            Modifier
                                .padding(8.dp)
                                .size(48.dp),
                        )
                    }

                    is DataLoadingState.Success<BaseItem> -> {
                        val item = st.data
                        val now = LocalDateTime.now()
                        val dto = item.data
                        LaunchedEffect(Unit) { focusRequester.tryRequestFocus() }
                        Text(
                            text = item.name ?: "",
                            color = MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.titleLarge,
                        )
                        if (dto.isSeries ?: false) {
                            listOfNotNull(dto.seasonEpisode, dto.episodeTitle)
                                .joinToString(" - ")
                                .ifBlank { null }
                                ?.let {
                                    Text(
                                        text = it,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                }
                        }
                        val time =
                            DateUtils.formatDateRange(
                                context,
                                dto.startDate!!
                                    .atZone(ZoneId.systemDefault())
                                    .toInstant()
                                    .epochSecond * 1000,
                                dto.endDate!!
                                    .atZone(ZoneId.systemDefault())
                                    .toInstant()
                                    .epochSecond * 1000,
                                DateUtils.FORMAT_SHOW_TIME,
                            )
                        Text(
                            text = time,
                            color = MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.titleSmall,
                        )
                        dto.overview?.let { overview ->
                            Text(
                                text = overview,
                                color = MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.bodyMedium,
                                overflow = TextOverflow.Ellipsis,
                                maxLines = 3,
                            )
                        }
                        Column(
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier =
                                Modifier
                                    .padding(top = 8.dp)
                                    .fillMaxWidth(),
                        ) {
                            if (now.isAfter(dto.startDate!!) && now.isBefore(dto.endDate!!)) {
                                TextButton(
                                    onClick = { onWatch.invoke(item) },
                                    modifier = Modifier,
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PlayArrow,
                                            contentDescription = null,
                                        )
                                        Text(
                                            text = stringResource(R.string.watch_live),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
