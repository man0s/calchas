package ceid.katefidis.calchas.data

import ceid.katefidis.calchas.predictor.Channel
import android.content.ContentResolver
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import ceid.katefidis.calchas.data.Person.Companion.contactKey
import java.util.concurrent.ConcurrentHashMap

/**
 * Someone the user can communicate with. [key] identifies them across all sources.
 *
 * [number] is the one in question: the number of the call it came from, or a contact's main number.
 * [numbers] are all the numbers of the contact. [messengerNumbers] says which of them have an
 * account on a messenger, as far as the messenger has told the system contacts.
 */
data class Person(
    val key: String,
    val name: String,
    val number: String?,
    val photoUri: Uri?,
    val contactId: Long?,
    val numbers: List<String> = listOfNotNull(number),
    val messengerNumbers: Map<Channel, List<String>> = emptyMap(),
) {
    val isContact: Boolean get() = contactId != null

    /** Callers who hid their number: they share one entry, without a name or a number. */
    val isHidden: Boolean get() = key == HIDDEN_KEY

    /** A number too short to belong to a person, such as 112 or a service number. */
    val isShortCode: Boolean get() = key.startsWith(SHORT_PREFIX)

    /**
     * The number to use on [channel]. A messenger that has listed its accounts is only given a
     * number it knows: a Greek number without WhatsApp must not be opened there when the German one
     * has it. Among the possible numbers, the one the user [picked] comes first, then the one
     * [lastUsed] on this channel, then [number].
     */
    fun numberFor(channel: Channel, picked: String? = null, lastUsed: String? = null): String? {
        val possible = messengerNumbers[channel].orEmpty().ifEmpty { numbers }
        return listOf(picked, lastUsed, number).firstOrNull { it != null && it in possible } ?: possible.firstOrNull() ?: number
    }

    companion object {
        fun contactKey(id: Long) = "c:$id"
        fun numberKey(e164: String) = "n:$e164"
        private const val HIDDEN_KEY = "h:"
        private const val SHORT_PREFIX = "s:"
        val HIDDEN = Person(HIDDEN_KEY, "", null, null, null)
        fun shortCode(number: String) = Person(SHORT_PREFIX + number, number, number, null, null)
        fun nameKey(name: String) = "m:${name.trim().lowercase()}"
    }
}

