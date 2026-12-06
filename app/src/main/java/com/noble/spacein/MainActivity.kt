package com.noble.spacein

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.graphics.drawable.toBitmap
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.delay

val LocalAccent = compositionLocalOf { Color(0xFF7C5CFF) }
val Dim = Color(0xB3FFFFFF)

fun Modifier.glass(r: Dp = 24.dp, tint: Color = Color.Transparent): Modifier {
    val s = RoundedCornerShape(r)
    return this.clip(s)
        .background(Brush.linearGradient(listOf(Color(0x40FFFFFF), Color(0x12FFFFFF))))
        .background(tint)
        .border(1.dp, Brush.linearGradient(listOf(Color(0x99FFFFFF), Color(0x1AFFFFFF))), s)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent { MaterialTheme { SpaceApp() } }
    }
}

@Composable
fun Backdrop(content: @Composable BoxScope.() -> Unit) {
    val acc = LocalAccent.current
    Box(Modifier.fillMaxSize().background(Color(0xFF070914)).drawBehind {
        val c1 = Offset(size.width * .15f, size.height * .12f); val r1 = size.width * .85f
        drawCircle(Brush.radialGradient(listOf(acc.copy(alpha = .55f), Color.Transparent), c1, r1), r1, c1)
        val c2 = Offset(size.width * .95f, size.height * .6f); val r2 = size.width * .75f
        drawCircle(Brush.radialGradient(listOf(Color(0xFF00D4FF).copy(alpha = .30f), Color.Transparent), c2, r2), r2, c2)
        val c3 = Offset(size.width * .2f, size.height * .95f); val r3 = size.width * .6f
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFF4D8D).copy(alpha = .22f), Color.Transparent), c3, r3), r3, c3)
    }, content = content)
}

@Composable
fun SpaceApp() {
    val ctx = LocalContext.current
    var accIdx by remember { mutableStateOf(Store.accent(ctx)) }
    var splash by remember { mutableStateOf(true) }
    var introPkg by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { delay(2200); splash = false }
    CompositionLocalProvider(LocalAccent provides Color(Store.accents[accIdx])) {
        Backdrop {
            Crossfade(splash, label = "s") { if (it) Splash() else Main(accIdx, { accIdx = it; Store.setAccent(ctx, it) }) { p -> if (Store.intro(ctx)) introPkg = p else launchGame(ctx, p) } }
            introPkg?.let { p -> GameIntro(p) { introPkg = null; launchGame(ctx, p) } }
        }
    }
}

@Composable
fun Splash() {
    val acc = LocalAccent.current
    val sc = remember { Animatable(.5f) }; val al = remember { Animatable(0f) }
    LaunchedEffect(Unit) { al.animateTo(1f, tween(900)); }
    LaunchedEffect(Unit) { sc.animateTo(1f, spring(.45f, 80f)) }
    val rot by rememberInfiniteTransition(label = "r").animateFloat(0f, 360f, infiniteRepeatable(tween(3500, easing = LinearEasing)), label = "rot")
    Column(Modifier.fillMaxSize().alpha(al.value).scale(sc.value), Arrangement.Center, Alignment.CenterHorizontally) {
        Box(Modifier.size(130.dp).glass(65.dp, acc.copy(alpha = .25f)), Alignment.Center) {
            Text("✦", fontSize = 56.sp, color = Color.White, modifier = Modifier.rotate(rot))
        }
        Spacer(Modifier.height(28.dp))
        Text("SPACEIN", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = 10.sp)
        Text("GAME BOOSTER", color = Dim, fontSize = 12.sp, letterSpacing = 6.sp)
    }
}

@Composable
fun Main(accIdx: Int, onAccent: (Int) -> Unit, onLaunch: (String) -> Unit) {
    var tab by remember { mutableStateOf(0) }
    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        Box(Modifier.weight(1f)) {
            when (tab) { 0 -> HomeScreen({ tab = 1 }, onLaunch); 1 -> GamesScreen(onLaunch); else -> SettingsScreen(accIdx, onAccent) }
        }
        NavBar(tab) { tab = it }
    }
}

