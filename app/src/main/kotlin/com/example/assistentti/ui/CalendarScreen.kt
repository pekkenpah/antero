package com.example.assistentti.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.assistentti.data.AssistantRepository
import com.example.assistentti.data.Event
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** Calendar -> "yyyy-MM-dd"-merkkijono. %04d/%02d = nollatäytteinen numeromuoto.
 *  Huomaa: kalenterin kuukausi on 0-indeksoitu -> + 1. */
private fun isoOf(cal: Calendar): String =
    String.format("%04d-%02d-%02d", cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))

/** Kuukauden nimi suomeksi, esim. "Joulukuu 2026". */
private fun monthTitle(year: Int, month: Int): String {
    return runCatching {
        val cal = Calendar.getInstance()
        cal.set(year, month, 1)
        val sdf = SimpleDateFormat("MMMM yyyy", Locale.forLanguageTag("fi-FI"))
        sdf.format(cal.time).replaceFirstChar { it.uppercase() }
    }.getOrDefault("$year-${month + 1}")
}

/**
 * Kalenterivälilehden sisältö: kuukausiruuudukko + valitun päivän merkinnät.
 *
 * "Controlled component" -tyyli: kaikki tila tuodaan ulkopuolelta
 * (valittu päivä) ja viedään ylöspäin callbackeilla (onDaySelected,
 * onEdit, onDelete). Näin AssistantApp pysyy tilan omistajana.
 */
