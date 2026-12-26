package ceid.katefidis.calchas.data

import android.content.ContentValues
import android.content.Context
import android.provider.BlockedNumberContract
import android.provider.BlockedNumberContract.BlockedNumbers as Table

/**
 * The phone's own list of blocked numbers. Android rejects their calls and SMS by itself, and the
 * list stays when Calchas is removed. Only the default Phone app may read or change it.
 */
class BlockedNumbers(private val context: Context, private val numbers: PhoneNumbers, private val isDefaultDialer: () -> Boolean) {
    /** Whether this user can block numbers here and now. */
    val available: Boolean
        get() = isDefaultDialer() && runCatching { BlockedNumberContract.canCurrentUserBlockNumbers(context) }.getOrDefault(false)

    /** All blocked numbers, normalised; empty when the list cannot be read. */
    fun all(): Set<String> {
        if (!available) return emptySet()
        return runCatching {
            context.contentResolver.query(Table.CONTENT_URI, arrayOf(Table.COLUMN_ORIGINAL_NUMBER), null, null, null)?.use { c ->
                buildSet { while (c.moveToNext()) c.getString(0)?.let { add(numbers.normalize(it) ?: it) } }
            }
        }.getOrNull().orEmpty()
    }

    /** Blocks or unblocks every number of [person]. Returns false when the system refused. */
    fun set(person: Person, blocked: Boolean): Boolean = runCatching {
        person.numbers.forEach { n ->
            if (blocked) context.contentResolver.insert(Table.CONTENT_URI, ContentValues().apply { put(Table.COLUMN_ORIGINAL_NUMBER, n) })
            else BlockedNumberContract.unblock(context, n)
        }
    }.isSuccess
}

/** Whether all numbers of this person are in the [blocked] list. */
fun Person.isBlockedIn(blocked: Set<String>): Boolean = numbers.isNotEmpty() && numbers.all { it in blocked }
