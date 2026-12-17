package com.premiant.samsungremote

import android.os.Bundle
import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val Bg1 = Color(0xFF0B0E14)
private val Bg2 = Color(0xFF151C2B)
private val Panel = Color(0xFF1B2333)
private val Accent = Color(0xFF4F8CFF)
private val Red = Color(0xFFFF4D5E)
private val Green = Color(0xFF3DDC97)
private val Muted = Color(0xFF8A94A8)

private val Letters = mapOf(2 to "ABC", 3 to "DEF", 4 to "GHI", 5 to "JKL", 6 to "MNO", 7 to "PQRS", 8 to "TUV", 9 to "WXYZ")

/** char -> (number key, presses), like an old phone keypad. */
private val MultiTap: Map<Char, Pair<Int, Int>> = buildMap {
    val groups = mapOf(2 to "abc", 3 to "def", 4 to "ghi", 5 to "jkl", 6 to "mno", 7 to "pqrs", 8 to "tuv", 9 to "wxyz")
    for ((k, letters) in groups) {
        letters.forEachIndexed { i, c -> put(c, k to i + 1) }
        put('0' + k, k to letters.length + 1) // digit = one press past the last letter
    }
    put(' ', 0 to 1)
    put('0', 0 to 2)
}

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
    var found by remember { mutableStateOf(listOf<String>()) }
    var scanning by remember { mutableStateOf(false) }
    var numbers by remember { mutableStateOf(false) }
    var typing by remember { mutableStateOf(false) }
    var typed by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val state by tv.state.collectAsState()

    LaunchedEffect(Unit) {
        if (!irMode && ip.isNotBlank()) tv.connect(ip)
    }

    fun press(k: Key) {
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        if (irMode) ir.send(k.ir) else tv.sendKey(k.wifi)
    }

    // Types text the old-remote way: press a number key repeatedly (2 = A, B, C).
    fun multiTap(text: String) {
        if (busy) return
        busy = true
        scope.launch {
            var prev = -1
            for (ch in text.lowercase()) {
                if (ch.isDigit() && !irMode && state is TvState.Connected) {
                    // Wi-Fi: send the digit straight to the TV, no key cycling needed.
                    tv.sendText(ch.toString())
                    delay(250)
                    prev = -1
                    continue
                }
                val m = MultiTap[ch] ?: continue
                if (m.first == prev) delay(1200) // let the TV accept the previous letter first
                repeat(m.second) {
                    press(Keys.Digits[m.first])
                    delay(300)
                }
                prev = m.first
            }
            busy = false
        }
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
            // ---- Mode switch ----
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Panel)
                    .padding(4.dp),
            ) {
                ModeTab("Wi-Fi", !irMode, Modifier.weight(1f)) {
                    irMode = false; prefs.edit().putBoolean("ir", false).apply()
                }
                ModeTab("IR", irMode, Modifier.weight(1f)) {
                    irMode = true; prefs.edit().putBoolean("ir", true).apply()
                }
            }
            Spacer(Modifier.height(14.dp))

            // ---- Connection / status ----
            if (irMode) {
                val ok = ir.available
                StatusPill(
                    if (ok) "IR blaster ready. Point at the TV." else "This phone has no IR blaster. Use Wi-Fi mode.",
                    if (ok) Green else Red,
                )
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = ip,
                        onValueChange = { ip = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        label = { Text("TV IP address") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Accent,
                            unfocusedBorderColor = Color(0xFF2B3548),
                        ),
                    )
                    Spacer(Modifier.width(8.dp))
                    PillButton(if (scanning) "…" else "Scan") {
                        if (!scanning) {
                            scanning = true
                            scope.launch {
                                found = tv.scan(ctx)
                                if (found.isNotEmpty()) ip = found.first()
                                scanning = false
                            }
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    PillButton("Connect", filled = true) { if (ip.isNotBlank()) tv.connect(ip) }
                }
                Spacer(Modifier.height(10.dp))
                when (val s = state) {
                    is TvState.Connected -> StatusPill("Connected to ${s.ip}", Green)
                    TvState.Connecting -> StatusPill("Connecting… accept the popup on your TV", Accent)
                    is TvState.Failed -> StatusPill(s.msg, Red)
                    TvState.Idle -> StatusPill(
                        if (scanning) "Scanning…" else if (found.isEmpty()) "Not connected" else "Found: ${found.joinToString()}",
                        Muted,
                    )
                }
            }
            Spacer(Modifier.height(20.dp))

            // ---- Power / Source / Mute ----
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                KeyButton("Source", Modifier.size(width = 76.dp, height = 44.dp), RoundedCornerShape(22.dp), fontSize = 13) { press(Keys.Source) }
                KeyButton("PWR", Modifier.size(64.dp), CircleShape, color = Red, fontSize = 15) { press(Keys.Power) }
                KeyButton("Mute", Modifier.size(width = 76.dp, height = 44.dp), RoundedCornerShape(22.dp), fontSize = 13) { press(Keys.Mute) }
            }
            Spacer(Modifier.height(22.dp))

            // ---- D-pad ----
            Box(
                Modifier
                    .size(250.dp)
                    .clip(CircleShape)
                    .background(Panel)
                    .border(1.dp, Color(0xFF2B3548), CircleShape),
            ) {
                KeyButton("▲", Modifier.align(Alignment.TopCenter).padding(top = 6.dp).size(70.dp), CircleShape, color = Color.Transparent, repeat = true, fontSize = 22) { press(Keys.Up) }
                KeyButton("▼", Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp).size(70.dp), CircleShape, color = Color.Transparent, repeat = true, fontSize = 22) { press(Keys.Down) }
                KeyButton("◀", Modifier.align(Alignment.CenterStart).padding(start = 6.dp).size(70.dp), CircleShape, color = Color.Transparent, repeat = true, fontSize = 22) { press(Keys.Left) }
                KeyButton("▶", Modifier.align(Alignment.CenterEnd).padding(end = 6.dp).size(70.dp), CircleShape, color = Color.Transparent, repeat = true, fontSize = 22) { press(Keys.Right) }
                KeyButton("OK", Modifier.align(Alignment.Center).size(86.dp), CircleShape, color = Accent, fontSize = 20) { press(Keys.Ok) }
            }
            Spacer(Modifier.height(20.dp))

            // ---- Back / Home / Menu ----
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KeyButton("Back", Modifier.weight(1f).height(48.dp), RoundedCornerShape(16.dp), fontSize = 14) { press(Keys.Back) }
                KeyButton("Home", Modifier.weight(1f).height(48.dp), RoundedCornerShape(16.dp), fontSize = 14) { press(Keys.Home) }
                KeyButton("Menu", Modifier.weight(1f).height(48.dp), RoundedCornerShape(16.dp), fontSize = 14) { press(Keys.Menu) }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KeyButton("Info", Modifier.weight(1f).height(48.dp), RoundedCornerShape(16.dp), fontSize = 14) { press(Keys.Info) }
                KeyButton("Guide", Modifier.weight(1f).height(48.dp), RoundedCornerShape(16.dp), fontSize = 14) { press(Keys.Guide) }
                KeyButton("Exit", Modifier.weight(1f).height(48.dp), RoundedCornerShape(16.dp), fontSize = 14) { press(Keys.Exit) }
            }
            Spacer(Modifier.height(20.dp))

            // ---- Volume / Channel rockers ----
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Rocker("VOL", "+", "−", { press(Keys.VolUp) }, { press(Keys.VolDown) })
                Rocker("CH", "▲", "▼", { press(Keys.ChUp) }, { press(Keys.ChDown) })
            }
            Spacer(Modifier.height(20.dp))

            // ---- Apps (Wi-Fi only) ----
            if (!irMode) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Keys.Apps.forEach { (name, id) ->
                        KeyButton(name, Modifier.weight(1f).height(48.dp), RoundedCornerShape(16.dp), fontSize = 14) {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            tv.launchApp(id)
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }

            // ---- Keyboard ----
            PillButton(if (typing) "Hide keyboard" else "Keyboard") { typing = !typing }
            if (typing) {
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = typed,
                    onValueChange = { typed = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Type for the TV") },
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Accent,
                        unfocusedBorderColor = Color(0xFF2B3548),
                    ),
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!irMode) {
                        PillButton("Send", filled = true) {
                            if (typed.isNotEmpty()) {
                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                tv.sendText(typed)
                                typed = ""
                            }
                        }
                    }
                    PillButton(if (busy) "Typing…" else "Type like remote", filled = irMode) {
                        if (typed.isNotEmpty()) {
                            multiTap(typed)
                            typed = ""
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "First open the search box on the TV. Send types instantly (Wi-Fi). Type like remote presses the number keys for you, works in IR too. Letters, numbers and spaces.",
                    color = Muted,
                    fontSize = 12.sp,
                )
            }
            Spacer(Modifier.height(14.dp))

            // ---- Number pad ----
            PillButton(if (numbers) "Hide numbers" else "Numbers") { numbers = !numbers }
            if (numbers) {
                Spacer(Modifier.height(12.dp))
                val rows = listOf(listOf(1, 2, 3), listOf(4, 5, 6), listOf(7, 8, 9))
                rows.forEach { r ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        r.forEach { n ->
                            KeyButton(if (n == 1) "1" else "$n\n${Letters[n]}", Modifier.weight(1f).height(56.dp), RoundedCornerShape(16.dp), fontSize = 16) { press(Keys.Digits[n]) }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
                Row(Modifier.fillMaxWidth(0.66f), horizontalArrangement = Arrangement.Center) {
                    KeyButton("0\nspace", Modifier.fillMaxWidth().height(56.dp), RoundedCornerShape(16.dp), fontSize = 16) { press(Keys.Digits[0]) }
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun ModeTab(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) Accent else Color.Transparent)
            .pointerInput(Unit) { detectTapGestures { onClick() } }
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (selected) Color.White else Muted, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun StatusPill(text: String, color: Color) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(color.copy(alpha = 0.12f))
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
            .clip(RoundedCornerShape(14.dp))
            .background(if (filled) Accent else Panel)
            .pointerInput(Unit) { detectTapGestures { onClick() } }
            .padding(horizontal = 14.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Rocker(title: String, up: String, down: String, onUp: () -> Unit, onDown: () -> Unit) {
    Column(
        Modifier
            .width(96.dp)
            .clip(RoundedCornerShape(48.dp))
            .background(Panel)
            .border(1.dp, Color(0xFF2B3548), RoundedCornerShape(48.dp)),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        KeyButton(up, Modifier.fillMaxWidth().height(76.dp), RoundedCornerShape(48.dp), color = Color.Transparent, repeat = true, fontSize = 26, onClick = onUp)
        Text(title, color = Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        KeyButton(down, Modifier.fillMaxWidth().height(76.dp), RoundedCornerShape(48.dp), color = Color.Transparent, repeat = true, fontSize = 26, onClick = onDown)
    }
}

/** A remote button. Highlights while held; with [repeat] it keeps firing while you hold it. */
@Composable
private fun KeyButton(
    label: String,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    color: Color = Panel,
    repeat: Boolean = false,
    fontSize: Int = 16,
    onClick: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val current by rememberUpdatedState(onClick)
    var pressed by remember { mutableStateOf(false) }
    Box(
        modifier
            .clip(shape)
            .background(if (pressed) Accent.copy(alpha = 0.55f) else color)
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
        Text(label, color = Color.White, fontSize = fontSize.sp, fontWeight = FontWeight.SemiBold)
    }
}