@Composable
fun NavBar(sel: Int, on: (Int) -> Unit) {
    val acc = LocalAccent.current
    val items = listOf("🏠" to "Home", "🎮" to "Game", "⚙️" to "Settings")
    Row(Modifier.padding(16.dp).fillMaxWidth().glass(32.dp).padding(6.dp)) {
        items.forEachIndexed { i, (ic, t) ->
            Column(Modifier.weight(1f).clip(RoundedCornerShape(26.dp))
                .background(if (i == sel) acc.copy(alpha = .38f) else Color.Transparent)
                .clickable(remember { MutableInteractionSource() }, null) { on(i) }.padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text(ic, fontSize = 20.sp); Text(t, fontSize = 11.sp, color = if (i == sel) Color.White else Dim)
            }
        }
    }
}

@Composable
fun rememberResumeTick(): Int {
    var t by remember { mutableStateOf(0) }
    val o = LocalLifecycleOwner.current
    DisposableEffect(o) { val ob = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) t++ }; o.lifecycle.addObserver(ob); onDispose { o.lifecycle.removeObserver(ob) } }
    return t
}

@Composable
fun H(t: String, sub: String? = null) {
    Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
        Text(t, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        if (sub != null) Text(sub, color = Dim, fontSize = 13.sp)
    }
}

