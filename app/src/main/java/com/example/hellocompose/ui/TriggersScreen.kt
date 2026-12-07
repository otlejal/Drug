package com.example.hellocompose.ui

import android.Manifest
import android.app.TimePickerDialog
import android.content.Intent
import android.location.Location
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hellocompose.data.JarvisSettings
import com.example.hellocompose.reminders.ReminderPermissions
import com.example.hellocompose.triggers.GeoPlace
import com.example.hellocompose.triggers.GeoPlaceRepository
import com.example.hellocompose.triggers.BluetoothPermission
import com.example.hellocompose.triggers.LocationTrigger
import com.example.hellocompose.triggers.QuietHours
import com.example.hellocompose.triggers.TriggerFire
import com.example.hellocompose.triggers.TriggerLog
import com.example.hellocompose.triggers.TriggerScheduler
import com.example.hellocompose.ui.components.OcCard
import com.example.hellocompose.ui.components.OcDivider
import com.example.hellocompose.ui.components.OcSectionHeader
import com.example.hellocompose.ui.components.OcSwitchRow
import com.example.hellocompose.ui.components.OcTopBar
import com.example.hellocompose.ui.theme.OcSpacing
import com.example.hellocompose.ui.theme.OcTheme
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Отдельная страница: правила триггеров, места, тихие часы и журнал срабатываний. */
@Composable
fun TriggersScreen(
    settings: JarvisSettings,
    onSettingsChange: (JarvisSettings) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val places by GeoPlaceRepository.places.collectAsStateWithLifecycle()
    val fires by TriggerLog.fires.collectAsStateWithLifecycle()
    var permissionTick by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<GeoPlace?>(null) }
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<GeoPlace?>(null) }
    var placeMessage by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        GeoPlaceRepository.init(context)
        TriggerLog.init(context)
    }

    val notifications = remember(permissionTick) { ReminderPermissions.notificationsGranted(context) }
    val locationGranted = remember(permissionTick) { LocationTrigger.hasPermission(context) }
    val backgroundLocation = remember(permissionTick) {
        LocationTrigger.hasBackgroundPermission(context)
    }
    val bluetoothGranted = remember(permissionTick) { BluetoothPermission.granted(context) }
    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { permissionTick++ }
    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissionTick++ }
    val bluetoothLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { permissionTick++ }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        OcTopBar(
            title = "Триггеры",
            subtitle = "Задачи, календарь, места и Bluetooth",
            onBack = onBack
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize().testTag("triggers_list"),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(OcSpacing.gutter),
            verticalArrangement = Arrangement.spacedBy(OcSpacing.sm)
        ) {
            item { MainSwitch(settings, onSettingsChange, context) }

            if (!notifications) {
                item {
                    PermissionCard(
                        title = "Уведомления выключены",
                        text = "Триггеры сработают, но уведомление не покажется.",
                        action = "Разрешить",
                        onAction = { notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                    )
                }
            }

            item { OcSectionHeader("Правила") }
            item {
                OcCard {
                    Column {
                        OcSwitchRow(
                            title = "Просроченные задачи",
                            subtitle = "Один раз в сутки на задачу, пока её не закрыть",
                            checked = settings.triggerOverdueTasks,
                            onCheckedChange = {
                                onSettingsChange(settings.copy(triggerOverdueTasks = it))
                            }
                        )
                        OcDivider()
                        OcSwitchRow(
                            title = "Событие календаря за 15 минут",
                            subtitle = if (settings.triggerCalendarSoon && !settings.triggerNearbyPlaces) {
                                "Нужен доступ к календарю"
                            } else {
                                "До начала события"
                            },
                            checked = settings.triggerCalendarSoon,
                            onCheckedChange = {
                                onSettingsChange(settings.copy(triggerCalendarSoon = it))
                            }
                        )
                        OcDivider()
                        OcSwitchRow(
                            title = "GPS: рядом с местом",
                            subtitle = "Напомнить, когда вы в радиусе сохранённого места",
                            checked = settings.triggerNearbyPlaces,
                            onCheckedChange = {
                                onSettingsChange(settings.copy(triggerNearbyPlaces = it))
                                if (it && !locationGranted) {
                                    locationLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.ACCESS_FINE_LOCATION,
                                            Manifest.permission.ACCESS_COARSE_LOCATION
                                        )
                                    )
                                }
                            }
                        )
                        OcDivider()
                        OcSwitchRow(
                            title = "Bluetooth: подключение",
                            subtitle = "Уведомить, когда к телефону подключится устройство",
                            checked = settings.triggerBluetooth,
                            onCheckedChange = { checked ->
                                onSettingsChange(settings.copy(triggerBluetooth = checked))
                                if (checked && Build.VERSION.SDK_INT >= 31 && !bluetoothGranted) {
                                    bluetoothLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                                }
                            }
                        )
                        if (settings.triggerBluetooth) {
                            OutlinedTextField(
                                value = settings.triggerBluetoothName,
                                onValueChange = {
                                    onSettingsChange(settings.copy(triggerBluetoothName = it))
                                },
                                label = { Text("Только устройство (часть имени)") },
                                placeholder = { Text("пусто — любое устройство") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        start = OcSpacing.lg,
                                        end = OcSpacing.lg,
                                        bottom = OcSpacing.md
                                    )
                                    .testTag("bluetooth_name_filter")
                            )
                        }
                        OcDivider()
                        OcSwitchRow(
                            title = "В машине",
                            subtitle = "Автомобильный док или Bluetooth-аудио машины",
                            checked = settings.triggerCar,
                            onCheckedChange = { checked ->
                                onSettingsChange(settings.copy(triggerCar = checked))
                                if (checked && Build.VERSION.SDK_INT >= 31 && !bluetoothGranted) {
                                    bluetoothLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                                }
                            }
                        )
                    }
                }
            }

            if ((settings.triggerBluetooth || settings.triggerCar) &&
                Build.VERSION.SDK_INT >= 31 && !bluetoothGranted
            ) {
                item {
                    PermissionCard(
                        title = "Нет доступа к Bluetooth",
                        text = "Нужен доступ, чтобы показывать название подключённого устройства. " +
                            "Без него триггеры Bluetooth не сработают.",
                        action = "Разрешить",
                        onAction = {
                            bluetoothLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                        }
                    )
                }
            }

            if (settings.triggerNearbyPlaces) {
                item {
                    when {
                        !locationGranted -> PermissionCard(
                            title = "Нет доступа к геолокации",
                            text = "Разрешите геолокацию, иначе GPS-триггеры не смогут проверить места.",
                            action = "Разрешить",
                            onAction = {
                                locationLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            }
                        )

                        !backgroundLocation -> PermissionCard(
                            title = "Геолокация только при открытом приложении",
                            text = "Чтобы проверять места в фоне, разрешите «Всегда» в настройках " +
                                "приложения. Иначе триггер сработает, когда приложение открыто.",
                            action = "Настройки",
                            onAction = { LocationTrigger.openLocationSettings(context) }
                        )
                    }
                }
            }

            item { OcSectionHeader("Тихие часы") }
            item {
                OcCard {
                    Column {
                        OcSwitchRow(
                            title = "Не беспокоить",
                            subtitle = "Триггеры и утренняя сводка не приходят в это время",
                            checked = settings.quietHoursEnabled,
                            onCheckedChange = {
                                onSettingsChange(settings.copy(quietHoursEnabled = it))
                            }
                        )
                        if (settings.quietHoursEnabled) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(OcSpacing.lg),
                                horizontalArrangement = Arrangement.spacedBy(OcSpacing.sm)
                            ) {
                                TimeButton(
                                    label = "С ${formatMinute(settings.quietStartMinute)}",
                                    value = settings.quietStartMinute,
                                    modifier = Modifier.weight(1f)
                                ) { minute ->
                                    onSettingsChange(settings.copy(quietStartMinute = minute))
                                }
                                TimeButton(
                                    label = "До ${formatMinute(settings.quietEndMinute)}",
                                    value = settings.quietEndMinute,
                                    modifier = Modifier.weight(1f)
                                ) { minute ->
                                    onSettingsChange(settings.copy(quietEndMinute = minute))
                                }
                            }
                            Text(
                                text = if (QuietHours.isQuiet(settings)) "Сейчас тихие часы."
                                else "Сейчас уведомления разрешены.",
                                style = MaterialTheme.typography.bodySmall,
                                color = OcTheme.colors.textMuted,
                                modifier = Modifier.padding(
                                    start = OcSpacing.lg,
                                    end = OcSpacing.lg,
                                    bottom = OcSpacing.md
                                )
                            )
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OcSectionHeader("Места", modifier = Modifier.weight(1f))
                    TextButton(
                        onClick = {
                            if (locationGranted) {
                                adding = true
                            } else {
                                locationLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            }
                        },
                        modifier = Modifier.testTag("add_place")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Добавить")
                    }
                }
            }
            if (places.isEmpty()) {
                item {
                    Text(
                        "Пока нет мест. Добавьте дом, работу или магазин — и приложение " +
                            "напомнит, когда вы окажетесь рядом.",
                        style = MaterialTheme.typography.bodySmall,
                        color = OcTheme.colors.textMuted,
                        modifier = Modifier.padding(horizontal = OcSpacing.sm)
                    )
                }
            }
            items(places, key = { it.id }) { place ->
                PlaceCard(
                    place = place,
                    onEdit = { editing = place },
                    onDelete = { deleting = place }
                )
            }
            if (placeMessage.isNotBlank()) {
                item {
                    Text(
                        placeMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = OcTheme.colors.danger,
                        modifier = Modifier.padding(horizontal = OcSpacing.sm)
                    )
                }
            }

            item { OcSectionHeader("Проверка") }
            item {
                OcCard {
                    Row(
                        modifier = Modifier.padding(OcSpacing.lg),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Проверить сейчас", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "Проверит задачи, календарь и места без ожидания 15 минут.",
                                style = MaterialTheme.typography.bodySmall,
                                color = OcTheme.colors.textMuted
                            )
                        }
                        OutlinedButton(
                            onClick = { TriggerScheduler.runNow(context) },
                            modifier = Modifier.testTag("triggers_run_now")
                        ) { Text("Проверить") }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OcSectionHeader("Последние срабатывания", modifier = Modifier.weight(1f))
                    if (fires.isNotEmpty()) {
                        TextButton(onClick = { TriggerLog.clear(context) }) { Text("Очистить") }
                    }
                }
            }
            if (fires.isEmpty()) {
                item {
                    Text(
                        "Пока пусто. Здесь появятся задачи, события и места, которые сработали.",
                        style = MaterialTheme.typography.bodySmall,
                        color = OcTheme.colors.textMuted,
                        modifier = Modifier.padding(horizontal = OcSpacing.sm)
                    )
                }
            }
            items(fires.take(20), key = { it.key + it.at }) { fire ->
                FireCard(fire)
            }
        }
    }

    if (adding || editing != null) {
        PlaceDialog(
            initial = editing,
            onDismiss = { adding = false; editing = null },
            onSave = { place ->
                if (editing == null) GeoPlaceRepository.add(place)
                else GeoPlaceRepository.update(place)
                adding = false
                editing = null
                placeMessage = ""
                TriggerScheduler.runNow(context)
            },
            onUseCurrent = { result ->
                scope.launch {
                    val location = LocationTrigger.currentLocation(context)
                    if (location == null) {
                        placeMessage = "Не удалось получить геопозицию. Проверьте разрешение и GPS."
                        result(null)
                    } else {
                        result(location)
                    }
                }
            }
        )
    }

    deleting?.let { place ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Удалить место?") },
            text = { Text("«${place.name}» больше не будет триггером.") },
            confirmButton = {
                TextButton(onClick = {
                    GeoPlaceRepository.delete(place.id)
                    deleting = null
                }) { Text("Удалить", color = OcTheme.colors.danger) }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) { Text("Отмена") }
            }
        )
    }
}

