package ceid.katefidis.calchas.data

import android.content.Context
import android.telephony.TelephonyManager
import com.google.i18n.phonenumbers.NumberParseException
import com.google.i18n.phonenumbers.PhoneNumberUtil
import java.util.Locale

/**
 * One canonical form per phone number, so "6912345678", "+30 691 234 5678" and
 * "00306912345678" count as the same person. Replaces the country-code workarounds of 2.x.
 */
class PhoneNumbers(context: Context) {
    private val util = PhoneNumberUtil.getInstance()
    val region: String = context.getSystemService(TelephonyManager::class.java)?.let {
        it.networkCountryIso.takeIf(String::isNotBlank) ?: it.simCountryIso.takeIf(String::isNotBlank)
    }?.uppercase(Locale.ROOT) ?: Locale.getDefault().country.ifBlank { "GR" }

    /** E.164 when the number parses as valid, otherwise its digits; null for unusable numbers. */
    fun normalize(raw: String?): String? {
        val digits = raw?.filter { it.isDigit() || it == '+' } ?: return null
        if (digits.count(Char::isDigit) < MIN_DIGITS) return null
        return try {
            val parsed = util.parse(digits, region)
            if (util.isValidNumber(parsed)) util.format(parsed, PhoneNumberUtil.PhoneNumberFormat.E164) else digits
        } catch (_: NumberParseException) {
            digits
        }
    }

    /**
     * A normalised E.164 number formatted for display: in the national format when it belongs to
     * the user's own country ("694 123 4567"), which is shorter and how people know local numbers,
     * otherwise in the international format ("+44 20 7946 0958").
     */
    fun format(e164: String): String = try {
        val parsed = util.parse(e164, region)
        val local = util.getRegionCodeForNumber(parsed) == region
        util.format(parsed, if (local) PhoneNumberUtil.PhoneNumberFormat.NATIONAL else PhoneNumberUtil.PhoneNumberFormat.INTERNATIONAL)
    } catch (_: NumberParseException) {
        e164
    }

    /**
     * The shortest readable label for [person] where space is tight (suggestion tiles, widget,
     * Quick Settings tile, launcher shortcut): a contact's name, or a bare number in its national
     * format without the country prefix ("698 123 4567", "020 7946 0958"). The full number is
     * still shown in the person's details.
     */
    fun shortLabel(person: Person): String {
        val number = person.number?.takeIf { !person.isContact } ?: return person.name
        return try {
            util.format(util.parse(number, region), PhoneNumberUtil.PhoneNumberFormat.NATIONAL)
        } catch (_: NumberParseException) {
            person.name
        }
    }

    companion object {
        /** Short codes (service and advertising numbers) are ignored, as in 2.x. */
        const val MIN_DIGITS = 6
    }
}