@Composable
fun HomeScreen(toGames: () -> Unit, onLaunch: (String) -> Unit) {
    val ctx = LocalContext.current; val acc = LocalAccent.current
    val tick = rememberResumeTick()
    val perms = remember(tick) { listOf("Tampil di atas aplikasi" to Perm.overlay(ctx), "Ubah setelan sistem" to Perm.write(ctx), "Jangan Ganggu" to Perm.dnd(ctx), "Aksesibilitas (SS & Makro)" to Perm.acc(ctx), "Mikrofon" to Perm.mic(ctx)) }
    val ready = perms.count { it.second }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 8.dp)) {
        item { H("Spacein", "Ringankan game berat, main lebih licin") }
        item {
            Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().glass(30.dp, acc.copy(alpha = .18f)).padding(22.dp)) {
                Text("Siap tempur", color = Dim, fontSize = 12.sp, letterSpacing = 3.sp)
                Text("$ready / ${perms.size} izin aktif", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(14.dp))
                Box(Modifier.clip(RoundedCornerShape(18.dp)).background(acc).clickable { toGames() }.padding(horizontal = 22.dp, vertical = 12.dp)) {
                    Text("Pilih Game & Mulai", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
        item {
            val st = remember(tick) { deviceStats(ctx) }
            Row(Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
                listOf("🧠" to "${st.first} MB bebas", "🔋" to "${st.second}%", "🌡" to "${st.third}°C").forEach { (i, t) ->
                    Column(Modifier.weight(1f).padding(4.dp).glass(20.dp).padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) { Text(i, fontSize = 20.sp); Text(t, color = Color.White, fontSize = 12.sp) } }
            }
        }
        item {
            val last = remember(tick) { Store.last(ctx)?.takeIf { runCatching { ctx.packageManager.getApplicationInfo(it, 0) }.isSuccess } }
            if (last != null) {
                val pm = ctx.packageManager
                Row(Modifier.padding(horizontal = 16.dp).fillMaxWidth().glass(24.dp).clickable { onLaunch(last) }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    runCatching { pm.getApplicationIcon(last).toBitmap(96, 96).asImageBitmap() }.getOrNull()?.let { Image(it, null, Modifier.size(46.dp).clip(RoundedCornerShape(12.dp))) }
                    Column(Modifier.weight(1f).padding(start = 12.dp)) { Text("Lanjut main", color = Dim, fontSize = 11.sp); Text(pm.getApplicationLabel(pm.getApplicationInfo(last, 0)).toString(), color = Color.White, fontWeight = FontWeight.Bold) }
                    Text("▶", color = acc, fontSize = 22.sp)
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)); Text("Fitur di dalam game", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 20.dp)) }
        val feats = listOf("🚀" to "Boost RAM", "🧊" to "Layar Licin", "🎮" to "Grafik MC", "🔕" to "Mode Fokus", "📸" to "Screenshot", "👆" to "Makro Tap", "🎯" to "Crosshair", "📊" to "FPS Meter", "🧾" to "HUD Info", "🔦" to "Senter", "⏳" to "Timer", "🎵" to "Kontrol Musik", "👁️" to "Filter Mata", "🎙️" to "Ubah Suara", "💡" to "Layar Nyala", "🔒" to "Kunci Rotasi")
        items(feats.chunked(2)) { r ->
            Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                r.forEach { (i, n) -> Row(Modifier.weight(1f).padding(4.dp).glass(20.dp).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(i, fontSize = 22.sp); Spacer(Modifier.width(10.dp)); Text(n, color = Color.White, fontSize = 14.sp) } }
            }
        }
        item {
            Spacer(Modifier.height(12.dp))
            Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().glass(24.dp).padding(18.dp)) {
                Text("Status izin", color = Color.White, fontWeight = FontWeight.Bold)
                perms.forEach { (n, ok) -> Text((if (ok) "✅  " else "⬜  ") + n, color = if (ok) Color.White else Dim, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp)) }
                Text("Atur izin di tab Settings.", color = Dim, fontSize = 11.sp, modifier = Modifier.padding(top = 10.dp))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GamesScreen(onLaunch: (String) -> Unit) {
    val ctx = LocalContext.current; val acc = LocalAccent.current
    var games by remember { mutableStateOf(Store.games(ctx)) }
    var pick by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        H("Game", "Tap untuk main dengan Spacein • tahan untuk hapus")
        if (games.isEmpty()) {
            Column(Modifier.padding(16.dp).fillMaxWidth().glass(30.dp).padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("🛸", fontSize = 56.sp); Spacer(Modifier.height(8.dp))
                Text("Belum ada game", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("Tambahkan game dari HP kamu, misal Mobile Legends.", color = Dim, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 8.dp))
                Box(Modifier.clip(RoundedCornerShape(18.dp)).background(acc).clickable { pick = true }.padding(horizontal = 26.dp, vertical = 13.dp)) {
                    Text("＋ Add Game", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        } else {
            LazyVerticalGrid(GridCells.Fixed(3), contentPadding = PaddingValues(12.dp)) {
                items(games) { pkg ->
                    val pm = ctx.packageManager
                    val info = remember(pkg) { runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull() }
                    val icon = remember(pkg) { info?.let { runCatching { pm.getApplicationIcon(it).toBitmap(128, 128).asImageBitmap() }.getOrNull() } }
                    Column(Modifier.padding(5.dp).glass(22.dp).combinedClickable(onClick = { onLaunch(pkg) }, onLongClick = { games = games - pkg; Store.setGames(ctx, games) }).padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        if (icon != null) Image(icon, null, Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)))
                        Spacer(Modifier.height(6.dp))
                        Text(info?.let { pm.getApplicationLabel(it).toString() } ?: pkg, color = Color.White, fontSize = 11.sp, maxLines = 1, textAlign = TextAlign.Center)
                    }
                }
                item {
                    Column(Modifier.padding(5.dp).glass(22.dp, acc.copy(alpha = .2f)).clickable { pick = true }.padding(12.dp).heightIn(min = 92.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                        Text("＋", fontSize = 28.sp, color = Color.White); Text("Add Game", color = Color.White, fontSize = 11.sp)
                    }
                }
            }
        }
    }
    if (pick) Picker(games, { pick = false }) { games = games + it; Store.setGames(ctx, games); pick = false }
}

@Composable
fun Picker(added: List<String>, close: () -> Unit, choose: (String) -> Unit) {
    val ctx = LocalContext.current; val pm = ctx.packageManager
    val apps = remember {
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .filter { it.first != ctx.packageName && it.first !in added }.distinctBy { it.first }.sortedBy { it.second.lowercase() }
    }
    Dialog(close) {
        Column(Modifier.fillMaxWidth().heightIn(max = 560.dp).glass(30.dp, Color(0xDD0B0E24)).padding(18.dp)) {
            Text("Pilih game", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text("Aplikasi di HP kamu", color = Dim, fontSize = 12.sp, modifier = Modifier.padding(bottom = 10.dp))
            LazyColumn {
                items(apps) { (pkg, name) ->
                    val icon = remember(pkg) { runCatching { pm.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap() }.getOrNull() }
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).glass(18.dp).clickable { choose(pkg) }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (icon != null) Image(icon, null, Modifier.size(42.dp).clip(RoundedCornerShape(11.dp)))
                        Spacer(Modifier.width(12.dp)); Text(name, color = Color.White, fontSize = 14.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(accIdx: Int, onAccent: (Int) -> Unit) {
    val ctx = LocalContext.current; val acc = LocalAccent.current
    val tick = rememberResumeTick()
    var intro by remember { mutableStateOf(Store.intro(ctx)) }
    var side by remember { mutableStateOf(Store.side(ctx)) }
    val micL = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}
    fun open(u: String) = ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    @Composable fun Card(t: String, c: @Composable ColumnScope.() -> Unit) =
        Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().glass(26.dp).padding(18.dp)) { Text(t, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp); Spacer(Modifier.height(10.dp)); c() }
    @Composable fun PermRow(n: String, ok: Boolean, go: () -> Unit) =
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = go).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(n, color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f)); Text(if (ok) "Aktif ✅" else "Izinkan ›", color = if (ok) Color(0xFF35F2A0) else acc, fontSize = 13.sp) }
    key(tick) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 8.dp)) {
            item { H("Settings", "Tampilan & izin aplikasi Spacein") }
            item { Card("Tampilan") {
                Text("Warna aksen", color = Dim, fontSize = 12.sp)
                Row(Modifier.padding(vertical = 10.dp)) { Store.accents.forEachIndexed { i, c -> Box(Modifier.padding(end = 14.dp).size(38.dp).clip(CircleShape).background(Color(c)).border(if (i == accIdx) 3.dp else 1.dp, if (i == accIdx) Color.White else Color(0x55FFFFFF), CircleShape).clickable { onAccent(i) }) } }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text("Intro Spacein di game", color = Color.White, fontSize = 14.sp); Text("Tampil dulu sebelum intro game", color = Dim, fontSize = 11.sp) }
                    Switch(intro, { intro = it; Store.setIntro(ctx, it) }, colors = SwitchDefaults.colors(checkedTrackColor = acc))
                }
            } }
            item { Card("Panel di dalam game") {
                Text("Arah muncul panel", color = Dim, fontSize = 12.sp)
                Row(Modifier.padding(top = 10.dp)) { listOf("Kanan", "Kiri", "Atas").forEachIndexed { i, n ->
                    Box(Modifier.padding(end = 10.dp).glass(16.dp, if (i == side) acc.copy(alpha = .45f) else Color.Transparent).clickable { side = i; Store.setSide(ctx, i) }.padding(horizontal = 18.dp, vertical = 10.dp)) { Text(n, color = Color.White, fontSize = 13.sp) } } }
            } }
            item { Card("Izin") {
                PermRow("Tampil di atas aplikasi", Perm.overlay(ctx)) { Perm.openOverlay(ctx) }
                PermRow("Ubah setelan sistem", Perm.write(ctx)) { Perm.openWrite(ctx) }
                PermRow("Jangan Ganggu", Perm.dnd(ctx)) { Perm.openDnd(ctx) }
                PermRow("Aksesibilitas (SS & Makro)", Perm.acc(ctx)) { Perm.openAcc(ctx) }
                PermRow("Mikrofon & Notifikasi", Perm.mic(ctx)) { micL.launch(arrayOf(android.Manifest.permission.RECORD_AUDIO, android.Manifest.permission.POST_NOTIFICATIONS)) }
            } }
            item { Card("Tentang Spacein") {
                listOf("Aplikasi" to "Spacein", "Versi" to "1.0.0", "Pengembang" to "azribahtiar").forEach { (a, b) ->
                    Row(Modifier.padding(vertical = 3.dp)) { Text(a, color = Dim, fontSize = 13.sp, modifier = Modifier.weight(1f)); Text(b, color = Color.White, fontSize = 13.sp) } }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Box(Modifier.weight(1f).padding(end = 6.dp).glass(16.dp).clickable { open("https://www.tiktok.com/@realajriinii") }.padding(12.dp), Alignment.Center) { Text("TikTok\n@realajriinii", color = Color.White, fontSize = 12.sp, textAlign = TextAlign.Center) }
                    Box(Modifier.weight(1f).padding(start = 6.dp).glass(16.dp).clickable { open("https://t.me/nobledevelopment") }.padding(12.dp), Alignment.Center) { Text("Telegram\n@nobledevelopment", color = Color.White, fontSize = 12.sp, textAlign = TextAlign.Center) }
                }
                Box(Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(18.dp)).background(acc).clickable { open("https://wa.me/62895629156497?text=" + Uri.encode("min send qr gw mau traktir 😋")) }.padding(14.dp), Alignment.Center) {
                    Text("☕ Traktir Admin", color = Color.White, fontWeight = FontWeight.Bold) }
            } }
        }
    }
}

