package com.novadrive.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novadrive.R

/**
 * Premium studio render of the TENET T7-inspired graphite SUV.
 * Open body elements are shown as a compact warning caption; absent telemetry
 * is not interpreted as a closed door.
 */
@Composable
fun TenetT7Visualization(
    driverDoorOpen: Boolean? = null,
    passengerDoorOpen: Boolean? = null,
    rearLeftDoorOpen: Boolean? = null,
    rearRightDoorOpen: Boolean? = null,
    hoodOpen: Boolean? = null,
    trunkOpen: Boolean? = null,
    modifier: Modifier = Modifier
) {
    val allBodyFlags = listOf(driverDoorOpen, passengerDoorOpen, rearLeftDoorOpen, rearRightDoorOpen, hoodOpen, trunkOpen)
    val allBodyElementsConfirmedClosed = allBodyFlags.all { it == false }
    val openElements = buildList {
        if (driverDoorOpen == true) add("водительская дверь")
        if (passengerDoorOpen == true) add("пассажирская дверь")
        if (rearLeftDoorOpen == true) add("задняя левая дверь")
        if (rearRightDoorOpen == true) add("задняя правая дверь")
        if (hoodOpen == true) add("капот")
        if (trunkOpen == true) add("багажник")
    }

    Box(
        modifier = modifier
            .size(width = 184.dp, height = 118.dp)
            .semantics {
                contentDescription = buildString {
                    append("Визуализация TENET T7, графитовый кузов")
                    if (openElements.isNotEmpty()) append(". Открыто: ${openElements.joinToString()}")
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(R.drawable.tenet_t7_graphite),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit
        )
        if (openElements.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(Color(0xE62B2117))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(Color(0xFFFFB45C)))
                Text(
                    text = if (openElements.size == 1) "Открыт: ${openElements.first()}" else "Открыто элементов: ${openElements.size}",
                    modifier = Modifier.padding(start = 5.dp),
                    color = Color(0xFFFFD6A6),
                    fontSize = 8.sp,
                    maxLines = 1
                )
            }
        } else if (allBodyElementsConfirmedClosed) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .clip(CircleShape)
                    .background(Color(0xCC10232E))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(5.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
                Text("Кузов закрыт", modifier = Modifier.padding(start = 5.dp), color = Color(0xFFD8EEE8), fontSize = 8.sp)
            }
        }
    }
}
