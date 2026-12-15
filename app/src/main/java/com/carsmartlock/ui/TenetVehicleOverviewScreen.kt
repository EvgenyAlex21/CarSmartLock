package com.carsmartlock.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LocalGasStation
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carsmartlock.data.model.TireState
import com.carsmartlock.data.model.VehicleSnapshot
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun TenetVehicleOverviewScreen(
    accountAuthenticated: Boolean,
    garageVehicleDescription: String?,
    garageVerified: Boolean,
    sdkAdapterAvailable: Boolean,
    iovSessionReady: Boolean,
    refreshing: Boolean,
    snapshot: VehicleSnapshot?,
    fuelDisplayInLitres: Boolean,
    fuelTankCapacityLitres: Int?,
    tenetPaintId: String = "",
    lastError: String?,
    onRefreshTelemetry: () -> Unit,
    onFuelUnitToggle: () -> Unit,
    onOpenAccount: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val uriHandler = LocalUriHandler.current
    val modelCode = tenetModelCodeFromGarageDescription(garageVehicleDescription)
    val modelName = tenetDisplayNameFromGarageDescription(garageVehicleDescription)
    val observedAt = snapshot?.updatedAt
    val stale = observedAt?.isBefore(Instant.now().minusSeconds(5 * 60L)) == true
    val telemetryAvailable = iovSessionReady && garageVerified && snapshot != null
    val displaySnapshot = snapshot.takeIf { telemetryAvailable }
    val visualSnapshot = displaySnapshot.takeUnless { stale }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 18.dp, end = 18.dp, top = 10.dp, bottom = 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Box(
                modifier = Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF1E3545), Color(0xFF14232F), Color(0xFF101923))))
                    .padding(horizontal = 17.dp, vertical = 17.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("МОЙ АВТОМОБИЛЬ", color = Color(0xFFB2C7D2), fontSize = 10.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.SemiBold)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(modelName, color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            Text(
                                garageVehicleDescription?.takeIf { it.isNotBlank() } ?: "Штатная телематика TENET",
                                color = Color(0xFFB2C7D2), fontSize = 11.sp, lineHeight = 15.sp,
                                maxLines = 2, overflow = TextOverflow.Ellipsis
                            )
                        }
                        TenetT7Visualization(
                            vehicleModelCode = modelCode,
                            vehicleDisplayName = modelName,
                            driverDoorOpen = visualSnapshot?.doors?.value?.frontLeftOpen,
                            passengerDoorOpen = visualSnapshot?.doors?.value?.frontRightOpen,
                            rearLeftDoorOpen = visualSnapshot?.doors?.value?.rearLeftOpen,
                            rearRightDoorOpen = visualSnapshot?.doors?.value?.rearRightOpen,
                            hoodOpen = visualSnapshot?.hoodOpen?.value ?: visualSnapshot?.doors?.value?.hoodOpen,
                            trunkOpen = visualSnapshot?.trunkOpen?.value ?: visualSnapshot?.doors?.value?.trunkOpen,
                            anyDoorOpen = visualSnapshot?.anyDoorOpen?.value,
                            armed = visualSnapshot?.securityArmed?.value,
                            alarmTriggered = visualSnapshot?.alarmTriggered?.value,
                            engineRunning = visualSnapshot?.engineRunning?.value,
                            bodyType = TenetCatalog.bodyTypeFor(modelCode),
                            tenetPaintId = tenetPaintId,
                            modifier = Modifier.size(190.dp, 150.dp)
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        val armed = visualSnapshot?.securityArmed?.value
                        val statusColor = when {
                            visualSnapshot?.alarmTriggered?.value == true -> Color(0xFFFF6975)
                            armed == true -> Color(0xFF72E6C2)
                            armed == false -> Color(0xFFFFC56B)
                            else -> Color(0xFFFFC56B)
                        }
                        Box(Modifier.size(7.dp).clip(RoundedCornerShape(50)).background(statusColor))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                when {
                                    visualSnapshot?.alarmTriggered?.value == true -> "ТРЕВОГА · ПРОВЕРЬ АВТОМОБИЛЬ"
                                    armed == true -> "ОХРАНА ВКЛЮЧЕНА"
                                    armed == false -> "ОХРАНА СНЯТА"
                                    telemetryAvailable && stale -> "СОСТОЯНИЕ УСТАРЕЛО"
                                    else -> "ОЖИДАЕТСЯ ТЕЛЕМАТИКА TENET IOV"
                                },
                                color = statusColor, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, maxLines = 1
                            )
                            Text(
                                when {
                                    !sdkAdapterAvailable -> "IOV SDK-адаптер не установлен"
                                    !iovSessionReady -> "Штатный канал IOV не активирован"
                                    stale -> "Последние данные старше 5 минут"
                                    !telemetryAvailable -> "IOV активен, ожидаем данные автомобиля"
                                    else -> "Штатная телематика TENET · онлайн"
                                },
                                color = Color(0xFFB2C7D2), fontSize = 9.sp, maxLines = 1
                            )
                        }
                        OutlinedButton(
                            onClick = onOpenSettings,
                            shape = RoundedCornerShape(13.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF74E7C3)),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text("Подключения", color = Color(0xFFBDF5E4), fontSize = 10.sp)
                            Spacer(Modifier.size(4.dp))
                            Icon(Icons.Outlined.ChevronRight, null, tint = Color(0xFFBDF5E4), modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }
        }
        if (telemetryAvailable) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = colors.surface)
                ) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("ТОПЛИВО", color = colors.onSurfaceVariant, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            TextButton(onClick = onFuelUnitToggle) {
                                Text(if (fuelDisplayInLitres) "Показать %" else "Показать литры", fontSize = 10.sp)
                            }
                        }
                        val fuelPercent = displaySnapshot?.fuelPercent?.value
                        val exactFuelLitres = displaySnapshot?.fuelLitres?.value
                        val estimatedFuelLitres = fuelPercent?.let { percent ->
                            fuelTankCapacityLitres?.takeIf { it > 0 }?.let { capacity -> percent.coerceIn(0.0, 100.0) * capacity / 100.0 }
                        }
                        val displayedPercent = fuelPercent ?: exactFuelLitres?.let { litres ->
                            fuelTankCapacityLitres?.takeIf { it > 0 }?.let { capacity ->
                                (litres / capacity * 100.0).takeIf { it in 0.0..100.0 }
                            }
                        }
                        val displayedFuel = if (fuelDisplayInLitres) {
                            exactFuelLitres?.let { formatNumber(it, 1) } ?: estimatedFuelLitres?.let { "≈${formatNumber(it, 1)}" } ?: "—"
                        } else displayedPercent?.let { formatNumber(it, 0) } ?: "—"
                        val displayedFuelUnit = when {
                            fuelDisplayInLitres && exactFuelLitres != null -> "л."
                            fuelDisplayInLitres && estimatedFuelLitres != null -> "л. · расчёт"
                            fuelDisplayInLitres -> "нет данных"
                            displayedPercent != null -> if (fuelPercent != null) "%" else "% · расчёт"
                            else -> "нет данных"
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            SnapshotMetric("ОСТАТОК", displayedFuel, displayedFuelUnit, Icons.Outlined.LocalGasStation, Modifier.weight(1f))
                            SnapshotMetric("ЗАПАС ХОДА", displaySnapshot?.rangeKm?.value?.let { formatNumber(it, 0) } ?: "—", displaySnapshot?.rangeKm?.value?.let { "км" } ?: "нет данных", Icons.Outlined.Speed, Modifier.weight(1f))
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            SnapshotMetric("ПРОБЕГ", displaySnapshot?.mileageKm?.value?.let { formatNumber(it, 0) } ?: "—", displaySnapshot?.mileageKm?.value?.let { "км" } ?: "нет данных", Icons.Outlined.DirectionsCar, Modifier.weight(1f))
                            SnapshotMetric("СРЕДНИЙ РАСХОД", displaySnapshot?.averageFuelConsumptionLPer100Km?.value?.let { formatNumber(it, 1) } ?: "—", displaySnapshot?.averageFuelConsumptionLPer100Km?.value?.let { "л / 100 км" } ?: "нет данных", Icons.Outlined.LocalGasStation, Modifier.weight(1f))
                        }
                        displaySnapshot?.updatedAt?.let { Text("Обновлено: ${formatTimestamp(it)}${if (stale) " · данные устарели" else ""}", color = colors.onSurfaceVariant, fontSize = 10.sp) }
                    }
                }
            }
            if (!stale) {
                item { SectionTitle("Давление и температура шин", "Данные показываются отдельно для каждого колеса") }
                item { TenetTireGrid(displaySnapshot) }
            }
        }
        item {
            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = colors.surface)) {
                Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (accountAuthenticated && garageVerified) Icons.Outlined.CheckCircle else Icons.Outlined.Info,
                            null,
                            tint = if (accountAuthenticated && garageVerified) colors.primary else colors.tertiary
                        )
                        Text("Аккаунт и автомобиль TENET", modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    }
                    Text(
                        when {
                            !accountAuthenticated -> "Аккаунт TENET не авторизован. Можно подключить его для проверки автомобиля в гараже."
                            garageVerified -> "VIN проверен в гараже TENET. Это подтверждает привязку автомобиля, но само по себе не создаёт IOV-сессию."
                            else -> "Аккаунт авторизован. Проверь привязку VIN в гараже TENET."
                        },
                        color = colors.onSurfaceVariant,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                    if (!sdkAdapterAvailable) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.CloudOff, null, tint = colors.tertiary, modifier = Modifier.size(18.dp))
                            Text(
                                "Разрешённый IOV SDK-адаптер не установлен. Живые данные и команды не запрашиваются.",
                                color = colors.tertiary, fontSize = 11.sp, lineHeight = 15.sp,
                                modifier = Modifier.padding(start = 7.dp)
                            )
                        }
                    } else if (!iovSessionReady) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.CloudOff, null, tint = colors.tertiary, modifier = Modifier.size(18.dp))
                            Text(
                                "SDK обнаружен, но отдельная IOV-сессия не активна. Аккаунт TENET сам по себе её не создаёт.",
                                color = colors.tertiary,
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                modifier = Modifier.padding(start = 7.dp)
                            )
                        }
                    }
                    if (!iovSessionReady) {
                        Text(
                            "Проверь активацию в официальном TENET: «Гараж» → карточка автомобиля → «Активировать IOV». После активации вернись сюда и проверь подключение.",
                            color = colors.onSurfaceVariant,
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                        TextButton(
                            onClick = { runCatching { uriHandler.openUri("https://tenet.ru/owners/tenet-app/") } },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "Инструкция TENET по активации IOV",
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                    lastError?.takeIf { it.isNotBlank() }?.let {
                        Text(it, color = colors.error, fontSize = 11.sp, lineHeight = 15.sp)
                    }
                    displaySnapshot?.updatedAt?.let {
                        Text(
                            "Последнее обновление: ${formatTimestamp(it)}${if (stale) " · устарело" else ""}",
                            color = colors.onSurfaceVariant,
                            fontSize = 10.sp
                        )
                    } ?: Text("Последнее обновление: нет данных", color = colors.onSurfaceVariant, fontSize = 10.sp)
                    OutlinedButton(onClick = onRefreshTelemetry, enabled = !refreshing, modifier = Modifier.fillMaxWidth()) {
                        if (refreshing) {
                            androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.size(8.dp))
                        }
                        Text("Проверить подключение IOV")
                    }
                    OutlinedButton(onClick = onOpenAccount, modifier = Modifier.fillMaxWidth()) {
                        Text(if (accountAuthenticated) "Аккаунт и гараж TENET" else "Подключить аккаунт TENET")
                    }
                    OutlinedButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) {
                        Text("Настройки режимов подключения")
                    }
                }
            }
        }
    }
}

