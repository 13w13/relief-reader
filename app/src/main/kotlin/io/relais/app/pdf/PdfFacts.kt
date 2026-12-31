// SPDX-FileCopyrightText: 2026 Re.L contributors
// SPDX-License-Identifier: GPL-3.0-or-later
package io.relais.app.pdf

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.relais.api.Display
import io.relais.app.R
import io.relais.app.RelaisApp
import io.relais.app.data.FileLite
import io.relais.app.data.ReportEntity
import io.relais.app.ui.LocalPdfsOnPhone
import kotlinx.coroutines.flow.MutableStateFlow

/** What the app says of a report's PDF before it is opened: its pages and its weight. */
internal object PdfFacts {
    /** The pages to show: the API's count, else the one read from the file on the phone; null when unknown. */
    fun pages(pdf: FileLite, onPhone: Map<String, Int>): Long? = (pdf.pages ?: onPhone[pdf.url]?.toLong())?.takeIf { it > 0 }

    /** "PDF · 12 pages · 2.3 MB" (and "On this phone" when kept), with what is known; null when nothing is. */
    fun line(pages: String?, size: String?, onPhoneLabel: String? = null): String? {
        val parts = listOfNotNull(pages, size, onPhoneLabel)
        return if (parts.isEmpty()) null else (listOf("PDF") + parts).joinToString(" · ")
    }
}

private val NONE = MutableStateFlow<Map<String, Int>>(emptyMap())

/**
 * "PDF · 12 pages · 2.3 MB" for [report], or null without a PDF or when neither is known. The
 * pages are the API's (`file.pagecount`), or those of the file already on the phone; the size
 * is the API's (`file.filesize`). For list rows (PdfFactsLine) and the report's file line.
 */
@Composable
internal fun pdfFactsText(report: ReportEntity, showOnPhone: Boolean = false): String? {
    val pdf = report.pdf ?: return null
    // Screenshot tests run without RelaisApp: the API's values only.
    val counts = (LocalContext.current.applicationContext as? RelaisApp)?.container?.pdfText?.pageCounts ?: NONE
    val onPhone by counts.collectAsStateWithLifecycle()
    val pages = PdfFacts.pages(pdf, onPhone)
    val pagesText = pages?.let { pluralStringResource(R.plurals.pdf_facts_pages, it.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), it) }
    val kept = showOnPhone && report.files.any { it.url in LocalPdfsOnPhone.current }
    val onPhoneLabel = if (kept) stringResource(R.string.row_on_phone) else null
    return PdfFacts.line(pagesText, Display.size(pdf.size), onPhoneLabel)
}

/** The PDF line of a list row, in ink 2 under the country; nothing when [pdfFactsText] is null. */
@Composable
internal fun PdfFactsLine(report: ReportEntity, modifier: Modifier = Modifier, showOnPhone: Boolean = false) {
    val line = pdfFactsText(report, showOnPhone = showOnPhone) ?: return
    val kept = showOnPhone && report.files.any { it.url in LocalPdfsOnPhone.current }
    val cs = MaterialTheme.colorScheme
    if (kept) {
        Row(
            modifier = modifier.testTag("pdf_facts_${report.id}"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(Icons.Rounded.DownloadDone, contentDescription = null, tint = cs.onSurfaceVariant, modifier = Modifier.size(13.dp))
            Text(line, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        }
    } else {
        Text(
            line,
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
            modifier = modifier.testTag("pdf_facts_${report.id}"),
        )
    }
}
