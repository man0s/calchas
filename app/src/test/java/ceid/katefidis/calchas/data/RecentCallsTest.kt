package ceid.katefidis.calchas.data

import android.Manifest
import android.app.Application
import android.app.role.RoleManager
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.CallLog
import androidx.test.core.app.ApplicationProvider
import ceid.katefidis.calchas.graph
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** A Phone app lists every call, also those that say nothing about whom to suggest. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RecentCallsTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()

    @Before
    fun phoneApp() {
        FakeCallLog.numbers = null
        shadowOf(app).grantPermissions(Manifest.permission.READ_CALL_LOG)
        shadowOf(app.getSystemService(RoleManager::class.java)).addHeldRole(RoleManager.ROLE_DIALER)
        Robolectric.buildContentProvider(FakeCallLog::class.java).create(CallLog.AUTHORITY)
    }

    @Test
    fun `hidden and short numbers are in the recents but are never suggested`() = runBlocking {
        val snapshot = app.graph.repository.refresh()

        assertEquals(listOf("112", "", "+306941234567"), snapshot.recents.map { it.person.number.orEmpty() })
        assertEquals(listOf(false, true, false), snapshot.recents.map { it.person.isHidden })
        assertEquals("both hidden calls are in the history", 2, snapshot.timeline.count { it.person.isHidden })
        assertEquals(listOf("+306941234567"), snapshot.suggestions.map { it.person.number })
        assertFalse(app.graph.repository.exportHistory().any { it.contactKey.startsWith("h:") || it.contactKey.startsWith("s:") })
    }

    @Test
    fun `the missed call notification of Android can open the app`() {
        val intent = Intent(Intent.ACTION_VIEW).setType(CallLog.Calls.CONTENT_TYPE).setPackage(app.packageName)
        assertEquals(1, app.packageManager.queryIntentActivities(intent, 0).size)
    }

    @Test
    fun `someone who leaves the history leaves no gap in the suggestions`() = runBlocking {
        app.graph.settings.update { it.copy(suggestionCount = 3) }
        val people = (1..4).map { "+30694123456$it" }
        FakeCallLog.numbers = people
        assertEquals(3, app.graph.repository.refresh().suggestions.size)

        // The best one goes, as when their number is saved as a contact or their calls are deleted.
        FakeCallLog.numbers = people.drop(1)
        assertEquals(people.drop(1).toSet(), app.graph.repository.refresh().suggestions.map { it.person.number }.toSet())
    }

    @Test
    fun `calls have a length`() = runBlocking {
        val snapshot = app.graph.repository.refresh()
        assertEquals(listOf(30L, 0L, 60L, 60L), snapshot.timeline.map { it.seconds })
    }

    class FakeCallLog : ContentProvider() {
        override fun onCreate() = true
        override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, order: String?): Cursor {
            val now = System.currentTimeMillis()
            val calls = CallLog.Calls.PRESENTATION_ALLOWED
            numbers?.let { list ->
                return MatrixCursor(projection!!).apply {
                    list.forEach { n -> addRow(arrayOf<Any>(n, start - n.last().digitToInt() * HOUR, CallLog.Calls.OUTGOING_TYPE, calls, 60)) }
                }
            }
            val all = listOf(CallLog.Calls._ID, CallLog.Calls.NUMBER, CallLog.Calls.DATE, CallLog.Calls.TYPE, CallLog.Calls.NUMBER_PRESENTATION, CallLog.Calls.DURATION)
            val rows = listOf(
                listOf<Any>(1, "112", now - 1 * HOUR, CallLog.Calls.OUTGOING_TYPE, calls, 30),
                listOf<Any>(2, "", now - 2 * HOUR, CallLog.Calls.MISSED_TYPE, CallLog.Calls.PRESENTATION_RESTRICTED, 0),
                listOf<Any>(3, "+306941234567", now - 3 * HOUR, CallLog.Calls.OUTGOING_TYPE, calls, 60),
                listOf<Any>(4, "-1", now - 4 * HOUR, CallLog.Calls.INCOMING_TYPE, CallLog.Calls.PRESENTATION_UNKNOWN, 60),
            )
            return MatrixCursor(projection!!).apply { rows.forEach { r -> addRow(projection.map { r[all.indexOf(it)] }) } }
        }
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, args: Array<String>?) = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?) = 0

        companion object {
            /** One answered call to each, an hour apart, instead of the usual mix. */
            var numbers: List<String>? = null
            /** The same call keeps its time from one reading to the next. */
            private val start = System.currentTimeMillis()
        }
    }

    private companion object {
        const val HOUR = 3_600_000L
    }
}
