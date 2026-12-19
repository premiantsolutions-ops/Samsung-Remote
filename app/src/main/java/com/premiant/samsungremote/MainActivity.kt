package com.premiant.samsungremote

import android.os.Bundle
import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val Bg1 = Color(0xFF0A0B1E)
private val Bg2 = Color(0xFF1A1040)
private val Panel = Color(0xFF1E2140)
private val Edge = Color(0xFF30346A)
private val Accent = Color(0xFF7C5CFF)
private val Red = Color(0xFFFF4D6D)
private val Green = Color(0xFF2FE0A0)
private val Muted = Color(0xFF9AA0C8)

private val gPower = Brush.linearGradient(listOf(Color(0xFFFF4D6D), Color(0xFFFF8A4C)))
private val gOk = Brush.linearGradient(listOf(Color(0xFF7C5CFF), Color(0xFF2FA4FF)))
private val gVol = Brush.verticalGradient(listOf(Color(0xFF14B88A), Color(0xFF2FE0A0)))
private val gCh = Brush.verticalGradient(listOf(Color(0xFF3F7BFF), Color(0xFF7C5CFF)))
private val gMute = Brush.linearGradient(listOf(Color(0xFFFFB02E), Color(0xFFFF7A3C)))
private val gSource = Brush.linearGradient(listOf(Color(0xFF16C6E0), Color(0xFF3F7BFF)))
private val gNav = Brush.linearGradient(listOf(Color(0xFF2A2E5C), Color(0xFF353A78)))
private val gPlain = Brush.linearGradient(listOf(Panel, Panel))
private val gClear = Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Accent, background = Bg1, surface = Panel)) {
                RemoteApp()
            }
        }
    }
}

