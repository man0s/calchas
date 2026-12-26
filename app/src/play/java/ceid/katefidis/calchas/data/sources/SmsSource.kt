package ceid.katefidis.calchas.data.sources

import android.content.ContentResolver
import ceid.katefidis.calchas.data.ContactDirectory

/**
 * Google Play build: SMS history is not read. Play reserves READ_SMS for the default SMS app,
 * and Calchas is the default Phone app.
 */
@Suppress("UNUSED_PARAMETER")
class SmsSource(resolver: ContentResolver, contacts: ContactDirectory) {
    fun read(sinceMillis: Long): List<Observed> = emptyList()
}
