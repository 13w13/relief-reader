// SPDX-FileCopyrightText: 2026 Re.L contributors
// SPDX-License-Identifier: GPL-3.0-or-later
package io.relais.app.ui

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.font.FontFamily
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.relais.app.data.ColorPalette
import io.relais.app.data.FileLite
import io.relais.app.data.HighlightEntity
import io.relais.app.data.Preload
import io.relais.app.data.Ref
import io.relais.app.data.ReportEntity
import io.relais.app.data.SourceLite
import io.relais.app.pdf.BlockKind
import io.relais.app.pdf.PdfContentsSheetContent
import io.relais.app.pdf.PdfFacts
import io.relais.app.pdf.PdfHeading
import io.relais.app.pdf.PdfHighlightsSheetContent
import io.relais.app.pdf.PdfMode
import io.relais.app.pdf.PdfTextBottomBar
import io.relais.app.pdf.PdfTextPage
import io.relais.app.pdf.PdfTopBar
import io.relais.app.pdf.TextBlock
import io.relais.app.pdf.pdfHeadings
import io.relais.app.pdf.remainingReadingMinutes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Option A UX polish: offline vs read rows, direct bookmark, Following subject filter & batch PDFs, pile list jump, PDF reader controls. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class UxPolishTest {
    @get:Rule
    val compose = createComposeRule()

    private fun report(
        id: Long,
        title: String = "Noravia: Situation Report No. $id",
        countryId: Long? = 10L,
        countryName: String? = "Noravia",
        disasters: List<Ref> = emptyList(),
        sources: List<SourceLite> = listOf(SourceLite(100L, "NCO", "Noravia Coordination Office")),
        pdfUrl: String? = "https://reliefweb.int/attachments/test-$id.pdf",
        pdfSize: Long? = 1_200_000L,
        pdfPages: Long? = 4L,
        bodyHtml: String? = null,
        fromRss: Boolean = false,
    ) = ReportEntity(
        id = id,
        title = title,
        headlineTitle = null,
        headlineSummary = "Floods displaced families across two districts.",
        imageUrl = null,
        imageCaption = null,
        imageCopyright = null,
        urlAlias = "https://reliefweb.int/report/noravia/test-$id",
        origin = null,
        dateCreated = 1_794_614_400_000L - id * 1_000L,
        dateOriginal = null,
        primaryCountryId = countryId,
        primaryCountryName = countryName,
        countries = countryName?.let { listOf(Ref(countryId ?: 0L, it)) }.orEmpty(),
        sources = sources,
        formatId = 10L,
        formatName = "Situation Report",
        themes = emptyList(),
        languages = listOf("English"),
        files = pdfUrl?.let { listOf(FileLite(url = it, size = pdfSize, pages = pdfPages, mimetype = "application/pdf")) }.orEmpty(),
        bodyHtml = bodyHtml,
        isHeadline = true,
        fromRss = fromRss,
        fetchedAt = 1_794_614_400_000L,
        disasters = disasters,
    )

    @Test
    fun pdfFactsLineIncludesOnThisPhoneWhenRequested() {
        assertEquals("PDF · 4 pages · 1.2 MB · On this phone", PdfFacts.line("4 pages", "1.2 MB", "On this phone"))
        assertEquals("PDF · On this phone", PdfFacts.line(null, null, "On this phone"))
        assertNull(PdfFacts.line(null, null, null))
    }

    @Test
    fun documentRowDistinguishesOfflineUnavailableFromReadAndShowsOnPhone() {
        val pdfOnPhoneUrl = "https://reliefweb.int/attachments/on-phone.pdf"
        val unreadable = report(1, pdfUrl = "https://reliefweb.int/attachments/missing.pdf", bodyHtml = null)
        val readableOffline = report(2, pdfUrl = pdfOnPhoneUrl, bodyHtml = null)
        val readOnline = report(3, pdfUrl = null, bodyHtml = "<p>Text</p>")

        compose.setContent {
            RelaisTheme(darkTheme = false) {
                Column {
                    CompositionLocalProvider(
                        LocalOffline provides true,
                        LocalPdfsOnPhone provides setOf(pdfOnPhoneUrl),
                    ) {
                        DocumentRow(unreadable, onClick = {})
                        DocumentRow(readableOffline, onClick = {})
                    }
                    CompositionLocalProvider(
                        LocalOffline provides false,
                        LocalPdfsOnPhone provides setOf(pdfOnPhoneUrl),
                    ) {
                        DocumentRow(readOnline, onClick = {}, isRead = true)
                    }
                }
            }
        }
        compose.onNodeWithTag("offline_unavailable_1", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Needs a connection", useUnmergedTree = true).assertIsDisplayed()
        assertEquals(
            "Needs a connection",
            compose.onNodeWithTag("doc_1").fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription),
        )
        compose.onNodeWithTag("offline_unavailable_2", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("PDF · 4 pages · 1.2 MB · On this phone", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("offline_unavailable_3", useUnmergedTree = true).assertDoesNotExist()
        assertEquals(
            "Read",
            compose.onNodeWithTag("doc_3").fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription),
        )
    }

    @Test
    fun documentRowDirectBookmarkTogglesAndSkipsRssReports() {
        val regular = report(10, fromRss = false)
        val rss = report(11, fromRss = true)
        var saved by mutableStateOf(false)

        compose.setContent {
            RelaisTheme(darkTheme = false) {
                Column {
                    DocumentRow(regular, onClick = {}, isSaved = saved, onToggleSave = { saved = !saved })
                    DocumentRow(rss, onClick = {}, isSaved = false, onToggleSave = {})
                }
            }
        }
        compose.onNodeWithTag("save_row_10").assertIsDisplayed()
        compose.onNodeWithContentDescription("Save").assertIsDisplayed()
        compose.onNodeWithTag("save_row_10").performClick()
        assertTrue(saved)
        compose.onNodeWithContentDescription("Saved").assertIsDisplayed()
        compose.onNodeWithTag("save_row_11").assertDoesNotExist()
    }

    @Test
    fun followingSubjectFilterMatchesCountriesCrisesOrganizationsAndTopics() {
        val rCountry = report(1, countryId = 10L)
        val rCrisis = report(2, countryId = 20L, disasters = listOf(Ref(500L, "Floods")))
        val rSource = report(3, countryId = 30L, sources = listOf(SourceLite(900L, "ACAPS", "ACAPS")))
        val rTopic = report(4, countryId = 40L)
        val reportTopics = mapOf(4L to setOf(77L))

        assertTrue(FollowingSubjectFilter().matches(rCountry, reportTopics))

        val filter = FollowingSubjectFilter(countryIds = setOf(10L), sourceIds = setOf(900L), topicIds = setOf(77L))
        assertEquals(3, filter.count)
        assertTrue(filter.matches(rCountry, reportTopics))
        assertFalse(filter.matches(rCrisis, reportTopics))
        assertTrue(filter.matches(rSource, reportTopics))
        assertTrue(filter.matches(rTopic, reportTopics))

        val crisisOnly = FollowingSubjectFilter(disasterIds = setOf(500L))
        assertTrue(crisisOnly.matches(rCrisis, reportTopics))
        assertFalse(crisisOnly.matches(rCountry, reportTopics))
    }

    @Test
    fun pendingOfflinePdfsFiltersKeptUntrustedOversizedAndDuplicates() {
        val keptUrl = "https://reliefweb.int/attachments/kept.pdf"
        val dupUrl = "https://reliefweb.int/attachments/dup.pdf"
        val reports = listOf(
            report(1, pdfUrl = keptUrl),
            report(2, pdfUrl = "https://untrusted.example/file.pdf"),
            report(3, pdfUrl = "https://reliefweb.int/attachments/huge.pdf", pdfSize = Preload.MAX_FILE_BYTES + 1),
            report(4, pdfUrl = null),
            report(5, pdfUrl = dupUrl, pdfSize = 500_000L),
            report(6, pdfUrl = dupUrl, pdfSize = 500_000L),
            report(7, pdfUrl = "https://reliefweb.int/attachments/ok2.pdf", pdfSize = 800_000L),
        )
        val pending = pendingOfflinePdfs(reports, pdfsOnPhone = setOf(keptUrl), limit = 10)
        assertEquals(listOf(5L, 7L), pending.map { it.reportId })
        assertEquals(1, pendingOfflinePdfs(reports, pdfsOnPhone = setOf(keptUrl), limit = 1).size)
    }

    @Test
    fun followedLineShowsNewCountsAndOpensTargetPage() {
        var opened: String? = null
        compose.setContent {
            RelaisTheme(darkTheme = false) {
                FollowedLine(
                    listOf(
                        FollowedName("Noravia", "following_name_country_10", newCount = 3) { opened = "Noravia" },
                        FollowedName("Kestrova", "following_name_country_20", newCount = 0) { opened = "Kestrova" },
                    ),
                    onManage = {},
                )
            }
        }
        compose.onNodeWithText("Noravia 3").assertIsDisplayed().performClick()
        assertEquals("Noravia", opened)
        compose.onNodeWithText("Kestrova").assertIsDisplayed()
    }

    @Test
    fun headlinePileListButtonJumpsDirectlyToEndOverview() {
        val headlines = listOf(report(1), report(2), report(3))
        compose.setContent {
            RelaisTheme(darkTheme = false) {
                val pager = rememberPagerState { headlines.size + 1 }
                HeadlinePile(
                    headlines = headlines,
                    readIds = emptySet(),
                    since = 0L,
                    pager = pager,
                    onOpen = {},
                    onOlder = {},
                )
            }
        }
        compose.onNodeWithTag("pile_list").assertIsDisplayed().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("pile_end").assertIsDisplayed()
        compose.onNodeWithTag("pile_list").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("headline_unread_1").assertIsDisplayed()
    }

    @Test
    fun pdfHeadingsAndRemainingReadingMinutesWorkOnExtractedPages() {
        val words250 = List(250) { "water" }.joinToString(" ")
        val pages = listOf(
            PdfTextPage(
                0,
                listOf(
                    TextBlock(BlockKind.HEADING, "Highlights"),
                    TextBlock(BlockKind.PARAGRAPH, words250),
                    TextBlock(BlockKind.TABLE, words250),
                ),
                null,
            ),
            PdfTextPage(
                1,
                listOf(
                    TextBlock(BlockKind.HEADING, "   "),
                    TextBlock(BlockKind.HEADING, "A".repeat(165)),
                    TextBlock(BlockKind.HEADING, "Situation overview"),
                    TextBlock(BlockKind.PARAGRAPH, words250),
                ),
                null,
            ),
        )
        val headings = pdfHeadings(pages)
        assertEquals(
            listOf(PdfHeading(0, 0, "Highlights"), PdfHeading(1, 2, "Situation overview")),
            headings,
        )
        // Page 0..1 has 250 + 250 = 500 body words (tables excluded) -> ceil(500 / 220) = 3 min.
        assertEquals(3, remainingReadingMinutes(pages, currentPage = 0))
        // Page 1 alone has 250 body words -> ceil(250 / 220) = 2 min.
        assertEquals(2, remainingReadingMinutes(pages, currentPage = 1))
        assertNull(remainingReadingMinutes(emptyList(), currentPage = 0))
    }

    @Test
    fun pdfBottomBarAndTopMenuWireAllControls() {
        var contentsClicked = false
        var highlightsClicked = false
        var saved by mutableStateOf(false)
        var moreClicked = false

        compose.setContent {
            RelaisTheme(darkTheme = false) {
                val cs = MaterialTheme.colorScheme
                Column {
                    PdfTopBar(
                        title = "Noravia Sitrep",
                        mode = PdfMode.TEXT,
                        showSwitch = true,
                        onMode = {},
                        onClose = {},
                        onSearch = {},
                        background = cs.surface,
                        content = cs.onSurface,
                        moreMenu = { close ->
                            DropdownMenuItem(text = { Text("Share") }, onClick = { close(); moreClicked = true })
                        },
                    )
                    PdfTextBottomBar(
                        page = 0,
                        pageCount = 4,
                        onTextSize = {},
                        minutesLeft = 3,
                        hasContents = true,
                        onContents = { contentsClicked = true },
                        highlightCount = 1,
                        onHighlights = { highlightsClicked = true },
                        saved = saved,
                        onToggleSave = { saved = !saved },
                    )
                }
            }
        }
        // Maestro relies on exact "Page X of Y" node.
        compose.onNodeWithText("Page 1 of 4").assertIsDisplayed()
        compose.onNodeWithText("3 min left").assertIsDisplayed()
        compose.onNodeWithTag("pdf_contents").performClick()
        assertTrue(contentsClicked)
        compose.onNodeWithTag("pdf_highlights").performClick()
        assertTrue(highlightsClicked)
        compose.onNodeWithTag("pdf_save").performClick()
        assertTrue(saved)

        compose.onNodeWithTag("pdf_more").performClick()
        compose.onNodeWithText("Share").performClick()
        assertTrue(moreClicked)
    }

    @Test
    fun pdfContentsAndHighlightsSheetsJumpOnClick() {
        var selectedHeading: PdfHeading? = null
        var jumpedHighlight: Long? = null
        val sampleHeadings = listOf(PdfHeading(0, 0, "Highlights"), PdfHeading(2, 1, "Funding"))
        val sampleHighlight = HighlightEntity(
            id = 42L,
            reportId = 1L,
            reportTitle = "Noravia Sitrep",
            countryName = "Noravia",
            sourceName = "NCO",
            formatName = "Situation Report",
            reportDate = 0L,
            createdAt = 0L,
            text = "Water trucking reached 4,200 people.",
            note = "Check Osmira",
            blockIndex = 1,
            start = 0,
            end = 36,
            pdfPage = 2,
        )

        compose.setContent {
            RelaisTheme(darkTheme = false) {
                Column {
                    PdfContentsSheetContent(sampleHeadings, currentPage = 0) { selectedHeading = it }
                    PdfHighlightsSheetContent(
                        highlights = listOf(sampleHighlight),
                        onJump = { jumpedHighlight = it.id },
                        onCopy = {},
                        onDelete = {},
                    )
                }
            }
        }
        compose.onNodeWithTag("pdf_heading_2_1").performClick()
        assertEquals(sampleHeadings[1], selectedHeading)
        compose.onNodeWithTag("pdf_hl_42").performClick()
        assertEquals(42L, jumpedHighlight)
    }

    private fun contrastRatio(a: Color, b: Color): Float {
        val l1 = maxOf(a.luminance(), b.luminance())
        val l2 = minOf(a.luminance(), b.luminance())
        return (l1 + 0.05f) / (l2 + 0.05f)
    }

    @Test
    fun highContrastColorSchemesMeetWcagAaa() {
        for (scheme in listOf(LightHighContrastColors, DarkHighContrastColors)) {
            assertTrue("main ink contrast", contrastRatio(scheme.onBackground, scheme.background) >= 20.5f)
            assertTrue("secondary ink contrast", contrastRatio(scheme.onSurfaceVariant, scheme.surface) >= 7.0f)
            assertTrue("primary on surface contrast", contrastRatio(scheme.primary, scheme.surface) >= 10.0f)
            assertTrue("onPrimary on primary contrast", contrastRatio(scheme.onPrimary, scheme.primary) >= 10.0f)
            assertTrue("primary container text contrast", contrastRatio(scheme.onPrimaryContainer, scheme.primaryContainer) >= 7.0f)
        }
    }

    @Test
    fun highContrastDocumentRowAddsNonColorTextCuesAndStateDescription() {
        val unread = report(20)
        val read = report(21)

        compose.setContent {
            RelaisTheme(darkTheme = false, highContrast = true) {
                Column {
                    DocumentRow(unread, onClick = {}, isNew = true, isRead = false, isSaved = true, onToggleSave = {})
                    DocumentRow(read, onClick = {}, isNew = false, isRead = true)
                }
            }
        }
        compose.onNodeWithTag("kicker_new_label", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("row_read_label_21", useUnmergedTree = true).assertIsDisplayed()
        assertEquals(
            "New, Saved",
            compose.onNodeWithTag("doc_20").fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription),
        )
        assertEquals(
            "Read",
            compose.onNodeWithTag("doc_21").fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription),
        )
    }

    @Test
    fun sansReadingSwitchesReadingTypographyFromLiterataToInter() {
        var serifBody: FontFamily? = null
        var sansBody: FontFamily? = null
        var sansTitle: FontFamily? = null

        compose.setContent {
            Column {
                RelaisTheme(darkTheme = false, sansReading = false) {
                    ReadingTypography(3) { serifBody = MaterialTheme.typography.bodyLarge.fontFamily }
                }
                RelaisTheme(darkTheme = false, sansReading = true) {
                    ReadingTypography(3) {
                        sansBody = MaterialTheme.typography.bodyLarge.fontFamily
                        sansTitle = MaterialTheme.typography.headlineSmall.fontFamily
                    }
                }
            }
        }
        compose.waitForIdle()
        assertEquals(Literata, serifBody)
        assertEquals(Inter, sansBody)
        assertEquals(Inter, sansTitle)
    }

    @Test
    fun accessibilitySectionTogglesSettingsAndOpensAndroidSettings() {
        var highContrast by mutableStateOf(false)
        var sansReading by mutableStateOf(false)
        var openedAndroid = false

        compose.setContent {
            RelaisTheme(darkTheme = false) {
                Column {
                    AccessibilitySection(
                        highContrast = highContrast,
                        onHighContrast = { highContrast = it },
                        sansReading = sansReading,
                        onSansReading = { sansReading = it },
                        onOpenAndroidSettings = { openedAndroid = true },
                    )
                }
            }
        }
        compose.onNodeWithTag("a11y_high_contrast").assertIsOff().performClick().assertIsOn()
        assertTrue(highContrast)
        compose.onNodeWithTag("a11y_sans_reading").assertIsOff().performClick().assertIsOn()
        assertTrue(sansReading)
        compose.onNodeWithTag("a11y_system_settings").performClick()
        assertTrue(openedAndroid)
    }

    @Test
    fun allOptionalColorPalettesMeetContrastAndHighContrastOverrides() {
        for (palette in ColorPalette.entries) {
            for (dark in listOf(false, true)) {
                val scheme = colorSchemeFor(palette, darkTheme = dark, highContrast = false)
                val extra = extraColorsFor(palette, darkTheme = dark, highContrast = false)
                val tag = "${palette.name}/${if (dark) "dark" else "light"}"
                assertTrue("$tag ink/bg", contrastRatio(scheme.onBackground, scheme.background) >= 12.0f)
                assertTrue("$tag ink2/bg", contrastRatio(scheme.onSurfaceVariant, scheme.surface) >= 5.5f)
                assertTrue("$tag primary/bg", contrastRatio(scheme.primary, scheme.surface) >= 5.5f)
                assertTrue("$tag onPrimary/primary", contrastRatio(scheme.onPrimary, scheme.primary) >= 5.5f)
                assertTrue("$tag onPrimaryContainer/primaryContainer", contrastRatio(scheme.onPrimaryContainer, scheme.primaryContainer) >= 7.0f)
                assertTrue("$tag ink/highlight", contrastRatio(scheme.onSurface, extra.highlight) >= 7.0f)

                val hcScheme = colorSchemeFor(palette, darkTheme = dark, highContrast = true)
                assertEquals(if (dark) DarkHighContrastColors else LightHighContrastColors, hcScheme)
            }
        }
    }

    @Test
    fun paletteChoiceSwitchesPalettesAndShowsHighContrastNote() {
        var selected by mutableStateOf(ColorPalette.DEFAULT)
        var highContrast by mutableStateOf(false)

        compose.setContent {
            RelaisTheme(darkTheme = false, palette = selected, highContrast = highContrast) {
                Column {
                    PaletteChoice(
                        current = selected,
                        darkTheme = false,
                        highContrast = highContrast,
                        onChoose = { selected = it },
                    )
                }
            }
        }
        compose.onNodeWithTag("palette_default").assertIsSelected()
        compose.onNodeWithTag("palette_hc_note").assertDoesNotExist()
        compose.onNodeWithTag("palette_paper").performClick()
        assertEquals(ColorPalette.PAPER, selected)
        compose.onNodeWithTag("palette_atlas").performClick()
        assertEquals(ColorPalette.ATLAS, selected)
        compose.onNodeWithTag("palette_field").performClick()
        assertEquals(ColorPalette.FIELD, selected)

        highContrast = true
        compose.waitForIdle()
        compose.onNodeWithTag("palette_hc_note").assertIsDisplayed()
    }

    @Test
    fun whatsNewIncludesVersion09() {
        val release = WhatsNew.of(20)
        assertEquals("0.9", release?.label)
        assertEquals(5, release?.lines?.size)
    }
}
