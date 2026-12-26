package ceid.katefidis.calchas.data

import android.content.ContentResolver
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import ceid.katefidis.calchas.data.Person.Companion.contactKey
import java.util.concurrent.ConcurrentHashMap

/** Someone the user can communicate with. [key] identifies them across all sources. */
data class Person(
    val key: String,
    val name: String,
    val number: String?,
    val photoUri: Uri?,
    val contactId: Long?,
) {
    val isContact: Boolean get() = contactId != null

    companion object {
        fun contactKey(id: Long) = "c:$id"
        fun numberKey(e164: String) = "n:$e164"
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

    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = invalidate()
    }
    @Volatile private var observing = false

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
        byNumber.clear(); byName.clear(); all = null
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
    fun byKey(key: String): Person? = allContacts().firstOrNull { it.key == key }
        ?: byNumber.values.firstOrNull { it.key == key } ?: byName.values.firstOrNull { it.key == key }

    /** Contacts that have a phone number, one entry per contact, alphabetical. */
    fun allContacts(): List<Person> {
        all?.let { return it }
        if (!observeIfPermitted()) return emptyList()
        val result = LinkedHashMap<Long, Person>()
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
                val primary = c.getInt(4) == 1
                if (id in result && !primary) continue
                val name = c.getString(1) ?: continue
                result[id] = Person(contactKey(id), name, numbers.normalize(c.getString(2)), c.getString(3)?.let(Uri::parse), id)
            }
        }
        // The same person stored twice (SIM and Google account, an unlinked copy): same name and number.
        return result.values.distinctBy { p -> p.number?.let { it to collationKey(p.name) } ?: p.key }.also { all = it }
    }

    private fun collationKey(name: String) =
        java.text.Normalizer.normalize(name.trim().lowercase(), java.text.Normalizer.Form.NFD).filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }

    /** Contacts whose name starts with or contains [query], or whose number contains its digits (3 or more). */
    fun search(query: String): List<Person> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return allContacts()
        val digits = q.filter(Char::isDigit)
        return allContacts().filter { p ->
            p.name.lowercase().split(' ').any { it.startsWith(q) } || p.name.lowercase().contains(q) ||
                (digits.length >= 3 && p.number?.filter(Char::isDigit)?.contains(digits) == true)
        }
    }

    private fun lookupNumber(e164: String): Person? {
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
