package com.example.hellocompose.skills

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.telecom.TelecomManager
import androidx.core.content.ContextCompat
import com.example.hellocompose.device.DeviceControl
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private fun calendarSchema(vararg required: String, props: JSONObject.() -> Unit = {}): JSONObject =
    JSONObject().apply {
        put("type", "object")
        put("properties", JSONObject().apply(props))
        put("required", JSONArray().apply { required.forEach { put(it) } })
    }

private fun calendarString(description: String) =
    JSONObject().put("type", "string").put("description", description)

private fun hasPermission(context: Context, permission: String): Boolean =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

private const val CALENDAR_PERMISSION_HINT =
    "Нет доступа к календарю. Разрешите его в настройках «Друг» → Агент → " +
        "«Контакты и календарь»."

private const val CONTACTS_PERMISSION_HINT =
    "Нет доступа к контактам. Разрешите его в настройках «Друг» → Агент → " +
        "«Контакты и календарь»."

private fun writableCalendarId(context: Context): Long? {
    val projection = arrayOf(
        CalendarContract.Calendars._ID,
        CalendarContract.Calendars.CALENDAR_DISPLAY_NAME
    )
    val selection = CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL + " >= " +
        CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR
    return runCatching {
        context.contentResolver.query(
            CalendarContract.Calendars.CONTENT_URI,
            projection,
            selection,
            null,
            CalendarContract.Calendars.IS_PRIMARY + " DESC, " +
                CalendarContract.Calendars._ID + " ASC"
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getLong(0) else null
        }
    }.getOrNull()
}

private fun calendarName(context: Context, id: Long): String = runCatching {
    context.contentResolver.query(
        ContentUris.withAppendedId(CalendarContract.Calendars.CONTENT_URI, id),
        arrayOf(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME),
        null,
        null,
        null
    )?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0).orEmpty() else "" }
}.getOrNull().orEmpty()

private data class ContactNumber(val name: String, val number: String)

private data class ContactRow(
    val name: String,
    val number: String,
    val typeLabel: String
)

private fun queryContactRows(
    context: Context,
    query: String,
    limit: Int = 8
): List<ContactRow> {
    val rows = mutableListOf<ContactRow>()
    val seen = mutableSetOf<String>()
    fun add(name: String, number: String, typeLabel: String) {
        if (number.isBlank()) return
        val key = "$name|${CommunicationRoutes.normalizeNumber(number)}"
        if (!seen.add(key)) return
        rows += ContactRow(name.ifBlank { "Без имени" }, number, typeLabel)
    }

    val filterUri = Uri.withAppendedPath(
        ContactsContract.CommonDataKinds.Phone.CONTENT_FILTER_URI,
        Uri.encode(query)
    )
    val projection = arrayOf(
        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
        ContactsContract.CommonDataKinds.Phone.NUMBER,
        ContactsContract.CommonDataKinds.Phone.TYPE,
        ContactsContract.CommonDataKinds.Phone.LABEL
    )
    context.contentResolver.query(
        filterUri,
        projection,
        null,
        null,
        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC"
    )?.use { cursor ->
        while (cursor.moveToNext() && rows.size < limit) {
            val typeLabel = ContactsContract.CommonDataKinds.Phone.getTypeLabel(
                context.resources,
                cursor.getInt(2),
                cursor.getString(3).orEmpty()
            ).toString()
            add(
                cursor.getString(0).orEmpty(),
                cursor.getString(1).orEmpty().trim(),
                typeLabel
            )
        }
    }

    // Номер мог быть сохранён с кодом страны, пробелами и дефисами.
    val digits = query.filter { it.isDigit() }
    Timber.d("Contacts query=%s filterRows=%d digits=%s", query, rows.size, digits)
    if (rows.isEmpty() && digits.length >= 3) {
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            null,
            null,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC"
        )?.use { cursor ->
            var scanned = 0
            while (cursor.moveToNext() && rows.size < limit) {
                scanned++
                val number = cursor.getString(1).orEmpty().trim()
                if (!CommunicationRoutes.numberMatches(query, number)) continue
                val typeLabel = ContactsContract.CommonDataKinds.Phone.getTypeLabel(
                    context.resources,
                    cursor.getInt(2),
                    cursor.getString(3).orEmpty()
                ).toString()
                add(cursor.getString(0).orEmpty(), number, typeLabel)
            }
            Timber.d("Contacts number fallback scanned=%d matches=%d", scanned, rows.size)
        }
    }
    return rows
}

