package ceid.katefidis.calchas.screenshots

import android.telecom.Call
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ceid.katefidis.calchas.data.ColorPreset
import ceid.katefidis.calchas.data.ColorSource
import ceid.katefidis.calchas.data.ContrastOption
import ceid.katefidis.calchas.data.Origin
import ceid.katefidis.calchas.data.PaletteStyleOption
import ceid.katefidis.calchas.data.Person
import ceid.katefidis.calchas.data.RecentEntry
import ceid.katefidis.calchas.data.SuggestedPerson
import ceid.katefidis.calchas.data.ThemeMode
import ceid.katefidis.calchas.predictor.CallAdvice
import ceid.katefidis.calchas.predictor.Channel
import ceid.katefidis.calchas.predictor.Direction
import ceid.katefidis.calchas.predictor.Interaction
import ceid.katefidis.calchas.predictor.Suggestion
import ceid.katefidis.calchas.predictor.Reason
import ceid.katefidis.calchas.telecom.AudioUi
import ceid.katefidis.calchas.telecom.CallUi
import ceid.katefidis.calchas.telecom.Participant
import ceid.katefidis.calchas.ui.dialpad.Keypad
import ceid.katefidis.calchas.ui.components.AppLogo
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import ceid.katefidis.calchas.ui.home.PersonDetail
import ceid.katefidis.calchas.ui.home.PersonRow
import ceid.katefidis.calchas.ui.home.Selection
import ceid.katefidis.calchas.ui.home.SuggestionsCard
import ceid.katefidis.calchas.ui.incall.InCallScreen
import ceid.katefidis.calchas.ui.theme.CalchasTheme
import ceid.katefidis.calchas.ui.theme.ThemeChoice
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Key screens in a matrix of themes and languages (incl. right-to-left), with sample people.
 * The images in src/test/screenshots are the reference; a pull request that changes them
 * shows the visual difference. They double as Play Store screenshots.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class ScreenshotTest(private val variant: Variant) {

    data class Variant(val name: String, val qualifiers: String, val theme: ThemeChoice) {
        override fun toString() = name
    }

    companion object {
        private fun preset(p: ColorPreset, mode: ThemeMode, style: PaletteStyleOption = PaletteStyleOption.TonalSpot, contrast: ContrastOption = ContrastOption.STANDARD, amoled: Boolean = false) =
            ThemeChoice(mode, ColorSource.PRESET, p.argb, style, contrast, amoled, expressive = true)

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun variants() = listOf(
            Variant("en_light", "+en-rUS-notnight", preset(ColorPreset.CALCHAS, ThemeMode.LIGHT)),
            // English in the dark and sunset themes: for the site and the social preview.
            Variant("en_dark", "+en-rUS-night", preset(ColorPreset.CALCHAS, ThemeMode.DARK)),
            Variant("en_sunset", "+en-rUS-notnight", preset(ColorPreset.SUNSET, ThemeMode.LIGHT, PaletteStyleOption.Vibrant)),
            Variant("el_dark", "+el-rGR-night", preset(ColorPreset.CALCHAS, ThemeMode.DARK)),
            Variant("de_amoled_ocean", "+de-rDE-night", preset(ColorPreset.OCEAN, ThemeMode.DARK, amoled = true)),
            Variant("ar_rtl_sunset", "+ar-rSA-ldrtl-notnight", preset(ColorPreset.SUNSET, ThemeMode.LIGHT, PaletteStyleOption.Vibrant)),
            Variant("ja_forest_high_contrast", "+ja-rJP-notnight", preset(ColorPreset.FOREST, ThemeMode.LIGHT, contrast = ContrastOption.HIGH)),
        )

        private val now = System.currentTimeMillis()
        private fun person(id: Int, name: String, number: String) = Person("c:$id", name, number, null, id.toLong())
        // Placeholder names, as they end up in the README, the site and the store listing.
        val people = listOf(
            person(1, "Georgios Papadopoulos", "+30 694 123 4567"),
            person(2, "Max Mustermann", "+49 171 3920001"),
            person(3, "Maria Papadopoulou", "+30 2610 123456"),
            person(4, "John Doe", "+1 212 555 0142"),
            person(5, "Eleni Georgiou", "+30 698 111 2233"),
            // Numbers without a contact: the longest international form, and a local one.
            Person("n:+442079460958", "+44 20 7946 0958", "+442079460958", null, null),
            person(7, "Nikos Ioannou", "+30 693 444 5566"),
            Person("n:+306981234567", "698 123 4567", "+306981234567", null, null),
        )
        val extraPeople = listOf(
            person(9, "Erika Mustermann", "+49 171 3920045"),
            person(10, "Jane Doe", "+1 212 555 0187"),
            person(11, "Dimitris Nikolaou", "+30 2610 654321"),
        )
        private val channels = listOf(Channel.CALL, Channel.WHATSAPP, Channel.VIBER, Channel.SMS, Channel.SIGNAL)
        val suggestions = people.mapIndexed { i, p ->
            val first = channels[i % channels.size]
            // A few carry a reason, as the adaptive ranker gives them.
            val reason = listOf(Reason.MISSED_CALL, null, Reason.USUAL_TIME, null, Reason.DUE).getOrNull(i)
            SuggestedPerson(p, Suggestion(p.key, 1.0 - i * 0.1, first, now - (i + 1) * 47 * 60_000L, reason = reason), listOf(first) + channels.filter { it != first }.take(2))
        }
        val history = listOf(
            RecentEntry(people[0], Interaction(people[0].key, Channel.CALL, Direction.OUTGOING, now - 12 * 60_000L)),
            RecentEntry(people[0], Interaction(people[0].key, Channel.WHATSAPP, Direction.INCOMING, now - 3 * 3_600_000L)),
            // Whole days: 26 hours ago is "yesterday" or "2 days ago", depending on when the test runs.
            RecentEntry(people[0], Interaction(people[0].key, Channel.CALL, Direction.MISSED, now - 48 * 3_600_000L)),
        )
    }

    private fun capture(screen: String, content: @Composable () -> Unit) {
        RuntimeEnvironment.setQualifiers(variant.qualifiers)
        captureRoboImage("src/test/screenshots/${screen}_${variant.name}.png") {
            CalchasTheme(variant.theme) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) { content() }
            }
        }
    }

    @Test
    fun home() = capture("home") {
        Column(Modifier.padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
            Row(Modifier.padding(start = 24.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                AppLogo(size = 36.dp)
                Spacer(Modifier.width(12.dp))
                Text("Calchas", style = MaterialTheme.typography.headlineMedium)
            }
            SuggestionsCard(suggestions, showPhotos = false) {}
            Column(Modifier.padding(horizontal = 16.dp).padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                // As on the real screen: recents below the suggestions list only people not suggested.
                extraPeople.forEachIndexed { i, p -> PersonRow(p, false, i, extraPeople.size) {} }
            }
        }
    }

    @Test
    fun details() = capture("details") {
        PersonDetail(
            selection = Selection(people[0], listOf(Channel.CALL, Channel.WHATSAPP, Channel.VIBER, Channel.SMS), Origin.SUGGESTION, "s:c:1", advice = CallAdvice(now = false, fromHour = 18, toHour = 20, probability = 0.9)),
            history = history, showPhotos = false, onCommunicate = { _, _ -> }, onAddContact = {}, onClose = {},
        )
    }

    @Test
    fun keypad() = capture("keypad") {
        Keypad(onKey = {}, modifier = Modifier.padding(top = 240.dp))
    }

    @Test
    fun incomingCall() = capture("incoming_call") {
        InCallScreen(listOf(CallUi(1, Call.STATE_RINGING, people[2].number, people[2].name, null, null, canHold = true)), AudioUi())
    }

    @Test
    fun twoCalls() = capture("two_calls") {
        InCallScreen(
            listOf(
                CallUi(1, Call.STATE_ACTIVE, people[2].number, people[2].name, null, null, canHold = true, canMerge = true),
                CallUi(2, Call.STATE_HOLDING, people[1].number, people[1].name, null, null, canHold = true, canMerge = true),
            ),
            AudioUi(),
        )
    }

    @Test
    fun conference() = capture("conference") {
        val joined = listOf(Participant(2, people[2].name, canHangUp = true), Participant(3, people[1].name, canHangUp = true))
        InCallScreen(listOf(CallUi(1, Call.STATE_ACTIVE, null, null, null, null, canHold = true, isConference = true, participants = joined)), AudioUi())
    }
}
