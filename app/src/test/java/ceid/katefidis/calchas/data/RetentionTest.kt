package ceid.katefidis.calchas.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import ceid.katefidis.calchas.data.db.MessengerEventEntity
import ceid.katefidis.calchas.graph
import ceid.katefidis.calchas.predictor.Channel
import ceid.katefidis.calchas.predictor.Direction
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The privacy policy promises that messenger and SMS events are deleted after 60 days. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RetentionTest {
    private val graph = ApplicationProvider.getApplicationContext<Context>().graph

    @Test
    fun `refreshing deletes old events although messenger notifications are off`() = runBlocking {
        val now = System.currentTimeMillis()
        val events = graph.database.messengerEvents()
        // The clean-up at the start of the process must not be what deletes the event below.
        graph.repository.deleteExpired()
        for (days in listOf(61, 59)) {
            events.insert(MessengerEventEntity(0, "n:$days", "$days", "+306941234567", Channel.SMS.code, Direction.OUTGOING.name, now - days * CommunicationRepository.DAY_MS))
        }
        assertFalse(graph.settings.current().useMessengers)

        graph.repository.refresh()

        assertEquals(listOf("n:59"), events.since(0).map { it.contactKey })
    }
}
