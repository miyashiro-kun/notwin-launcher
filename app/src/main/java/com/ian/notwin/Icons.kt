package com.ian.notwin

import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

private fun line(d: String) = ImageVector.Builder("i", 24.dp, 24.dp, 24f, 24f).addPath(
    addPathNodes(d), stroke = SolidColor(Color.Black), strokeLineWidth = 2f,
    strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
).build()

object Ic {
    private const val RING = "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18"
    val Clock = line("${RING}M12 7v5l4 2")
    val Back = line("M19 12H5M11 6L5 12L11 18")
    val Reset = line("M20 11a8 8 0 1 0-2 6M20 5v6h-6")
    val Done = line("M5 12l5 5L19 7")
    val Grid = line("M5 5h4v4H5zM15 5h4v4h-4zM5 15h4v4H5zM15 15h4v4h-4z")
    val Next = line("M9 6l6 6l-6 6")
    val Cloud = line("M7 18a4 4 0 0 1 0-8a5.5 5.5 0 0 1 10.6 1.2A3.5 3.5 0 0 1 17 18Z")
    val Search = line("M11 4a7 7 0 1 0 0 14a7 7 0 1 0 0-14M16.2 16.2L21 21")
    val Close = line("M7 7L17 17M17 7L7 17")
    val Home = line("M4 11L12 4L20 11M6 10V20H18V10")
    val Usage = line("M5 20V11M12 20V4M19 20V14")
    val Bell = line("M6 17V10a6 6 0 0 1 12 0v7M4 17H20M10 20H14")
    val Wifi = line("M3 9a13 13 0 0 1 18 0M6.5 13a8 8 0 0 1 11 0M10 16.5a3 3 0 0 1 4 0M12 20h.01")
    val Usb = line("M12 21V4M9 7L12 4L15 7M12 16L7 13V9M12 13L17 10V8")
    val Check = line("${RING}M8 12l3 3l5-6")
    val Drop = line("M12 3C8 8 6 11 6 14a6 6 0 0 0 12 0c0-3-2-6-6-11")
    val Bolt = line("M13 3L5 14H11L10 21L19 10H13Z")
    val Place = line("M12 21C8 16 5 13 5 9a7 7 0 0 1 14 0c0 4-3 7-7 12M12 7a2 2 0 1 0 0 4a2 2 0 1 0 0-4")
    val Info = line("${RING}M12 11v6M12 7.5h.01")
    val Pin = line("M8 3H16M9 3L8 11L5 15H19L16 11L15 3M12 15V21")
    val Trash = line("M4 7H20M9 7V4H15V7M6 7L7 21H17L18 7M10 11V17M14 11V17")
    val Stop = line("${RING}M9 9H15V15H9Z")
    val Sort = line("M7 5V19M4 16L7 19L10 16M17 19V5M14 8L17 5L20 8")
    val ListView = line("M9 6H20M9 12H20M9 18H20M4 6h.01M4 12h.01M4 18h.01")
    val Category = line("M7.5 3.5L11 10H4ZM17 4a3.2 3.2 0 1 0 0 6.4a3.2 3.2 0 1 0 0-6.4M4 14H10V20H4ZM17 13.500L20.500 17L17 20.500L13.500 17Z")
    val Settings = line("M4 7H14M18 7H20M16 5a2 2 0 1 0 0 4a2 2 0 1 0 0-4M4 17H6M10 17H20M8 15a2 2 0 1 0 0 4a2 2 0 1 0 0-4")
    val Rain = line("M5 6L8 11M11 6L16 14M17 6L20 11M5 14L8 19")
    val Wind = line("M3 8H13a3 3 0 1 0-3-3M3 12H18a3 3 0 1 1-3 3M3 16H10")
    val Sun = line("M12 8a4 4 0 1 0 0 8a4 4 0 1 0 0-8M12 2v2M12 20v2M2 12h2M20 12h2M5 5l1.5 1.5M17.5 17.5L19 19M19 5l-1.5 1.5M6.5 17.5L5 19")
    val Sunset = line("M3 20H21M5 16H19M8 16a4 4 0 0 1 8 0M12 5v3M5 9l2 2M19 9l-2 2")
    val Air = line("M3 7q3-3 6 0t6 0t6 0M3 12q3-3 6 0t6 0t6 0M3 17q3-3 6 0t6 0t6 0")
    val Eye = line("M2 12q4-7 10-7t10 7q-4 7-10 7T2 12M12 9a3 3 0 1 0 0 6a3 3 0 1 0 0-6")
    val Humidity = line("M12 3C8 8 6 11 6 14a6 6 0 0 0 12 0c0-3-2-6-6-11")
    val Pressure = line("M4 12H20M12 3V8M9 5.5L12 8.5L15 5.5M12 21V16M9 18.5L12 15.5L15 18.5")
}
