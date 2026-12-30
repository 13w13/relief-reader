// SPDX-FileCopyrightText: 2026 Re.L contributors
// SPDX-License-Identifier: GPL-3.0-or-later
package io.relais.app.ui

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class BetaPolishTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun appInfoLineFormatsVersionAndroidAndDeviceWithoutDuplicates() {
        assertEquals(
            "Re.L 0.8.1 (19) · Android 15 (API 35) · Google Pixel 8",
            appInfoLine("0.8.1", 19, "15", 35, "Google", "Pixel 8"),
        )
        assertEquals(
            "Re.L 0.8.1 (19) · Android 15 (API 35) · Google Pixel 8",
            appInfoLine("0.8.1", 19, "15", 35, "Google", "Google Pixel 8"),
        )
        assertEquals(
            "Re.L 0.8.1 (19) · Android 14 (API 34) · Pixel 7",
            appInfoLine("0.8.1", 19, "14", 34, "", "Pixel 7"),
        )
        assertEquals(
            "Re.L 0.8.1 (19) · Android ? (API 26)",
            appInfoLine("0.8.1", 19, "", 26, "", ""),
        )
    }

    @Test
    fun appnameFieldTogglesVisibility() {
        compose.setContent {
            RelaisTheme(darkTheme = false) { AppnameForm(onSaved = {}) }
        }
        compose.onNodeWithContentDescription("Show appname").assertIsDisplayed()
        compose.onNodeWithTag("appname_visibility").performClick()
        compose.onNodeWithContentDescription("Hide appname").assertIsDisplayed()
        compose.onNodeWithTag("appname_visibility").performClick()
        compose.onNodeWithContentDescription("Show appname").assertIsDisplayed()
    }

    @Test
    fun aboutSectionCopiesAppInfoWhenEnabled() {
        val copied = mutableListOf<String>()
        compose.setContent {
            RelaisTheme(darkTheme = false) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    AboutSection(onLicences = {}, onWhatsNew = {}, onCopyInfo = { copied += it })
                }
            }
        }
        compose.onNodeWithTag("about_copy_info").performScrollTo().performClick()
        assertEquals(1, copied.size)
        assertTrue("Expected version prefix, got ${copied.single()}", copied.single().startsWith("Re.L "))
    }

    @Test
    fun aboutSectionHidesCopyInfoWhenNotProvided() {
        compose.setContent {
            RelaisTheme(darkTheme = false) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    AboutSection(onLicences = {}, onWhatsNew = {})
                }
            }
        }
        compose.onNodeWithTag("about_copy_info").assertDoesNotExist()
    }
}