@Composable
fun RemoteApp() {
    val ctx = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val tv = remember { SamsungTv(ctx.applicationContext) }
    val ir = remember { SamsungIr(ctx.applicationContext) }
    val prefs = remember { ctx.getSharedPreferences("remote", 0) }

    var irMode by remember { mutableStateOf(prefs.getBoolean("ir", false)) }
    var ip by remember { mutableStateOf(tv.lastIp()) }
    var scanning by remember { mutableStateOf(false) }
    var panel by remember { mutableStateOf(0) } // 0 none, 1 numbers, 2 keyboard, 3 more
    var brandId by remember { mutableStateOf(prefs.getString("brand", "samsung") ?: "samsung") }
    var finding by remember { mutableStateOf(false) }
    var tryIdx by remember { mutableStateOf(0) }
    var typed by remember { mutableStateOf("") }
    val brand = Brands.all.firstOrNull { it.id == brandId } ?: Brands.all[0]
    val state by tv.state.collectAsState()

    LaunchedEffect(Unit) {
        if (!irMode && ip.isNotBlank()) tv.connect(ip)
    }

    fun tap() = view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    fun press(k: Key) {
        tap()
        if (irMode) brand.codes[k.wifi]?.let { ir.send(it) } else tv.sendKey(k.wifi)
    }
    fun setMode(ir: Boolean) {
        irMode = ir
        prefs.edit().putBoolean("ir", ir).apply()
        if (!ir && ip.isNotBlank() && state !is TvState.Connected) tv.connect(ip)
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Bg2, Bg1)))
            .systemBarsPadding(),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // ---- Header ----
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("TV Remote", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Row(
                    Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(Panel)
                        .padding(3.dp),
                ) {
                    ModeTab("Wi-Fi", !irMode) { setMode(false) }
                    ModeTab("IR", irMode) { setMode(true) }
                }
            }
            Spacer(Modifier.height(12.dp))

            // ---- Status ----
            if (irMode) {
                if (ir.available) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Green.copy(alpha = 0.12f))
                            .padding(start = 14.dp, top = 6.dp, bottom = 6.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(Green))
                        Spacer(Modifier.width(10.dp))
                        Text("TV: ${brand.name}", color = Green, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        PillButton("Find my TV", filled = true) { finding = true }
                    }
                } else {
                    StatusPill("This phone has no IR blaster. Use Wi-Fi mode.", Red)
                }
            } else {
                when (val s = state) {
                    is TvState.Connected -> Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Green.copy(alpha = 0.12f))
                            .padding(start = 14.dp, top = 6.dp, bottom = 6.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(Green))
                        Spacer(Modifier.width(10.dp))
                        Text("Connected  ${s.ip}", color = Green, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        PillButton("Disconnect") { tv.disconnect() }
                    }
                    else -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = ip,
                                onValueChange = { ip = it },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                label = { Text("TV IP address") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                shape = RoundedCornerShape(16.dp),
                                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Accent, unfocusedBorderColor = Edge),
                            )
                            Spacer(Modifier.width(8.dp))
                            PillButton(if (scanning) "…" else "Scan") {
                                if (!scanning) {
                                    scanning = true
                                    scope.launch {
                                        val f = tv.scan(ctx)
                                        if (f.isNotEmpty()) ip = f.first()
                                        scanning = false
                                    }
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            PillButton("Connect", filled = true) { if (ip.isNotBlank()) tv.connect(ip) }
                        }
                        Spacer(Modifier.height(8.dp))
                        when (s) {
                            TvState.Connecting -> StatusPill("Connecting… accept the popup on your TV", Accent)
                            is TvState.Failed -> StatusPill(s.msg, Red)
                            else -> StatusPill(if (scanning) "Scanning…" else "Not connected", Muted)
                        }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))

            // ---- Source / Power / Mute ----
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                KeyButton("Source", Modifier.size(width = 80.dp, height = 46.dp), RoundedCornerShape(23.dp), gSource, fontSize = 13) { press(Keys.Source) }
                KeyButton("", Modifier.size(68.dp), CircleShape, gPower, content = { PowerIcon() }) { press(Keys.Power) }
                KeyButton("Mute", Modifier.size(width = 80.dp, height = 46.dp), RoundedCornerShape(23.dp), gMute, fontSize = 13) { press(Keys.Mute) }
            }
            Spacer(Modifier.height(22.dp))

            // ---- D-pad ----
            Box(
                Modifier
                    .size(250.dp)
                    .clip(CircleShape)
                    .background(Brush.radialGradient(listOf(Color(0xFF2B2F63), Panel)))
                    .border(1.dp, Edge, CircleShape),
            ) {
                KeyButton("▲", Modifier.align(Alignment.TopCenter).padding(top = 6.dp).size(70.dp), CircleShape, gClear, repeat = true, fontSize = 22) { press(Keys.Up) }
                KeyButton("▼", Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp).size(70.dp), CircleShape, gClear, repeat = true, fontSize = 22) { press(Keys.Down) }
                KeyButton("◀", Modifier.align(Alignment.CenterStart).padding(start = 6.dp).size(70.dp), CircleShape, gClear, repeat = true, fontSize = 22) { press(Keys.Left) }
                KeyButton("▶", Modifier.align(Alignment.CenterEnd).padding(end = 6.dp).size(70.dp), CircleShape, gClear, repeat = true, fontSize = 22) { press(Keys.Right) }
                KeyButton("OK", Modifier.align(Alignment.Center).size(88.dp), CircleShape, gOk, fontSize = 20, glow = Accent) { press(Keys.Ok) }
            }
            Spacer(Modifier.height(20.dp))

            // ---- Back / Home / Menu ----
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KeyButton("Back", Modifier.weight(1f).height(50.dp), RoundedCornerShape(18.dp), gNav, fontSize = 14) { press(Keys.Back) }
                KeyButton("Home", Modifier.weight(1f).height(50.dp), RoundedCornerShape(18.dp), gNav, fontSize = 14) { press(Keys.Home) }
                KeyButton("Menu", Modifier.weight(1f).height(50.dp), RoundedCornerShape(18.dp), gNav, fontSize = 14) { press(Keys.Menu) }
            }
            Spacer(Modifier.height(20.dp))

            // ---- Volume / Channel ----
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Rocker("VOL", "+", "−", gVol, { press(Keys.VolUp) }, { press(Keys.VolDown) })
                Rocker("CH", "▲", "▼", gCh, { press(Keys.ChUp) }, { press(Keys.ChDown) })
            }
            Spacer(Modifier.height(20.dp))

            // ---- Apps (Wi-Fi only) ----
            if (!irMode) {
                val appColors = listOf(
                    Brush.linearGradient(listOf(Color(0xFFE62117), Color(0xFFFF5A4D))),
                    Brush.linearGradient(listOf(Color(0xFFB20710), Color(0xFFE50914))),
                    Brush.linearGradient(listOf(Color(0xFF0A8FD9), Color(0xFF2FC4F2))),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Keys.Apps.forEachIndexed { i, (name, id) ->
                        KeyButton(name, Modifier.weight(1f).height(50.dp), RoundedCornerShape(18.dp), appColors[i % appColors.size], fontSize = 14) {
                            tap()
                            tv.launchApp(id)
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }

            // ---- Bottom tabs ----
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TabChip("123", panel == 1, Modifier.weight(1f)) { panel = if (panel == 1) 0 else 1 }
                TabChip("Type", panel == 2, Modifier.weight(1f)) { panel = if (panel == 2) 0 else 2 }
                TabChip("More", panel == 3, Modifier.weight(1f)) { panel = if (panel == 3) 0 else 3 }
            }
            Spacer(Modifier.height(12.dp))

            when (panel) {
                1 -> {
                    listOf(listOf(1, 2, 3), listOf(4, 5, 6), listOf(7, 8, 9)).forEach { r ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            r.forEach { n ->
                                KeyButton("$n", Modifier.weight(1f).height(54.dp), RoundedCornerShape(18.dp), gNav, fontSize = 20) { press(Keys.Digits[n]) }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                    KeyButton("0", Modifier.fillMaxWidth(0.34f).height(54.dp), RoundedCornerShape(18.dp), gNav, fontSize = 20) { press(Keys.Digits[0]) }
                }
                2 -> if (irMode) {
                    StatusPill("Typing works over Wi-Fi only.", Muted)
                    Spacer(Modifier.height(8.dp))
                    PillButton("Switch to Wi-Fi", filled = true) { setMode(false) }
                } else {
                    fun sendTyped() {
                        if (typed.isNotEmpty()) {
                            tap()
                            tv.sendText(typed)
                            typed = ""
                        }
                    }
                    OutlinedTextField(
                        value = typed,
                        onValueChange = { typed = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Type for the TV") },
                        shape = RoundedCornerShape(16.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { sendTyped() }),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Accent, unfocusedBorderColor = Edge),
                    )
                    Spacer(Modifier.height(8.dp))
                    PillButton("Send to TV", filled = true) { sendTyped() }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (state is TvState.Connected) "Open the TV's search box first, then type here and tap Send." else "Connect to the TV first.",
                        color = if (state is TvState.Connected) Muted else Red,
                        fontSize = 12.sp,
                    )
                }
                3 -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KeyButton("Info", Modifier.weight(1f).height(50.dp), RoundedCornerShape(18.dp), gNav, fontSize = 14) { press(Keys.Info) }
                    KeyButton("Guide", Modifier.weight(1f).height(50.dp), RoundedCornerShape(18.dp), gNav, fontSize = 14) { press(Keys.Guide) }
                    KeyButton("Exit", Modifier.weight(1f).height(50.dp), RoundedCornerShape(18.dp), gNav, fontSize = 14) { press(Keys.Exit) }
                }
            }
            Spacer(Modifier.height(28.dp))
        }

        // ---- Find my TV dialog ----
        if (finding) {
            val n = Brands.all.size
            val cand = Brands.all[tryIdx % n]
            Dialog(onDismissRequest = { finding = false }) {
                Column(
                    Modifier
                        .clip(RoundedCornerShape(26.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xFF2A2060), Panel)))
                        .border(1.dp, Edge, RoundedCornerShape(26.dp))
                        .padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("Find my TV", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text("Point the phone at the TV and tap Test.", color = Muted, fontSize = 13.sp)
                    Spacer(Modifier.height(18.dp))
                    Text(cand.name, color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                    Text("${tryIdx % n + 1} of $n", color = Muted, fontSize = 12.sp)
                    Spacer(Modifier.height(18.dp))
                    KeyButton("Test power", Modifier.fillMaxWidth().height(54.dp), RoundedCornerShape(27.dp), gPower, fontSize = 16) {
                        tap(); cand.codes["KEY_POWER"]?.let { ir.send(it) }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KeyButton("Next", Modifier.weight(1f).height(50.dp), RoundedCornerShape(25.dp), gNav, fontSize = 15) { tryIdx = (tryIdx + 1) % n }
                        KeyButton("It worked", Modifier.weight(1f).height(50.dp), RoundedCornerShape(25.dp), gVol, fontSize = 15) {
                            brandId = cand.id
                            prefs.edit().putString("brand", cand.id).apply()
                            finding = false
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PowerIcon() {
    Canvas(Modifier.size(28.dp)) {
        val w = size.width
        val sw = w * 0.11f
        drawArc(
            color = Color.White, startAngle = -60f, sweepAngle = 300f, useCenter = false,
            topLeft = Offset(sw, sw * 1.6f), size = Size(w - sw * 2, w - sw * 2),
            style = Stroke(width = sw, cap = StrokeCap.Round),
        )
        drawLine(Color.White, Offset(w / 2, 0f + sw), Offset(w / 2, w * 0.5f), strokeWidth = sw, cap = StrokeCap.Round)
    }
}

@Composable
private fun ModeTab(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(17.dp))
            .background(if (selected) gOk else gClear)
            .pointerInput(Unit) { detectTapGestures { onClick() } }
            .padding(horizontal = 18.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (selected) Color.White else Muted, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
    }
}

@Composable
private fun TabChip(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) gOk else gPlain)
            .border(1.dp, if (selected) Color.Transparent else Edge, RoundedCornerShape(18.dp))
            .pointerInput(Unit) { detectTapGestures { onClick() } }
            .padding(vertical = 13.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (selected) Color.White else Muted, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    }
}

@Composable
private fun StatusPill(text: String, color: Color) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(10.dp))
        Text(text, color = color, fontSize = 13.sp)
    }
}

