package com.example.connections

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.widget.Toast
import com.example.ui.components.ShareAndClipboardHelper
import java.time.LocalDate
import java.time.ZoneId

object ConnectionIntentHelper {

    fun openUrl(context: Context, url: String) {
        if (url.isBlank()) return
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            context.startActivity(intent)
        }.onFailure {
            ShareAndClipboardHelper.copyToClipboard(context, "URL", url)
        }
    }

    fun openEmail(
        context: Context,
        to: String,
        subject: String,
        body: String
    ) {
        val uri = Uri.parse(
            "mailto:${Uri.encode(to)}?subject=${Uri.encode(subject)}&body=${Uri.encode(body)}"
        )
        val intent = Intent(Intent.ACTION_SENDTO, uri)
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Send email to $to"))
        }.onFailure {
            ShareAndClipboardHelper.copyToClipboard(context, "Email ($to)", "To: $to\nSubject: $subject\n\n$body")
        }
    }

    fun insertCalendarEvent(
        context: Context,
        title: String,
        description: String,
        isoDate: String
    ) {
        val date = runCatching { LocalDate.parse(isoDate.trim()) }.getOrElse { LocalDate.now() }
        val startMillis = date.atTime(9, 0)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        val endMillis = startMillis + 60 * 60 * 1000L

        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, title)
            putExtra(CalendarContract.Events.DESCRIPTION, description)
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMillis)
        }
        runCatching {
            context.startActivity(intent)
        }.onFailure {
            Toast.makeText(context, "Calendar app unavailable — copied event details", Toast.LENGTH_SHORT).show()
            ShareAndClipboardHelper.copyToClipboard(context, "Event", "$title ($date)\n$description")
        }
    }

    fun saveContact(
        context: Context,
        name: String,
        role: String,
        email: String = "",
        phone: String = ""
    ) {
        val intent = Intent(ContactsContract.Intents.Insert.ACTION).apply {
            type = ContactsContract.RawContacts.CONTENT_TYPE
            putExtra(ContactsContract.Intents.Insert.NAME, name)
            putExtra(ContactsContract.Intents.Insert.JOB_TITLE, role)
            putExtra(ContactsContract.Intents.Insert.COMPANY, "Lukulu Recordings")
            if (email.isNotBlank()) putExtra(ContactsContract.Intents.Insert.EMAIL, email)
            if (phone.isNotBlank()) putExtra(ContactsContract.Intents.Insert.PHONE, phone)
        }
        runCatching {
            context.startActivity(intent)
        }.onFailure {
            ShareAndClipboardHelper.copyToClipboard(context, "Contact", "$name • $role • $email $phone")
        }
    }

    fun shareText(context: Context, title: String, text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Share $title"))
        }.onFailure {
            ShareAndClipboardHelper.copyToClipboard(context, title, text)
        }
    }
}