private fun findContact(context: Context, query: String): ContactNumber? {
    if (!hasPermission(context, Manifest.permission.READ_CONTACTS)) return null
    val row = queryContactRows(context, query, limit = 1).firstOrNull() ?: return null
    return ContactNumber(row.name, row.number)
}

private fun resolveTarget(context: Context, target: String): Any {
    if (CommunicationRoutes.looksLikePhoneNumber(target)) {
        return ContactNumber(target.trim(), CommunicationRoutes.normalizeNumber(target))
    }
    if (!hasPermission(context, Manifest.permission.READ_CONTACTS)) {
        return CONTACTS_PERMISSION_HINT
    }
    return findContact(context, target) ?: "Контакт «$target» не найден."
}

class CalendarListEventsSkill : Skill {
    override val name = "list_events"
    override val category = "Календарь"
    override val description =
        "Показать события календаря на период. По умолчанию — ближайшие 7 дней. " +
            "Нужно разрешение на календарь."
    override val parameters = calendarSchema {
        put("from", calendarString("Начало: ISO 8601 или epoch ms. Необязательно."))
        put("to", calendarString("Конец: ISO 8601 или epoch ms. Необязательно."))
        put("query", calendarString("Фильтр по названию или месту. Необязательно."))
    }

    override fun execute(args: JSONObject): String {
        val context = DeviceControl.context()
        if (!hasPermission(context, Manifest.permission.READ_CALENDAR)) {
            return CALENDAR_PERMISSION_HINT
        }
        val now = System.currentTimeMillis()
        val from = DateTimeParsing.parse(args.optString("from")) ?: now
        val to = DateTimeParsing.parse(args.optString("to"))
            ?: (from + 7 * 86_400_000L)
        val safeTo = if (to > from) to else from + 86_400_000L
        val filter = args.optString("query").trim()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
            .appendPath(from.toString())
            .appendPath(safeTo.toString())
            .build()
        val projection = arrayOf(
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.EVENT_LOCATION,
            CalendarContract.Instances.CALENDAR_DISPLAY_NAME,
            CalendarContract.Instances.ALL_DAY
        )
        val rows = runCatching {
            context.contentResolver.query(
                uri,
                projection,
                null,
                null,
                CalendarContract.Instances.BEGIN + " ASC"
            )?.use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        val title = cursor.getString(0).orEmpty().ifBlank { "Без названия" }
                        val location = cursor.getString(3).orEmpty()
                        if (filter.isNotBlank() &&
                            !title.contains(filter, true) &&
                            !location.contains(filter, true)
                        ) {
                            continue
                        }
                        add(
                            EventRow(
                                title = title,
                                begin = cursor.getLong(1),
                                end = cursor.getLong(2),
                                location = location,
                                calendar = cursor.getString(4).orEmpty(),
                                allDay = cursor.getInt(5) != 0
                            )
                        )
                        if (size >= 12) break
                    }
                }
            }
        }.getOrElse { return "Не удалось прочитать календарь: ${it.message}" }.orEmpty()

        if (rows.isEmpty()) return "Событий за этот период нет."
        val date = SimpleDateFormat("dd.MM", Locale.getDefault())
        val time = SimpleDateFormat("HH:mm", Locale.getDefault())
        return rows.joinToString("\n") { row ->
            buildString {
                if (row.allDay) {
                    append(date.format(Date(row.begin)))
                    append(" · весь день")
                } else {
                    append(date.format(Date(row.begin)))
                    append(' ')
                    append(time.format(Date(row.begin)))
                    append('–')
                    append(time.format(Date(row.end)))
                }
                append(" · ")
                append(row.title)
                if (row.location.isNotBlank()) {
                    append(" @ ")
                    append(row.location)
                }
                if (row.calendar.isNotBlank()) {
                    append(" [")
                    append(row.calendar)
                    append(']')
                }
            }
        }
    }

    private data class EventRow(
        val title: String,
        val begin: Long,
        val end: Long,
        val location: String,
        val calendar: String,
        val allDay: Boolean
    )
}