/** Reads the system contacts, with caches cleared whenever contacts change. */
class ContactDirectory(
    private val resolver: ContentResolver,
    private val numbers: PhoneNumbers,
    private val hasPermission: () -> Boolean,
) {
    private val byNumber = ConcurrentHashMap<String, Person>()
    private val byName = ConcurrentHashMap<String, Person>()
    @Volatile private var all: List<Person>? = null
    /** Contacts by id. A stored copy that [allContacts] leaves out leads to the one it keeps. */
    @Volatile private var byId: Map<Long, Person> = emptyMap()
    /** Which contact has each number, so the call log needs no question to the system per number. */
    @Volatile private var idByNumber: Map<String, Long> = emptyMap()
    /** The last digits of all contact numbers, to notice numbers that may be the same in another form. */
    @Volatile private var endings: Set<String> = emptySet()

    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = invalidate()
    }
    @Volatile private var observing = false

    /** Messengers that list their accounts in the system contacts, so a missing account means something. */
    @Volatile var listedMessengers: Set<Channel> = emptySet()
        private set

    /**
     * Starts watching contacts for changes, once the permission is granted. Registering without
     * READ_CONTACTS throws a SecurityException on recent Android versions, and the app object is
     * created before onboarding has asked for it, so this cannot happen at construction time.
     */
    private fun observeIfPermitted(): Boolean {
        if (!hasPermission()) return false
        if (!observing) synchronized(this) {
            if (!observing) {
                observing = try {
                    resolver.registerContentObserver(ContactsContract.Contacts.CONTENT_URI, true, observer)
                    true
                } catch (_: SecurityException) {
                    false
                }
            }
        }
        return true
    }

    /** Drops the caches; called when the system contacts change. */
    fun invalidate() {
        byNumber.clear(); byName.clear(); PhotoCache.clear(); all = null; byId = emptyMap(); idByNumber = emptyMap(); endings = emptySet()
    }

    /** The contact for [rawNumber], or an unknown-number person; null for unusable numbers. */
    fun forNumber(rawNumber: String?): Person? {
        val e164 = numbers.normalize(rawNumber) ?: return null
        return byNumber.getOrPut(e164) { lookupNumber(e164) ?: Person(Person.numberKey(e164), numbers.format(e164), e164, null, null) }
    }

    /** Messenger notifications carry a display name only. */
    fun forName(name: String): Person {
        val k = name.trim().lowercase()
        return byName.getOrPut(k) {
            allContacts().firstOrNull { it.name.trim().lowercase() == k } ?: Person(Person.nameKey(name), name.trim(), null, null, null)
        }
    }

    /** The person with [key] among contacts and people already resolved by number or name, or null. */
    fun byKey(key: String): Person? = contactByKey(key)
        ?: byNumber.values.firstOrNull { it.key == key } ?: byName.values.firstOrNull { it.key == key }

    private fun contactByKey(key: String): Person? {
        val id = key.takeIf { it.startsWith("c:") }?.drop(2)?.toLongOrNull() ?: return null
        allContacts() // fills byId
        return byId[id]
    }

    /**
     * Name and photo for a call on screen. Asks the system for this one number only, so the name is
     * there at once even when Calchas was not running and has not read the contacts yet.
     */
    fun identify(rawNumber: String?): Person? = numbers.normalize(rawNumber)?.let { byNumber[it] ?: lookup(it) }

    /** Contacts that have a phone number, one entry per contact, alphabetical. */
    fun allContacts(): List<Person> {
        all?.let { return it }
        if (!observeIfPermitted()) return emptyList()
        val result = LinkedHashMap<Long, Person>()
        val numbersOf = HashMap<Long, LinkedHashSet<String>>()
        resolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
                ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI,
                ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY,
            ),
            null, null,
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} COLLATE LOCALIZED ASC",
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val name = c.getString(1) ?: continue
                val number = numbers.normalize(c.getString(2))
                number?.let { numbersOf.getOrPut(id) { LinkedHashSet() } += it }
                // The main number is the one marked as default in the contact, otherwise the first.
                if (id in result && c.getInt(4) != 1 && result[id]?.number != null) continue
                result[id] = Person(contactKey(id), name, number, c.getString(3)?.let(Uri::parse), id)
            }
        }
        val accounts = messengerAccounts()
        for ((id, person) in result) {
            val own = numbersOf[id]?.toList().orEmpty()
            result[id] = person.copy(numbers = own, messengerNumbers = matchAccounts(own, accounts[id].orEmpty()))
        }
        // The same person stored twice (SIM and Google account, an unlinked copy): same name and number.
        val kept = LinkedHashMap<Any, Person>()
        val index = HashMap<Long, Person>()
        for ((id, p) in result) index[id] = kept.getOrPut(p.number?.let { it to searchKey(p.name) } ?: p.key) { p }
        byId = index
        idByNumber = HashMap<String, Long>().apply { for ((id, own) in numbersOf) own.forEach { putIfAbsent(it, id) } }
        endings = idByNumber.keys.mapTo(HashSet()) { it.takeLast(ENDING) }
        listedMessengers = result.values.flatMapTo(HashSet()) { it.messengerNumbers.keys }
        return kept.values.toList().also { all = it }
    }

    /** Contacts that match [query]; see [matching]. */
    fun search(query: String): List<Person> = allContacts().matching(query)

    /**
     * What messengers have written into the system contacts: for each contact id, the accounts by
     * channel, as the raw texts that contain the phone number. Needs no permission beyond contacts.
     */
    private fun messengerAccounts(): Map<Long, List<Pair<Channel, String>>> {
        val result = HashMap<Long, MutableList<Pair<Channel, String>>>()
        resolver.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(ContactsContract.Data.CONTACT_ID, ContactsContract.Data.MIMETYPE, ContactsContract.Data.DATA1, ContactsContract.Data.DATA3),
            "${ContactsContract.Data.MIMETYPE} IN (${MESSENGER_ROWS.keys.joinToString(",") { "?" }})",
            MESSENGER_ROWS.keys.toTypedArray(), null,
        )?.use { c ->
            while (c.moveToNext()) {
                val channel = MESSENGER_ROWS[c.getString(1)] ?: continue
                val accounts = result.getOrPut(c.getLong(0)) { ArrayList() }
                c.getString(2)?.let { accounts += channel to it }
                c.getString(3)?.let { accounts += channel to it }
            }
        }
        return result
    }

    /** The contact for [e164] with all their numbers. */
    private fun lookupNumber(e164: String): Person? {
        allContacts() // fills the indexes
        // The system is asked only when a contact number ends the same but is written differently.
        val id = idByNumber[e164] ?: if (e164.takeLast(ENDING) in endings) lookup(e164)?.contactId else null
        return byId[id]?.let { it.copy(number = e164, numbers = (it.numbers + e164).distinct()) }
    }

    private fun lookup(e164: String): Person? {
        if (!observeIfPermitted()) return null
        val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(e164))
        return resolver.query(
            uri,
            arrayOf(ContactsContract.PhoneLookup._ID, ContactsContract.PhoneLookup.DISPLAY_NAME, ContactsContract.PhoneLookup.PHOTO_THUMBNAIL_URI),
            null, null, null,
        )?.use { c ->
            if (!c.moveToFirst()) null
            else Person(contactKey(c.getLong(0)), c.getString(1) ?: e164, e164, c.getString(2)?.let(Uri::parse), c.getLong(0))
        }
    }
}

