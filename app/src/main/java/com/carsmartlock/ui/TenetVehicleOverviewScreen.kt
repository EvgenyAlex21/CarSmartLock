package com.carsmartlock.ui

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carsmartlock.data.model.TireState
import com.carsmartlock.data.model.VehicleSnapshot
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * TENET-only garage overview. It renders only values supplied by the live IOV snapshot;
 * account/garage verification alone never populates telemetry or enables remote commands.
 */
@Composable
fun TenetVehicleOverviewScreen(
    accountAuthenticated: Boolean,
    garageVehicleDescription: String?,
    garageVerified: Boolean,
    sdkAdapterAvailable: Boolean,
    iovSessionReady: Boolean,
    iovDataConsentGranted: Boolean,
    onGrantIovDataConsent: () -> Unit,
    onRevokeIovDataConsent: () -> Unit,
    refreshing: Boolean,
    snapshot: VehicleSnapshot?,
    fuelDisplayInLitres: Boolean,
    fuelTankCapacityLitres: Int?,
    lastError: String?,
    onRefreshTelemetry: () -> Unit,
    onFuelUnitToggle: () -> Unit,
    onOpenAccount: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val uriHandler = LocalUriHandler.current
    val observedAt = snapshot?.updatedAt
    val stale = observedAt?.isBefore(Instant.now().minusSeconds(5 * 60L)) == true
    // Account login or a cached snapshot is not a live IOV session. Do not render
    // vehicle state until garage VIN is verified and the selected IOV session is ready.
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
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("ГАРАЖ · TENET T7", fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
                Text("Штатная телематика IOV", color = colors.onSurfaceVariant, fontSize = 12.sp)
            }
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLow)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("TENET T7", fontSize = 23.sp, fontWeight = FontWeight.Bold)
                            Text(
                                garageVehicleDescription?.takeIf { it.isNotBlank() } ?: "Автомобиль в профиле",
                                color = colors.onSurfaceVariant,
                                fontSize = 11.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        ConnectionPill(
                            label = when {
                                !sdkAdapterAvailable -> "SDK не установлен"
                                !iovSessionReady -> "IOV не активирован"
                                stale -> "Данные устарели"
                                telemetryAvailable && !stale -> "Телематика онлайн"
                                else -> "Нет данных"
                            },
                            positive = telemetryAvailable && !stale
                        )
                    }
                    Box(Modifier.fillMaxWidth().height(190.dp), contentAlignment = Alignment.Center) {
                        TenetT7Visualization(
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
                            modifier = Modifier.fillMaxWidth().height(260.dp)
                        )
                    }
                    HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.6f))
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
                        exactFuelLitres?.let { formatNumber(it, 1) }
                            ?: estimatedFuelLitres?.let { "≈${formatNumber(it, 1)}" }
                            ?: "—"
                    } else displayedPercent?.let { formatNumber(it, 0) } ?: "—"
                    val displayedFuelUnit = when {
                        fuelDisplayInLitres && exactFuelLitres != null -> "л."
                        fuelDisplayInLitres && estimatedFuelLitres != null -> "л. · расчёт"
                        fuelDisplayInLitres -> "нет данных"
                        displayedPercent != null -> if (fuelPercent != null) "%" else "% · расчёт"
                        else -> "нет данных"
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("ТОПЛИВО", color = colors.onSurfaceVariant, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        TextButton(onClick = onFuelUnitToggle) {
                            Text(if (fuelDisplayInLitres) "Показать %" else "Показать литры", fontSize = 10.sp)
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        SnapshotMetric(
                            title = "ОСТАТОК",
                            value = displayedFuel,
                            unit = displayedFuelUnit,
                            icon = Icons.Outlined.LocalGasStation,
                            modifier = Modifier.weight(1f)
                        )
                        SnapshotMetric(
                            title = "ЗАПАС ХОДА",
                            value = displaySnapshot?.rangeKm?.value?.let { formatNumber(it, 0) } ?: "—",
                            unit = displaySnapshot?.rangeKm?.value?.let { "км" } ?: "нет данных",
                            icon = Icons.Outlined.Speed,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        SnapshotMetric(
                            title = "ПРОБЕГ",
                            value = displaySnapshot?.mileageKm?.value?.let { formatNumber(it, 0) } ?: "—",
                            unit = displaySnapshot?.mileageKm?.value?.let { "км" } ?: "нет данных",
                            icon = Icons.Outlined.DirectionsCar,
                            modifier = Modifier.weight(1f)
                        )
                        SnapshotMetric(
                            title = "СРЕДНИЙ РАСХОД",
                            value = displaySnapshot?.averageFuelConsumptionLPer100Km?.value?.let { formatNumber(it, 1) } ?: "—",
                            unit = displaySnapshot?.averageFuelConsumptionLPer100Km?.value?.let { "л / 100 км" } ?: "нет данных",
                            icon = Icons.Outlined.LocalGasStation,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
        item {
            SectionTitle("Давление и температура шин", "Данные показываются отдельно для каждого колеса")
        }
        item {
            TenetTireGrid(displaySnapshot)
        }
        item {
            SectionTitle("Климат", "Температура установки и фактическая температура — разные показатели")
        }
        item {
            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLow)) {
                Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Thermostat, null, tint = colors.primary)
                        Text("Температура в салоне", modifier = Modifier.weight(1f), fontSize = 13.sp)
                        Text(
                            displaySnapshot?.cabinTemperatureCelsius?.value?.let { "${formatNumber(it, 1)} °C" } ?: "Нет данных",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                    }
                    HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.55f))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Air, null, tint = colors.onSurfaceVariant)
                        Text("Установка водителя", modifier = Modifier.weight(1f), fontSize = 12.sp)
                        Text(
                            displaySnapshot?.driverSetTemperatureCelsius?.value?.let { "${formatNumber(it, 1)} °C" } ?: "—",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Air, null, tint = colors.onSurfaceVariant)
                        Text("Установка пассажира", modifier = Modifier.weight(1f), fontSize = 12.sp)
                        Text(
                            displaySnapshot?.passengerSetTemperatureCelsius?.value?.let { "${formatNumber(it, 1)} °C" } ?: "—",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp
                        )
                    }
                    Text(
                        "Кнопки климат-контроля появятся только после подключения IOV SDK и подтверждения возможностей автомобиля.",
                        color = colors.onSurfaceVariant,
                        fontSize = 11.sp,
                        lineHeight = 16.sp
                    )
                }
            }
        }
        item {
            TenetIovDataConsentCard(
                granted = iovDataConsentGranted,
                onGrant = onGrantIovDataConsent,
                onRevoke = onRevokeIovDataConsent
            )
        }
        item {
            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLow)) {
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
                        TextButton(onClick = {
                            runCatching { uriHandler.openUri("https://tenet.ru/owners/tenet-app/") }
                        }) {
                            Text("Инструкция TENET по активации IOV")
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
    Card(modifier, shape = RoundedCornerShape(17.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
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
