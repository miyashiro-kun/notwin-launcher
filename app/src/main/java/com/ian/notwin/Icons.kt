package com.ian.notwin

import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

private fun line(d: String) = ImageVector.Builder("i", 24.dp, 24.dp, 24f, 24f).addPath(
    addPathNodes(d), stroke = SolidColor(Color.Black), strokeLineWidth = 2f,
    strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
).build()

private fun solid(d: String) = ImageVector.Builder("s", 24.dp, 24.dp, 24f, 24f)
    .addPath(addPathNodes(d), fill = SolidColor(Color.Black)).build()

object Ic {
    /** Roda gigi padat, lubang tengahnya dari pengisian even-odd. */
    val Gear = ImageVector.Builder("g", 24.dp, 24.dp, 24f, 24f)
        .addPath(addPathNodes("M19.34 10.03L22.07 10.40Q22.70 12.00 22.07 13.60L19.34 13.97A7.6 7.6 0 0 1 18.58 15.80L18.58 15.80L20.25 18.00Q19.57 19.57 18.00 20.25L15.80 18.58A7.6 7.6 0 0 1 13.97 19.34L13.97 19.34L13.60 22.07Q12.00 22.70 10.40 22.07L10.03 19.34A7.6 7.6 0 0 1 8.20 18.58L8.20 18.58L6.00 20.25Q4.43 19.57 3.75 18.00L5.42 15.80A7.6 7.6 0 0 1 4.66 13.97L4.66 13.97L1.93 13.60Q1.30 12.00 1.93 10.40L4.66 10.03A7.6 7.6 0 0 1 5.42 8.20L5.42 8.20L3.75 6.00Q4.43 4.43 6.00 3.75L8.20 5.42A7.6 7.6 0 0 1 10.03 4.66L10.03 4.66L10.40 1.93Q12.00 1.30 13.60 1.93L13.97 4.66A7.6 7.6 0 0 1 15.80 5.42L15.80 5.42L18.00 3.75Q19.57 4.43 20.25 6.00L18.58 8.20A7.6 7.6 0 0 1 19.34 10.03ZM12 8.4a3.6 3.6 0 1 0 0 7.2a3.6 3.6 0 1 0 0-7.2Z"), pathFillType = PathFillType.EvenOdd, fill = SolidColor(Color.Black)).build()
    val PowerBold = ImageVector.Builder("p", 24.dp, 24.dp, 24f, 24f).addPath(
        addPathNodes("M12 3.2v8M7.4 6.2a8.2 8.2 0 1 0 9.2 0"), stroke = SolidColor(Color.Black), strokeLineWidth = 2.6f,
        strokeLineCap = StrokeCap.Round,
    ).build()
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
    val Music = line("M9 18V5l11-2v13M9 18a3 3 0 1 1-6 0a3 3 0 1 1 6 0M20 16a3 3 0 1 1-6 0a3 3 0 1 1 6 0")
    val Shuffle = line("M3 7h3c5 0 7 10 12 10h3M3 17h3c2 0 3.500-1.500 4.500-3M13.500 10c1-1.500 2.500-3 4.500-3h3M18 4l3 3l-3 3M18 14l3 3l-3 3")
    val Repeat = line("M4 11V9a3 3 0 0 1 3-3h13M17 3l3 3l-3 3M20 13v2a3 3 0 0 1-3 3H4M7 21l-3-3l3-3")
    val Heart = line("M12 20C5 15 3 12 3 8.500a4.500 4.500 0 0 1 9-1a4.500 4.500 0 0 1 9 1C21 12 19 15 12 20Z")
    val HeartFull = solid("M12 20C5 15 3 12 3 8.500a4.500 4.500 0 0 1 9-1a4.500 4.500 0 0 1 9 1C21 12 19 15 12 20Z")
    val Rewind = solid("M11.500 6v12L3 12ZM21 6v12l-8.500-6Z")
    val Forward = solid("M3 6l8.500 6L3 18ZM12.500 6L21 12l-8.500 6Z")
    val ThumbUp = solid("M3 10h4v11H3ZM9 21V10l4-7c1.500 0 2.500 1 2.200 2.500L14.500 9H19c1.300 0 2.300 1.200 2 2.500l-1.600 8c-.200.900-1 1.500-2 1.500Z")
    val Image = line("M5 4h14a1 1 0 0 1 1 1v14a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V5a1 1 0 0 1 1-1M4 16l5-5l5 5l2-2l4 4M15.5 8.5h.01")
    val Widgets = line("M4 4h6v6H4zM4 14h6v6H4zM14 14h6v6h-6zM17 3l4 4l-4 4l-4-4Z")
    val Cast = line("M3 8V6a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2h-5M3 12a8 8 0 0 1 8 8M3 16a4 4 0 0 1 4 4M3 20h.01")
    val Share = line("M18 3a3 3 0 1 0 0 6a3 3 0 1 0 0-6M6 9a3 3 0 1 0 0 6a3 3 0 1 0 0-6M18 15a3 3 0 1 0 0 6a3 3 0 1 0 0-6M8.600 10.500l6.800-3M8.600 13.500l6.800 3")
    val Volume = line("M4 9h3l5-4v14l-5-4H4ZM16 9a4 4 0 0 1 0 6M18.500 6.500a8 8 0 0 1 0 11")
    val Headphones = line("M4 18v-6a8 8 0 0 1 16 0v6M4 14h3v6H5a1 1 0 0 1-1-1ZM20 14h-3v6h2a1 1 0 0 0 1-1Z")
    val Equalizer = line("M4 10v4M8 6v12M12 3v18M16 7v10M20 10v4")
    val Queue = line("M3 6h12M3 11h12M3 16h7M19 17V7l3 1M19 17a2.500 2.500 0 1 1-5 0a2.500 2.500 0 1 1 5 0")
    val Power = line("M12 3v9M7 6.500a8 8 0 1 0 10 0")
    val Edit = line("M4 20l1-5L16 4l4 4L9 19ZM14 6l4 4")
    val Mic = line("M12 3a3 3 0 0 0-3 3v6a3 3 0 0 0 6 0V6a3 3 0 0 0-3-3M5 11a7 7 0 0 0 14 0M12 18v3")
    val Person = line("M12 4a4 4 0 1 0 0 8a4 4 0 1 0 0-8M4 21a8 7 0 0 1 16 0")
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
