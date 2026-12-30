// SPDX-FileCopyrightText: 2026 Re.L contributors
// SPDX-License-Identifier: GPL-3.0-or-later
package io.relais.app.data

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/**
 * Checking an appname against the API: rate limits report RATE_LIMITED, and a new candidate is
 * probed cleanly even when an earlier appname was rate-limited or denied.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class AccessCheckTest {
    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var db: RelaisDatabase
    private lateinit var scope: CoroutineScope
    private lateinit var settings: SettingsStore
    private lateinit var repository: Repository

    private var status: HttpStatusCode = HttpStatusCode.OK
    private val seenAppnames = mutableListOf<String?>()

    @Before
    fun open() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, RelaisDatabase::class.java).allowMainThreadQueries().build()
        scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val store = PreferenceDataStoreFactory.create(scope = scope) { File(folder.root, "settings.preferences_pb") }
        settings = SettingsStore(context, store)
        val engine = MockEngine { request ->
            seenAppnames += request.url.parameters["appname"]
            val body = if (status == HttpStatusCode.OK) """{"totalCount": 1, "count": 0, "data": []}""" else """{"status": ${status.value}}"""
            respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        repository = Repository(
            dao = db.dao(),
            settings = settings,
            http = HttpClient(engine),
            builtInAppname = "old-app",
            bundledCountries = { emptyList() },
            transaction = { block -> db.withTransaction { block() } },
        )
    }

    @After
    fun close() {
        db.close()
        scope.cancel()
    }

    @Test
    fun rateLimitedResponseReportsRateLimited() = runBlocking<Unit> {
        status = HttpStatusCode.TooManyRequests
        assertEquals(AccessCheck.RATE_LIMITED, repository.checkAccess("candidate-app"))
        assertEquals(listOf("candidate-app"), seenAppnames)
    }

    @Test
    fun aNewCandidateBypassesAnOldRateLimitAndClearsItOnSuccess() = runBlocking<Unit> {
        settings.setBlockedUntil(System.currentTimeMillis() + 60_000L)
        settings.setAccessDenied(true)

        // Checking the current appname respects the stored rate limit without sending a request.
        assertEquals(AccessCheck.RATE_LIMITED, repository.checkAccess())
        assertEquals(emptyList<String?>(), seenAppnames)

        // Entering a fresh appname probes directly and clears the old block once accepted.
        status = HttpStatusCode.OK
        assertEquals(AccessCheck.OK, repository.checkAccess("fresh-app"))
        assertEquals(listOf("fresh-app"), seenAppnames)
        assertEquals(0L, settings.current().blockedUntil)
        assertFalse(settings.current().accessDenied)
    }
}