@Composable
private fun PillButton(label: String, filled: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (filled) gOk else gNav)
            .pointerInput(Unit) { detectTapGestures { onClick() } }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Rocker(title: String, up: String, down: String, fill: Brush, onUp: () -> Unit, onDown: () -> Unit) {
    Column(
        Modifier
            .width(96.dp)
            .clip(RoundedCornerShape(48.dp))
            .background(fill),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        KeyButton(up, Modifier.fillMaxWidth().height(76.dp), RoundedCornerShape(48.dp), gClear, repeat = true, fontSize = 28, onClick = onUp)
        Text(title, color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
        KeyButton(down, Modifier.fillMaxWidth().height(76.dp), RoundedCornerShape(48.dp), gClear, repeat = true, fontSize = 28, onClick = onDown)
    }
}

/** A remote button. Lightens while held; with [repeat] it keeps firing while you hold it. */
@Composable
private fun KeyButton(
    label: String,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    fill: Brush = gPlain,
    repeat: Boolean = false,
    fontSize: Int = 16,
    glow: Color? = null,
    content: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val current by rememberUpdatedState(onClick)
    var pressed by remember { mutableStateOf(false) }
    Box(
        modifier
            .clip(shape)
            .background(fill)
            .background(if (pressed) Color.White.copy(alpha = 0.28f) else Color.Transparent)
            .pointerInput(repeat) {
                detectTapGestures(onPress = {
                    pressed = true
                    current()
                    val job = if (repeat) scope.launch {
                        delay(420)
                        while (true) {
                            current()
                            delay(110)
                        }
                    } else null
                    try {
                        tryAwaitRelease()
                    } finally {
                        job?.cancel()
                        pressed = false
                    }
                })
            },
        contentAlignment = Alignment.Center,
    ) {
        if (content != null) content() else Text(label, color = Color.White, fontSize = fontSize.sp, fontWeight = FontWeight.SemiBold)
    }
}