@Composable
fun TenetTireGrid(snapshot: VehicleSnapshot?) {
    val tires = snapshot?.tires.orEmpty()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TireMetricCard("Переднее левое", tires["front_left"], Modifier.weight(1f))
            TireMetricCard("Переднее правое", tires["front_right"], Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TireMetricCard("Заднее левое", tires["rear_left"], Modifier.weight(1f))
            TireMetricCard("Заднее правое", tires["rear_right"], Modifier.weight(1f))
        }
    }
}

@Composable
private fun SectionTitle(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text(subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ConnectionPill(label: String, positive: Boolean) {
    val color = if (positive) Color(0xFF23865A) else MaterialTheme.colorScheme.tertiary
    Surface(color = color.copy(alpha = 0.10f), shape = RoundedCornerShape(50)) {
        Text(label, color = color, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
    }
}

@Composable
private fun SnapshotMetric(
    title: String,
    value: String,
    unit: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier
) {
    Column(modifier.padding(vertical = 5.dp, horizontal = 3.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
            Text(title, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
        }
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(value, fontSize = 23.sp, fontWeight = FontWeight.Bold)
            Text(unit, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, modifier = Modifier.padding(bottom = 3.dp))
        }
    }
}

@Composable
private fun TireMetricCard(label: String, sourced: com.carsmartlock.data.model.SourcedValue<TireState>?, modifier: Modifier = Modifier) {
    val tire = sourced?.value
    Card(modifier, shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Speed, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(17.dp))
                Text(label, modifier = Modifier.padding(start = 6.dp), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            }
            Text(
                tire?.pressureBar?.let { "${formatNumber(it, 1)} бар" } ?: "— бар",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    tire?.temperatureCelsius?.let { "${formatNumber(it, 0)} °C" } ?: "— °C",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.weight(1f))
                if (tire?.alarm == true) Text("ПРОВЕРИТЬ", color = MaterialTheme.colorScheme.error, fontSize = 8.sp, fontWeight = FontWeight.Bold)
            }
            if (sourced == null) Text("Нет данных TPMS", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 9.sp)
        }
    }
}

private fun formatNumber(value: Double, digits: Int): String =
    String.format(Locale.getDefault(), "%.${digits}f", value)

private fun formatTimestamp(value: Instant): String =
    DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm", Locale.getDefault())
        .withZone(ZoneId.systemDefault())
        .format(value)
