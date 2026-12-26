package ceid.katefidis.calchas.data

import org.junit.Assert.assertEquals
import org.junit.Test

/** What the user types against contact names and numbers. */
class ContactSearchTest {
    private val people = listOf("Μαμά" to "+306941234567", "Γιώργος Παπάς" to "+306977654321", "Anna Müller" to "+306981112233", "Joanna Rossi" to null)
        .mapIndexed { i, (name, number) -> Person("c:$i", name, number, null, i.toLong()) }

    private fun search(q: String) = people.matching(q).map { it.name }

    @Test fun accentsAndCaseAreIgnored() {
        assertEquals(listOf("Μαμά"), search("μαμα"))
        assertEquals(listOf("Anna Müller"), search("MULLER"))
    }

    @Test fun finalSigmaMatchesPlainSigma() = assertEquals(listOf("Γιώργος Παπάς"), search("γιωργοσ"))

    @Test fun wordsMatchInAnyOrder() = assertEquals(listOf("Γιώργος Παπάς"), search("παπ γιω"))

    @Test fun namesStartingWithTheQueryComeFirst() = assertEquals(listOf("Anna Müller", "Joanna Rossi"), search("anna"))

    @Test fun numbersMatchIgnoringSpaces() = assertEquals(listOf("Μαμά"), search("694 123"))

    @Test fun anyNumberOfAContactMatchesAndIsReturned() {
        val two = Person("c:9", "Νίκος", GREEK, null, 9, numbers = listOf(GREEK, GERMAN))
        assertEquals(GERMAN, listOf(two).matching("1511 234").single().number)
    }

    @Test fun shortNumbersDoNotMatch() = assertEquals(emptyList<String>(), search("69"))

    @Test fun blankQueryReturnsEveryone() = assertEquals(people.size, search("  ").size)
}

private const val GREEK = "+306977654321"
private const val GERMAN = "+4915112345678"
