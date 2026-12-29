package ceid.katefidis.calchas.comms

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.net.toUri
import android.telecom.TelecomManager
import ceid.katefidis.calchas.predictor.Channel

/** Starts a call or a conversation on a channel. */
class Launcher(private val context: Context) {
    private val packages = mapOf(
        Channel.VIBER to listOf("com.viber.voip"),
        Channel.WHATSAPP to listOf("com.whatsapp", "com.whatsapp.w4b"),
        Channel.SIGNAL to listOf("org.thoughtcrime.securesms"),
        Channel.TELEGRAM to listOf("org.telegram.messenger"),
    )

    /** The installed package that handles [channel], or null when none of its known packages is installed. */
    fun installedPackage(channel: Channel): String? = packages[channel]?.firstOrNull(::isInstalled)

    /** Whether [channel] can be started on this phone: calls and SMS always, messengers only when installed. */
    fun isAvailable(channel: Channel): Boolean = when (channel) {
        Channel.CALL, Channel.SMS -> true
        else -> installedPackage(channel) != null
    }

    private fun isInstalled(pkg: String) = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION") context.packageManager.getPackageInfo(pkg, 0)
        }
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    /** Returns false when nothing could be started. [number] is E.164, or for calls anything that can be dialled. */
    @SuppressLint("MissingPermission")
    fun start(channel: Channel, number: String?): Boolean {
        if (channel == Channel.CALL) {
            number ?: return false
            val uri = Uri.fromParts("tel", number, null)
            return try {
                context.getSystemService(TelecomManager::class.java).placeCall(uri, null); true
            } catch (_: SecurityException) {
                // Neither the default Phone app nor allowed to call: hand the number to the one that is.
                try {
                    context.startActivity(Intent(Intent.ACTION_DIAL, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
                } catch (_: ActivityNotFoundException) { false }
            }
        }
        val digits = number?.filter(Char::isDigit)
        val intent = when (channel) {
            Channel.SMS -> number?.let { Intent(Intent.ACTION_SENDTO, "smsto:$it".toUri()) }
            Channel.WHATSAPP -> digits?.let { Intent(Intent.ACTION_VIEW, "https://wa.me/$it".toUri()) }
            Channel.VIBER -> digits?.let { Intent(Intent.ACTION_VIEW, "viber://chat?number=%2B$it".toUri()) }
            Channel.SIGNAL -> digits?.let { Intent(Intent.ACTION_VIEW, "https://signal.me/#p/+$it".toUri()) }
            Channel.TELEGRAM -> number?.let { Intent(Intent.ACTION_VIEW, "tg://resolve?phone=$digits".toUri()) }
            Channel.CALL -> null
        }?.apply {
            installedPackage(channel)?.let(::setPackage)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } ?: installedPackage(channel)?.let { context.packageManager.getLaunchIntentForPackage(it) }
        ?: return false
        return try {
            context.startActivity(intent); true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    /** Calls the voicemail of the SIM. Returns false when no voicemail number is known. */
    @SuppressLint("MissingPermission") // the default Phone app may; otherwise caught
    fun voicemail(): Boolean = try {
        val telecom = context.getSystemService(TelecomManager::class.java)
        // Without a default SIM Android asks which one to use, so any of them will do here.
        val sims = telecom.getDefaultOutgoingPhoneAccount("tel")?.let(::listOf) ?: telecom.callCapablePhoneAccounts
        val known = sims.any { !telecom.getVoiceMailNumber(it).isNullOrEmpty() }
        if (known) telecom.placeCall(Uri.fromParts("voicemail", "", null), null)
        known
    } catch (_: SecurityException) {
        false
    }

    /** Removes Android's missed call notification and marks those calls as seen. */
    @SuppressLint("MissingPermission") // the default Phone app may
    fun clearMissedCalls() {
        try {
            context.getSystemService(TelecomManager::class.java).cancelMissedCallsNotification()
        } catch (_: SecurityException) {
            // The role was lost a moment ago: the new Phone app takes care of it.
        }
    }

    /** Opens the system "new contact" screen with [number] filled in. */
    fun addContact(number: String) {
        context.startActivity(
            Intent(Intent.ACTION_INSERT_OR_EDIT).apply {
                type = android.provider.ContactsContract.Contacts.CONTENT_ITEM_TYPE
                putExtra(android.provider.ContactsContract.Intents.Insert.PHONE, number)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
        )
    }
}