private fun formatMinute(minute: Int): String =
    "%02d:%02d".format(minute / 60, minute % 60)

@Composable
private fun MainSwitch(
    settings: JarvisSettings,
    onSettingsChange: (JarvisSettings) -> Unit,
    context: android.content.Context
) {
    OcCard {
        OcSwitchRow(
            title = "Событийные триггеры",
            subtitle = "Проверка каждые 15 минут. Если выключить — уведомления не приходят.",
            checked = settings.triggersEnabled,
            onCheckedChange = {
                onSettingsChange(settings.copy(triggersEnabled = it))
                TriggerScheduler.sync(context, it)
            }
        )
    }
}

@Composable
private fun PermissionCard(
    title: String,
    text: String,
    action: String,
    onAction: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = OcTheme.colors.layer01),
        shape = MaterialTheme.shapes.large
    ) {
        Row(
            modifier = Modifier.padding(OcSpacing.lg),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.Notifications,
                contentDescription = null,
                tint = OcTheme.colors.warning,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(OcSpacing.md))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyMedium)
                Text(text, style = MaterialTheme.typography.bodySmall, color = OcTheme.colors.textMuted)
            }
            TextButton(onClick = onAction) { Text(action) }
        }
    }
}

@Composable
private fun TimeButton(
    label: String,
    value: Int,
    modifier: Modifier = Modifier,
    onPick: (Int) -> Unit
) {
    val context = LocalContext.current
    OutlinedButton(
        onClick = {
            TimePickerDialog(
                context,
                { _, hour, minute -> onPick(hour * 60 + minute) },
                value / 60,
                value % 60,
                true
            ).show()
        },
        modifier = modifier
    ) { Text(label) }
}