@Composable
fun CalendarContent(
    events: List<Event>,
    selectedYear: Int,
    selectedMonth: Int,
    selectedDay: Int,
    onDaySelected: (Int, Int, Int) -> Unit,
    onEdit: (Event) -> Unit,
    onDelete: (Event) -> Unit,
    modifier: Modifier = Modifier
) {
    val today = remember { Calendar.getInstance() }
    val todayIso = remember { isoOf(today) }

    // Näytettävä kuukausi ruudukossa (alkaa valitusta päivästä)
    var viewYear by rememberSaveable { mutableIntStateOf(selectedYear) }
    var viewMonth by rememberSaveable { mutableIntStateOf(selectedMonth) }

    // remember(events): lasketaan uudelleen vain kun events muuttuu.
    // groupBy { it.date } ryhmittelee merkinnät päivän mukaan
    // -> Map<String, List<Event>>, josta valitun päivän lista löytyy nopeasti.
    val eventsByDate = remember(events) { events.groupBy { it.date } }
    val selectedIso = String.format("%04d-%02d-%02d", selectedYear, selectedMonth + 1, selectedDay)
    val selectedEvents = eventsByDate[selectedIso].orEmpty()

    // Paikallinen apufunktio: Kotlin sallii funktiot myös funktion sisällä.
    // Nämä ovat "closureja" — ne näkevät viewYear/viewMonth-muuttujat.
    fun shiftMonth(delta: Int) {
        val c = Calendar.getInstance()
        c.set(viewYear, viewMonth, 1)
        c.add(Calendar.MONTH, delta)
        viewYear = c.get(Calendar.YEAR)
        viewMonth = c.get(Calendar.MONTH)
    }

    // Siirtyy takaisin tähän päivään: vaihtaa sekä näytettävän kuukauden
    // että valitun päivän.
    fun goToday() {
        viewYear = today.get(Calendar.YEAR)
        viewMonth = today.get(Calendar.MONTH)
        onDaySelected(
            today.get(Calendar.YEAR),
            today.get(Calendar.MONTH),
            today.get(Calendar.DAY_OF_MONTH)
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 8.dp, top = 4.dp, end = 8.dp, bottom = 96.dp)
    ) {
        // Kuukauden otsikko + navigointi
        item(key = "month_header") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = { shiftMonth(-1) }) {
                    Text("\u2039", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                }
                Text(
                    text = monthTitle(viewYear, viewMonth),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { goToday() }) { Text("Tänään", fontSize = 13.sp) }
                TextButton(onClick = { shiftMonth(1) }) {
                    Text("\u203A", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Viikonpäiväotsikot (maanantai first)
        item(key = "weekday_header") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp)
            ) {
                listOf("Ma", "Ti", "Ke", "To", "Pe", "La", "Su").forEach { name ->
                    Text(
                        name,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Päiväruudukko
        item(key = "day_grid") {
            val first = Calendar.getInstance().apply { set(viewYear, viewMonth, 1) }
            val dow = first.get(Calendar.DAY_OF_WEEK)   // 1 = su, 2 = ma, ... 7 = la
            val leading = (dow + 5) % 7                  // indeksi maanantai-first-ruudukossa
            val daysInMonth = first.getActualMaximum(Calendar.DAY_OF_MONTH)
            val rows = (leading + daysInMonth + 6) / 7

            for (row in 0 until rows) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    repeat(7) { col ->
                        val day = row * 7 + col - leading + 1
                        if (day in 1..daysInMonth) {
                            val iso = String.format("%04d-%02d-%02d", viewYear, viewMonth + 1, day)
                            DayCell(
                                day = day,
                                isSelected = iso == selectedIso,
                                isToday = iso == todayIso,
                                hasEvents = eventsByDate.containsKey(iso),
                                onClick = { onDaySelected(viewYear, viewMonth, day) },
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            Spacer(modifier = Modifier.weight(1f).height(44.dp))
                        }
                    }
                }
            }
        }

        // Valitun päivän merkinnät
        item(key = "day_header") {
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            Text(
                text = AssistantRepository.formatDateFi(selectedIso),
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
            )
        }

        if (events.isEmpty()) {
            item(key = "empty_hint") {
                Text(
                    text = "Kalenteria ei ole vielä täytetty.\nLisää merkintöjä + -painikkeella.",
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                )
            }
        } else if (selectedEvents.isEmpty()) {
            item(key = "no_events") {
                Text(
                    text = "Ei merkintöjä tälle päivälle.",
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                )
            }
        } else {
            items(selectedEvents, key = { it.id }) { event ->
                EventCard(event = event, onEdit = { onEdit(event) }, onDelete = { onDelete(event) })
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

/** Yksi päivä kalenteriruudukossa. */
@Composable
private fun DayCell(
    day: Int,
    isSelected: Boolean,
    isToday: Boolean,
    hasEvents: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .height(44.dp)
            .padding(2.dp)
            .clip(CircleShape)
            .background(
                when {
                    isSelected -> colors.primary
                    isToday -> colors.secondaryContainer
                    else -> Color.Transparent
                }
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = day.toString(),
                fontSize = 14.sp,
                fontWeight = if (isToday && !isSelected) FontWeight.Bold else FontWeight.Normal,
                color = when {
                    isSelected -> colors.onPrimary
                    isToday -> colors.onSecondaryContainer
                    else -> colors.onSurface
                }
            )
            if (hasEvents) {
                Spacer(Modifier.height(2.dp))
                Box(
                    modifier = Modifier
                        .height(5.dp)
                        .width(5.dp)
                        .clip(CircleShape)
                        .background(if (isSelected) colors.onPrimary else colors.primary)
                )
            }
        }
    }
}

/** Yksi merkintä listassa: otsikko, aikarivi, muistutus, muokkaus-/poisto-toiminnot.
 *  Callbackit (onEdit/onDelete) annetaan yläkritasta — komponentti ei
 *  tiedä, mitä napautukselle tehdään. */
@Composable
fun EventCard(event: Event, onEdit: () -> Unit, onDelete: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(event.title, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Spacer(Modifier.height(2.dp))
                Text(
                    text = timeLine(event),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.primary
                )
                if (event.note.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(event.note, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (event.alarmType != "none") {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (event.alarmType == "vibrate") "\uD83D\uDD73 Hälytys: värinä"
                               else "\uD83D\uDD0A Hälytys: ääni",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            TextButton(onClick = onEdit) {
                Text("\u270F\uFE0F", fontSize = 18.sp)
            }
            TextButton(onClick = onDelete) {
                Text("\uD83D\uDDD1", fontSize = 18.sp)
            }
        }
    }
}

/** Aikarivi: "09:00" tai kestolla "09:00\u201310:30  \u2022  Kesto: 1 t 30 min". */
private fun timeLine(event: Event): String {
    if (event.durationMinutes <= 0) return event.time
    val end = AssistantRepository.endTimeFrom(event.time, event.durationMinutes)
    return if (end != null) {
        "${event.time}\u2013$end  \u2022  Kesto: ${AssistantRepository.formatDurationFi(event.durationMinutes)}"
    } else {
        event.time
    }
}

/** True, jos valittu päivä + aika on jo menneisyydessä. */
private fun isTimePast(year: Int, month: Int, day: Int, hour: Int, minute: Int): Boolean {
    // apply { } asettaa objektin ominaisuudet ja palauttaa objektin itsensä —
    // kätevää, kun asetuksia on monta peräkkäin.
    val target = Calendar.getInstance().apply {
        set(year, month, day, hour, minute, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return target.timeInMillis <= System.currentTimeMillis()
}

/**
 * Merkinnän lisäys-/muokkausdialogi.
 *
 * existing = null -> uusi merkintä; muuten muokataan olemassa olevaa
 * (dialogi alkaa täytettyinä arvoilla). defaultYear/Month/Day ovat
 * kalenterista valittu päivä, joten uuden merkinnän oletuspäivä on
 * valittu päivä — ei aina "tänään".
 *
 * onConfirm on funktiotyyppinen parametri, joka palauttaa kaikki kentät.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddEventDialog(
    defaultYear: Int,
    defaultMonth: Int,
    defaultDay: Int,
    existing: Event? = null,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, String, Int, String, Int) -> Unit
) {
    val context = LocalContext.current
    var title by remember { mutableStateOf(existing?.title ?: "") }
    var note by remember { mutableStateOf(existing?.note ?: "") }

    // Oletukset (tai muokattavan merkinnän arvot): päivä kalenterin valitusta
    // päivästä, aika nykyaikaisesta hetkestä
    val now = remember { Calendar.getInstance() }
    val initDate = existing?.date?.split("-")
    val initTime = existing?.time?.split(":")
    val presetDurations = listOf(15, 30, 60, 120, 180)
    val initDuration = existing?.durationMinutes ?: 0
    var year by remember { mutableIntStateOf(initDate?.getOrNull(0)?.toIntOrNull() ?: defaultYear) }
    var month by remember { mutableIntStateOf((initDate?.getOrNull(1)?.toIntOrNull() ?: (defaultMonth + 1)) - 1) }
    var day by remember { mutableIntStateOf(initDate?.getOrNull(2)?.toIntOrNull() ?: defaultDay) }
    var hour by remember { mutableIntStateOf(initTime?.getOrNull(0)?.toIntOrNull() ?: now.get(Calendar.HOUR_OF_DAY)) }
    var minute by remember { mutableIntStateOf(initTime?.getOrNull(1)?.toIntOrNull() ?: now.get(Calendar.MINUTE)) }

    // Kesto: 0 = ei kesto; presetin ulkopuolinen kesto näytetään "Muu"-kohtana
    var customDuration by remember { mutableStateOf(initDuration != 0 && initDuration !in presetDurations) }
    var durationMinutes by remember { mutableIntStateOf(if (customDuration) 0 else initDuration) }
    var customMinutes by remember { mutableStateOf(if (customDuration) initDuration.toString() else "") }

    // Hälytys: "none" = ei hälytystä, "vibrate" = värinä, "sound" = ääni
    var alarmType by remember { mutableStateOf(existing?.alarmType ?: "none") }

    // Esilmoitus: pelkkä notifikaatio 10 min ennen merkintaa
    var preAlert by remember { mutableStateOf((existing?.preAlertMinutes ?: 0) > 0) }

    val dateLabel = AssistantRepository.formatDateFi(
        String.format("%04d-%02d-%02d", year, month + 1, day)
    )
    val timeLabel = String.format("%02d:%02d", hour, minute)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Uusi merkintä" else "Muokkaa merkintää") },
        text = {
            Column {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Otsikko") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        DatePickerDialog(
                            context,
                            { _, y, m, d -> year = y; month = m; day = d },
                            year, month, day
                        ).show()
                    }) { Text(dateLabel) }
                    OutlinedButton(onClick = {
                        TimePickerDialog(
                            context,
                            { _, h, min -> hour = h; minute = min },
                            hour, minute, true
                        ).show()
                    }) { Text(timeLabel) }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    "Kesto",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val options = listOf(
                        "Ei" to 0, "15 min" to 15, "30 min" to 30,
                        "1 t" to 60, "2 t" to 120, "3 t" to 180
                    )
                    options.forEach { (label, mins) ->
                        FilterChip(
                            selected = !customDuration && durationMinutes == mins,
                            onClick = {
                                customDuration = false
                                durationMinutes = mins
                            },
                            label = { Text(label) }
                        )
                    }
                    FilterChip(
                        selected = customDuration,
                        onClick = { customDuration = true },
                        label = { Text("Muu\u2026") }
                    )
                }
                if (customDuration) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = customMinutes,
                        onValueChange = { input -> customMinutes = input.filter { c -> c.isDigit() } },
                        label = { Text("Kesto (minuutteina)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    "Hälytys (tärkeä muistutus)",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Ei" to "none", "Värinä" to "vibrate", "Ääni" to "sound")
                        .forEach { (label, type) ->
                            FilterChip(
                                selected = alarmType == type,
                                onClick = { alarmType = type },
                                label = { Text(label) }
                            )
                        }
                }
                if (alarmType != "none" && isTimePast(year, month, day, hour, minute)) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Aika on menneisyydessä — hälytystä ei aseteta.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    "Esilmoitus",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Ilmoitus 10 min ennen", fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Switch(checked = preAlert, onCheckedChange = { preAlert = it })
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Lisätiedot (valinnainen)") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val dateIso = String.format("%04d-%02d-%02d", year, month + 1, day)
                    val timeIso = String.format("%02d:%02d", hour, minute)
                    val mins = if (customDuration) (customMinutes.toIntOrNull() ?: 0) else durationMinutes
                    onConfirm(title, dateIso, timeIso, note, mins, alarmType, if (preAlert) 10 else 0)
                },
                enabled = title.isNotBlank()
            ) { Text("Tallenna") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Peruuta") }
        }
    )
}