fun deviceStats(c: Context): Triple<Long, Int, Float> {
    val am = c.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
    val mi = android.app.ActivityManager.MemoryInfo(); am.getMemoryInfo(mi)
    val b = c.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    return Triple(mi.availMem / 1048576, b?.getIntExtra("level", 0) ?: 0, (b?.getIntExtra("temperature", 0) ?: 0) / 10f)
}

@Composable
fun GameIntro(pkg: String, done: () -> Unit) {
    val ctx = LocalContext.current; val acc = LocalAccent.current; val pm = ctx.packageManager
    val icon = remember(pkg) { runCatching { pm.getApplicationIcon(pkg).toBitmap(160, 160).asImageBitmap() }.getOrNull() }
    val name = remember(pkg) { runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrDefault("Game") }
    val prog = remember { Animatable(0f) }; val al = remember { Animatable(0f) }; val sc = remember { Animatable(.6f) }
    LaunchedEffect(pkg) { al.animateTo(1f, tween(500)) }
    LaunchedEffect(pkg) { sc.animateTo(1f, spring(.5f, 90f)) }
    LaunchedEffect(pkg) { prog.animateTo(1f, tween(1700, easing = FastOutSlowInEasing)); delay(250); done() }
    val rot by rememberInfiniteTransition(label = "g").animateFloat(0f, 360f, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "gr")
    Box(Modifier.fillMaxSize().background(Color(0xFF05060F)).clickable(remember { MutableInteractionSource() }, null) {}, Alignment.Center) {
        Column(Modifier.alpha(al.value).scale(sc.value), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(120.dp).glass(60.dp, acc.copy(alpha = .25f)), Alignment.Center) { Text("✦", fontSize = 50.sp, color = Color.White, modifier = Modifier.rotate(rot)) }
            Spacer(Modifier.height(24.dp))
            Text("SPACEIN", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = 10.sp)
            Text("GAME BOOSTER", color = Dim, fontSize = 11.sp, letterSpacing = 6.sp)
            Spacer(Modifier.height(36.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) Image(icon, null, Modifier.size(34.dp).clip(RoundedCornerShape(9.dp)))
                Spacer(Modifier.width(10.dp)); Text("Menyiapkan $name", color = Color.White, fontSize = 14.sp)
            }
            Spacer(Modifier.height(14.dp))
            Box(Modifier.width(220.dp).height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x33FFFFFF))) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(prog.value).background(acc))
            }
        }
    }
}