@Composable
private fun PlaceCard(
    place: GeoPlace,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    OcCard {
        Row(
            modifier = Modifier.padding(start = OcSpacing.lg, top = OcSpacing.md, bottom = OcSpacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.LocationOn,
                contentDescription = null,
                tint = OcTheme.colors.textAccent,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(OcSpacing.md))
            Column(Modifier.weight(1f)) {
                Text(place.name, style = MaterialTheme.typography.bodyMedium)
                Text(
                    "%.5f, %.5f · %d м".format(
                        Locale.US,
                        place.latitude,
                        place.longitude,
                        place.radiusMeters
                    ),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = OcTheme.colors.textFaint
                )
            }
            IconButton(onClick = onEdit) {
                Icon(Icons.Default.Edit, contentDescription = "Изменить", tint = OcTheme.colors.iconMuted)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = "Удалить", tint = OcTheme.colors.danger)
            }
        }
    }
}

@Composable
private fun FireCard(fire: TriggerFire) {
    val formatter = remember { SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()) }
    OcCard {
        Column(Modifier.padding(OcSpacing.lg)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    fire.title,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    formatter.format(Date(fire.at)),
                    style = MaterialTheme.typography.labelSmall,
                    color = OcTheme.colors.textFaint
                )
            }
            Text(
                fire.body,
                style = MaterialTheme.typography.bodySmall,
                color = OcTheme.colors.textMuted,
                maxLines = 2
            )
        }
    }
}