class CalendarCreateEventSkill : Skill {
    override val name = "create_event"
    override val category = "Календарь"
    override val description =
        "Создать событие в календаре. Время — ISO 8601 с часовым поясом или epoch ms. " +
            "Нужны разрешения на чтение и запись календаря."
    override val parameters = calendarSchema("title", "start") {
        put("title", calendarString("Название события"))
        put("start", calendarString("Начало: ISO 8601 или epoch ms"))
        put("end", calendarString("Конец: ISO 8601 или epoch ms. Необязательно."))
        put("location", calendarString("Место. Необязательно."))
        put("description", calendarString("Описание. Необязательно."))
    }

    override fun execute(args: JSONObject): String {
        val context = DeviceControl.context()
        if (!hasPermission(context, Manifest.permission.READ_CALENDAR) ||
            !hasPermission(context, Manifest.permission.WRITE_CALENDAR)
        ) {
            return CALENDAR_PERMISSION_HINT
        }
        val title = args.optString("title").trim()
        if (title.isEmpty()) return "Ошибка: пустое название события."
        val start = DateTimeParsing.parse(args.optString("start"))
            ?: return "Ошибка: не понял начало события."
        val end = CalendarTimes.endOrHour(
            start,
            DateTimeParsing.parse(args.optString("end"))
        )
        val calendarId = writableCalendarId(context)
            ?: return "Не нашёл календарь, в который можно писать."
        val values = ContentValues().apply {
            put(CalendarContract.Events.CALENDAR_ID, calendarId)
            put(CalendarContract.Events.TITLE, title)
            put(CalendarContract.Events.DTSTART, start)
            put(CalendarContract.Events.DTEND, end)
            put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
            args.optString("location").trim().takeIf { it.isNotEmpty() }?.let {
                put(CalendarContract.Events.EVENT_LOCATION, it)
            }
            args.optString("description").trim().takeIf { it.isNotEmpty() }?.let {
                put(CalendarContract.Events.DESCRIPTION, it)
            }
        }
        val uri = runCatching {
            context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
        }.getOrElse { return "Не удалось создать событие: ${it.message}" }
            ?: return "Не удалось создать событие: календарь не принял запись."
        val id = ContentUris.parseId(uri)
        val formatter = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
        val name = calendarName(context, calendarId)
        return buildString {
            append("Событие создано: ")
            append(title)
            append(" · ")
            append(formatter.format(Date(start)))
            append("–")
            append(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(end)))
            if (name.isNotBlank()) {
                append(" · ")
                append(name)
            }
            append(" (id=$id)")
        }
    }
}

class ContactsSearchSkill : Skill {
    override val name = "search_contacts"
    override val category = "Контакты"
    override val description =
        "Найти контакт по имени или номеру и показать телефоны. Нужно разрешение на контакты."
    override val parameters = calendarSchema("query") {
        put("query", calendarString("Имя или номер"))
    }

    override fun execute(args: JSONObject): String {
        val context = DeviceControl.context()
        if (!hasPermission(context, Manifest.permission.READ_CONTACTS)) {
            return CONTACTS_PERMISSION_HINT
        }
        val query = args.optString("query").trim()
        if (query.isEmpty()) return "Ошибка: пустой запрос."
        val rows = runCatching {
            queryContactRows(context, query, limit = 8)
        }.getOrElse { return "Не удалось прочитать контакты: ${it.message}" }
        return if (rows.isEmpty()) {
            "Контакты не найдены."
        } else {
            rows.joinToString("\n") { row ->
                buildString {
                    append(row.name)
                    append(" — ")
                    append(row.number)
                    if (row.typeLabel.isNotBlank()) {
                        append(" (")
                        append(row.typeLabel)
                        append(')')
                    }
                }
            }
        }
    }
}