/**
 * [name] in the form used to compare what the user types with contact names: lower case, without
 * accents, and with the Greek final sigma as a plain one, so "μαμα" finds "Μαμά" and "γιωργοσ"
 * finds "Γιώργος".
 */
internal fun searchKey(name: String): String =
    java.text.Normalizer.normalize(name.trim().lowercase(), java.text.Normalizer.Form.NFD)
        .filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }
        .replace('ς', 'σ')

/**
 * The people whose name contains every word of [query], in any order, or whose number contains its
 * digits (3 or more); such a person is returned with the matching number. Names with a word that starts with the query come first; otherwise the
 * order of the list is kept. A blank query returns everyone.
 */
internal fun List<Person>.matching(query: String): List<Person> {
    val words = searchKey(query).split(' ').filter(String::isNotEmpty)
    if (words.isEmpty()) return this
    // Digits count only when the query looks like a number, not for a name such as "Taxi 2".
    val digits = query.filter(Char::isDigit).takeIf { it.length >= 3 && query.none(Char::isLetter) }
    return mapNotNull { p ->
        val name = searchKey(p.name)
        when {
            words.all { it in name } -> p to name.split(' ').any { it.startsWith(words.first()) }
            digits != null -> p.numbers.firstOrNull { digits in it.filter(Char::isDigit) }?.let { p.copy(number = it) to false }
            else -> null
        }
    }.sortedByDescending { it.second }.map { it.first }
}

/** How many last digits have to agree before two numbers are compared by the system. */
private const val ENDING = 7

/** The contact rows each messenger adds for a number that has an account with it. */
private val MESSENGER_ROWS = mapOf(
    "vnd.android.cursor.item/vnd.com.whatsapp.profile" to Channel.WHATSAPP,
    "vnd.android.cursor.item/vnd.com.whatsapp.w4b.profile" to Channel.WHATSAPP,
    "vnd.android.cursor.item/vnd.com.viber.voip.viber_number_message" to Channel.VIBER,
    "vnd.android.cursor.item/vnd.org.thoughtcrime.securesms.contact" to Channel.SIGNAL,
    "vnd.android.cursor.item/vnd.org.telegram.messenger.android.profile" to Channel.TELEGRAM,
)

/**
 * Which of a contact's own [numbers] appear in the [accounts] texts of each messenger, such as
 * "4915112345678@s.whatsapp.net" or "Message +49 1511 2345678". Texts without one of the numbers
 * (internal ids) are ignored, so an unknown format means "not known", never a wrong number.
 */
internal fun matchAccounts(numbers: List<String>, accounts: List<Pair<Channel, String>>): Map<Channel, List<String>> {
    val found = HashMap<Channel, MutableSet<String>>()
    for ((channel, text) in accounts) {
        val digits = text.substringBefore('@').filter(Char::isDigit).trimStart('0')
        if (digits.length < 8) continue
        // endsWith: some rows hold the number in its national form, without the country code.
        numbers.firstOrNull { it.filter(Char::isDigit).endsWith(digits) }?.let { found.getOrPut(channel) { HashSet() } += it }
    }
    return found.mapValues { (_, known) -> numbers.filter { it in known } }
}