@Composable
private fun PlaceDialog(
    initial: GeoPlace?,
    onDismiss: () -> Unit,
    onSave: (GeoPlace) -> Unit,
    onUseCurrent: ((Location?) -> Unit) -> Unit
) {
    var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
    var latitude by remember(initial) {
        mutableStateOf(initial?.latitude?.let { "%.6f".format(Locale.US, it) }.orEmpty())
    }
    var longitude by remember(initial) {
        mutableStateOf(initial?.longitude?.let { "%.6f".format(Locale.US, it) }.orEmpty())
    }
    var radius by remember(initial) {
        mutableStateOf((initial?.radiusMeters ?: 200).toString())
    }
    var error by remember { mutableStateOf("") }
    var waiting by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Новое место" else "Место") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(OcSpacing.sm)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Название, например Дом") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(OcSpacing.sm)) {
                    OutlinedTextField(
                        value = latitude,
                        onValueChange = { latitude = it },
                        label = { Text("Широта") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = longitude,
                        onValueChange = { longitude = it },
                        label = { Text("Долгота") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = radius,
                    onValueChange = { radius = it.filter { c -> c.isDigit() } },
                    label = { Text("Радиус, метров") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = {
                        waiting = true
                        error = ""
                        onUseCurrent { location ->
                            waiting = false
                            if (location == null) {
                                error = "Не удалось получить геопозицию."
                            } else {
                                latitude = "%.6f".format(Locale.US, location.latitude)
                                longitude = "%.6f".format(Locale.US, location.longitude)
                                if (name.isBlank()) name = "Место"
                            }
                        }
                    },
                    enabled = !waiting,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (waiting) Text("Определяю…")
                    else Text("Взять текущее местоположение")
                }
                Text(
                    "Если координаты неизвестны, откройте карту, скопируйте широту и долготу " +
                        "или используйте текущую геопозицию.",
                    style = MaterialTheme.typography.bodySmall,
                    color = OcTheme.colors.textMuted
                )
                if (error.isNotBlank()) {
                    Text(error, color = OcTheme.colors.danger, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val lat = latitude.trim().replace(',', '.').toDoubleOrNull()
                    val lon = longitude.trim().replace(',', '.').toDoubleOrNull()
                    val r = radius.toIntOrNull() ?: 200
                    when {
                        name.isBlank() -> error = "Введите название"
                        lat == null || lat !in -90.0..90.0 -> error = "Широта от -90 до 90"
                        lon == null || lon !in -180.0..180.0 -> error = "Долгота от -180 до 180"
                        r !in 50..5000 -> error = "Радиус от 50 до 5000 м"
                        else -> onSave(
                            (initial ?: GeoPlace(name = name, latitude = lat, longitude = lon))
                                .copy(
                                    name = name.trim(),
                                    latitude = lat,
                                    longitude = lon,
                                    radiusMeters = r
                                )
                        )
                    }
                }
            ) { Text("Сохранить") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}