class CallContactSkill : Skill {
    override val name = "call_contact"
    override val category = "Связь"
    override val description =
        "Позвонить контакту или номеру. При разрешении CALL_PHONE звонит сразу, " +
            "иначе открывает набор номера. Вызывай только по явной просьбе."
    override val parameters = calendarSchema("target") {
        put("target", calendarString("Имя контакта или номер телефона"))
    }

    override fun execute(args: JSONObject): String {
        val context = DeviceControl.context()
        val target = args.optString("target").trim()
        if (target.isEmpty()) return "Ошибка: не указан контакт или номер."
        val resolved = resolveTarget(context, target)
        if (resolved is String) return resolved
        val contact = resolved as ContactNumber
        val canCall = hasPermission(context, Manifest.permission.CALL_PHONE)
        val telUri = Uri.parse(CommunicationRoutes.telUri(contact.number))
        if (canCall) {
            val telecom = context.getSystemService(TelecomManager::class.java)
            val placed = telecom != null && runCatching {
                telecom.placeCall(telUri, Bundle())
            }.isSuccess
            if (placed) return "Звоню: ${contact.name} (${contact.number})."
            val intent = Intent(Intent.ACTION_CALL, telUri)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return runCatching {
                context.startActivity(intent)
                "Звоню: ${contact.name} (${contact.number})."
            }.getOrElse { "Не удалось позвонить: ${it.message}" }
        }
        val intent = Intent(Intent.ACTION_DIAL, telUri)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            "Открываю набор: ${contact.name} (${contact.number}). " +
                "Для прямого звонка разрешите «Телефон» в настройках."
        }.getOrElse { "Не удалось открыть набор: ${it.message}" }
    }
}

class SendSmsSkill : Skill {
    override val name = "send_sms"
    override val category = "Связь"
    override val description =
        "Отправить SMS контакту или номеру. При разрешении SEND_SMS отправляет сразу, " +
            "иначе открывает SMS-приложение с готовым текстом. Только по явной просьбе."
    override val parameters = calendarSchema("to", "text") {
        put("to", calendarString("Имя контакта или номер"))
        put("text", calendarString("Текст сообщения"))
    }

    override fun execute(args: JSONObject): String {
        val context = DeviceControl.context()
        val target = args.optString("to").trim()
        val text = args.optString("text").trim()
        if (target.isEmpty()) return "Ошибка: не указан получатель."
        if (text.isEmpty()) return "Ошибка: пустой текст SMS."
        val resolved = resolveTarget(context, target)
        if (resolved is String) return resolved
        val contact = resolved as ContactNumber
        val canSend = hasPermission(context, Manifest.permission.SEND_SMS)
        if (canSend) {
            return runCatching {
                val sms = android.telephony.SmsManager.getDefault()
                val parts = sms.divideMessage(text)
                if (parts.size > 1) {
                    sms.sendMultipartTextMessage(contact.number, null, parts, null, null)
                } else {
                    sms.sendTextMessage(contact.number, null, text, null, null)
                }
                "SMS отправлено: ${contact.name} (${contact.number})."
            }.getOrElse { "Не удалось отправить SMS: ${it.message}" }
        }
        val intent = Intent(
            Intent.ACTION_SENDTO,
            Uri.parse(CommunicationRoutes.smsUri(contact.number))
        ).apply {
            putExtra("sms_body", text)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            "Открываю SMS для ${contact.name} (${contact.number}). " +
                "Текст подставлен; отправьте вручную или разрешите SMS в настройках."
        }.getOrElse { "Не удалось открыть SMS: ${it.message}" }
    }
}
