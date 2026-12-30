// SPDX-FileCopyrightText: 2026 Re.L contributors
// SPDX-License-Identifier: GPL-3.0-or-later
package io.relais.app.ui

import android.content.Context
import android.content.Intent
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.relais.app.AppContainer
import io.relais.app.R
import io.relais.app.container
import io.relais.app.data.ReportEntity
import io.relais.app.data.reliefWebPage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Shared row triage actions across lists (Today, Following, Country, Crisis, Organization,
 * Overview, Search, Topic, Most read): live read/saved sets, 1-tap save toggle with Undo and
 * folder notice, "Add to folder", "Mark as read/unread" and Share.
 */
class ReportRowActions(
    private val container: AppContainer,
    private val context: Context,
    private val scope: CoroutineScope,
    private val snackbar: SnackbarHostState,
    val readIds: Set<Long>,
    val savedIds: Set<Long>,
    private val openFolderSheet: (Long) -> Unit,
) {
    fun isRead(report: ReportEntity): Boolean = report.id in readIds
    fun isSaved(report: ReportEntity): Boolean = report.id in savedIds

    fun toggleSave(report: ReportEntity) {
        if (report.fromRss) return
        val saved = report.id in savedIds
        val undoLabel = context.getString(R.string.action_undo)
        scope.launch {
            if (saved) {
                val removed = container.repository.unsave(report.id)
                container.pdfs.relocate(report.id, keep = false)
                val n = removed.folders.size
                val msg = if (n == 0) {
                    context.getString(R.string.library_remove_saved)
                } else {
                    context.resources.getQuantityString(R.plurals.library_remove_saved_folders, n, n)
                }
                if (snackbar.showSnackbar(msg, undoLabel) == SnackbarResult.ActionPerformed) {
                    container.repository.undoUnsave(removed)
                    container.pdfs.relocate(report.id, keep = true)
                }
            } else {
                container.repository.setSaved(report.id, true)
                container.pdfs.relocate(report.id, keep = true)
                val msg = context.getString(R.string.report_saved_snackbar)
                if (snackbar.showSnackbar(msg, undoLabel) == SnackbarResult.ActionPerformed) {
                    container.repository.setSaved(report.id, false)
                    container.pdfs.relocate(report.id, keep = false)
                }
            }
        }
    }

    fun toggleRead(report: ReportEntity) {
        val next = report.id !in readIds
        scope.launch { container.repository.setRead(report.id, next) }
    }

    fun share(report: ReportEntity) {
        val url = report.reliefWebPage ?: return
        shareReport(context, report.displayTitle, url)
    }

    @Composable
    fun Menu(report: ReportEntity, close: () -> Unit) {
        val saved = isSaved(report)
        val read = isRead(report)
        if (!report.fromRss) {
            DropdownMenuItem(
                text = { Text(stringResource(if (saved) R.string.library_remove_saved else R.string.action_save)) },
                onClick = { close(); toggleSave(report) },
                modifier = Modifier.testTag("menu_save"),
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.folder_add)) },
                onClick = { close(); openFolderSheet(report.id) },
                modifier = Modifier.testTag("add_to_folder"),
            )
        }
        DropdownMenuItem(
            text = { Text(stringResource(if (read) R.string.action_mark_unread else R.string.action_mark_read)) },
            onClick = { close(); toggleRead(report) },
            modifier = Modifier.testTag("menu_read"),
        )
        if (report.reliefWebPage != null) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.report_share)) },
                onClick = { close(); share(report) },
                modifier = Modifier.testTag("menu_share"),
            )
        }
    }
}

/** Shares a report title and its ReliefWeb link through Android's share sheet. */
internal fun shareReport(context: Context, title: String, url: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, title)
        .putExtra(Intent.EXTRA_TEXT, "$title\n$url")
    context.startActivity(Intent.createChooser(send, null))
}

@Composable
fun rememberReportRowActions(snackbar: SnackbarHostState): ReportRowActions {
    val context = LocalContext.current
    val container = context.container
    val scope = rememberCoroutineScope()
    val readIds by remember(container) { container.dao.observeReadIds().map { it.toSet() } }
        .collectAsStateWithLifecycle(emptySet())
    val savedIds by remember(container) { container.dao.observeSaved().map { list -> list.mapTo(HashSet()) { it.reading.reportId } } }
        .collectAsStateWithLifecycle(emptySet())
    var folderSheetFor by rememberSaveable { mutableStateOf<Long?>(null) }

    folderSheetFor?.let { id ->
        AddToFolderSheet(
            id,
            onDismiss = { folderSheetFor = null },
            onMessage = { msg -> scope.launch { snackbar.showSnackbar(msg) } },
        )
    }

    return remember(container, context, scope, snackbar, readIds, savedIds) {
        ReportRowActions(container, context, scope, snackbar, readIds, savedIds) { folderSheetFor = it }
    }
}
