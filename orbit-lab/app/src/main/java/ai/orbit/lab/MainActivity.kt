package ai.orbit.lab

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color as AndroidColor
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.os.StatFs
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val Ink = Color(0xFF152238)
private val Muted = Color(0xFF718096)
private val Blue = Color(0xFF4779F5)
private val Mint = Color(0xFF23B99A)
private val Paper = Color(0xFFF4F7FB)
private val Line = Color(0xFFE4EAF2)
private val White = Color.White

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = AndroidColor.rgb(244, 247, 251)
        window.navigationBarColor = AndroidColor.rgb(244, 247, 251)
        if (Build.VERSION.SDK_INT >= 29) {
            window.isNavigationBarContrastEnforced = false
            window.isStatusBarContrastEnforced = false
        }
        setContent { OrbitApp() }
    }
}

private data class DeviceSnapshot(
    val model: String,
    val manufacturer: String,
    val android: String,
    val battery: Int,
    val batteryTemp: String,
    val batteryState: String,
    val storageUsed: String,
    val storageTotal: String,
    val memoryUsed: String,
    val memoryTotal: String,
    val network: String,
    val sensorCount: Int
)

private fun mb(bytes: Long): String = String.format(Locale.getDefault(), "%.1f GB", bytes / 1073741824.0)

private fun snapshot(context: Context): DeviceSnapshot {
    val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
    val percent = if (level >= 0 && scale > 0) (level * 100f / scale).roundToInt() else -1
    val temp = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0)?.div(10f) ?: 0f
    val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
    val batteryState = when (status) {
        BatteryManager.BATTERY_STATUS_CHARGING, BatteryManager.BATTERY_STATUS_FULL -> "En charge"
        BatteryManager.BATTERY_STATUS_DISCHARGING -> "Sur batterie"
        else -> "État inconnu"
    }

    val stat = StatFs(Environment.getDataDirectory().path)
    val totalStorage = stat.totalBytes
    val freeStorage = stat.availableBytes
    val usedStorage = (totalStorage - freeStorage).coerceAtLeast(0)

    val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val memory = ActivityManager.MemoryInfo().also { activityManager.getMemoryInfo(it) }
    val usedMemory = (memory.totalMem - memory.availMem).coerceAtLeast(0)

    val connectivity = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    val caps = connectivity.getNetworkCapabilities(connectivity.activeNetwork)
    val network = when {
        caps == null -> "Hors ligne"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Réseau mobile"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
        else -> "Connecté"
    }
    val sensors = (context.getSystemService(Context.SENSOR_SERVICE) as SensorManager).getSensorList(Sensor.TYPE_ALL)

    return DeviceSnapshot(
        model = Build.MODEL ?: "Appareil Android",
        manufacturer = Build.MANUFACTURER.orEmpty().replaceFirstChar { it.uppercase() },
        android = "Android ${Build.VERSION.RELEASE} • API ${Build.VERSION.SDK_INT}",
        battery = percent,
        batteryTemp = String.format(Locale.getDefault(), "%.1f °C", temp),
        batteryState = batteryState,
        storageUsed = mb(usedStorage),
        storageTotal = mb(totalStorage),
        memoryUsed = mb(usedMemory),
        memoryTotal = mb(memory.totalMem),
        network = network,
        sensorCount = sensors.size
    )
}

@Composable
private fun OrbitApp() {
    val context = LocalContext.current
    var page by remember { mutableStateOf(0) }
    var showScreenTest by remember { mutableStateOf(false) }
    var showTouchTest by remember { mutableStateOf(false) }
    var refresh by remember { mutableStateOf(0) }
    val device = remember(refresh) { snapshot(context) }

    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = Paper) {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.weight(1f)) {
                    when (page) {
                        0 -> HomePage(device, onRefresh = { refresh++ }, onShare = { shareReport(context, device) })
                        1 -> TestsPage(
                            onScreen = { showScreenTest = true },
                            onTouch = { showTouchTest = true },
                            onVibration = { runVibration(context) },
                            onSound = { runSoundTest() },
                            onShare = { shareReport(context, device) }
                        )
                        else -> SensorsPage()
                    }
                }
                NavigationBar(
                    containerColor = White,
                    tonalElevation = 0.dp,
                    windowInsets = WindowInsets.navigationBars
                ) {
                    NavigationBarItem(selected = page == 0, onClick = { page = 0 }, icon = { Text("◉") }, label = { Text("Appareil") })
                    NavigationBarItem(selected = page == 1, onClick = { page = 1 }, icon = { Text("✦") }, label = { Text("Tests") })
                    NavigationBarItem(selected = page == 2, onClick = { page = 2 }, icon = { Text("⌁") }, label = { Text("Capteurs") })
                }
            }
        }
    }

    if (showScreenTest) ScreenColorTest(onClose = { showScreenTest = false })
    if (showTouchTest) TouchGridTest(onClose = { showTouchTest = false })
}

@Composable
private fun HomePage(device: DeviceSnapshot, onRefresh: () -> Unit, onShare: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Column {
                Text("ORBIT", color = Ink, fontSize = 25.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp)
                Text("MOBILE LAB  /  FIELD DIAGNOSTICS", color = Muted, fontSize = 9.sp, letterSpacing = 1.4.sp)
            }
            Box(
                modifier = Modifier.clip(CircleShape).background(Color(0xFFE5F7F2)).padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text("● SYSTÈME ACTIF", color = Mint, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
        }

        Box(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
                .background(Brush.linearGradient(listOf(Color(0xFFEAF2FF), Color(0xFFFDFEFF), Color(0xFFE6F8F4))))
                .border(1.dp, White, RoundedCornerShape(28.dp)).padding(20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                OrbitOrb()
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("CENTRE DE CONTRÔLE", color = Blue, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                    Text(device.model, color = Ink, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${device.manufacturer}  •  ${device.android}", color = Muted, fontSize = 10.sp)
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricCard("BATTERIE", if (device.battery >= 0) "${device.battery}%" else "—", device.batteryState, Modifier.weight(1f), if (device.battery in 0..15) Color(0xFFD97757) else Mint)
            MetricCard("STOCKAGE", device.storageUsed, "utilisés", Modifier.weight(1f), Blue)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricCard("MÉMOIRE RAM", device.memoryUsed, "sur ${device.memoryTotal}", Modifier.weight(1f), Color(0xFF8A6CE0))
            MetricCard("TEMP. BATTERIE", device.batteryTemp, "température mesurée", Modifier.weight(1f), Color(0xFFDB9A3A))
        }

        SectionHeading("ÉTAT DU TÉLÉPHONE", "Données système en direct")
        InfoRow("Connexion", device.network, "↗")
        InfoRow("Capteurs détectés", "${device.sensorCount}", "⌁")
        InfoRow("Version", device.android, "◈")
        InfoRow("Espace total", device.storageTotal, "▤")

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onRefresh,
                modifier = Modifier.weight(1f).height(50.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Ink)
            ) { Text("Actualiser") }
            Button(
                onClick = onShare,
                modifier = Modifier.weight(1f).height(50.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Blue)
            ) { Text("Exporter le rapport") }
        }
        Text("Analyse locale • Aucune donnée envoyée • ${DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date())}", color = Muted, fontSize = 9.sp)
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun OrbitOrb() {
    Canvas(modifier = Modifier.size(82.dp)) {
        val c = Offset(size.width / 2, size.height / 2)
        drawCircle(Brush.radialGradient(listOf(Color(0xFFBDE8FF), Color(0xFF6F9FFF), Color(0xFF4779F5))), radius = size.minDimension * .42f, center = c)
        drawCircle(Color.White.copy(alpha = .65f), radius = size.minDimension * .22f, center = Offset(c.x - 8.dp.toPx(), c.y - 10.dp.toPx()))
        drawCircle(Color.White.copy(alpha = .75f), radius = 2.5.dp.toPx(), center = Offset(c.x + 20.dp.toPx(), c.y - 22.dp.toPx()))
    }
}

@Composable
private fun MetricCard(label: String, value: String, detail: String, modifier: Modifier, accent: Color) {
    Column(
        modifier = modifier.clip(RoundedCornerShape(20.dp)).background(White).border(1.dp, Line, RoundedCornerShape(20.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Text(label, color = Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = .7.sp)
        Text(value, color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(accent))
            Text(detail, color = Muted, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun SectionHeading(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = .7.sp)
        Text(subtitle, color = Muted, fontSize = 10.sp)
    }
}

@Composable
private fun InfoRow(label: String, value: String, symbol: String) {
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(White).border(1.dp, Line, RoundedCornerShape(15.dp)).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(symbol, color = Blue, fontSize = 17.sp, modifier = Modifier.width(30.dp))
        Text(label, color = Muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Text(value, color = Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun TestsPage(
    onScreen: () -> Unit,
    onTouch: () -> Unit,
    onVibration: () -> Unit,
    onSound: () -> Unit,
    onShare: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("DIAGNOSTIC", color = Ink, fontSize = 25.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
        Text("Des tests rapides, directement sur le téléphone.", color = Muted, fontSize = 12.sp)
        TestTile("01", "Écran & pixels", "Affiche cinq couleurs plein écran pour repérer les pixels anormaux.", "LANCER LE TEST", onScreen)
        TestTile("02", "Surface tactile", "Parcours une grille pour vérifier les zones tactiles de l'écran.", "TESTER LE TACTILE", onTouch)
        TestTile("03", "Vibration", "Déclenche une courte vibration pour vérifier le moteur haptique.", "TESTER", onVibration)
        TestTile("04", "Haut-parleur", "Émet un signal sonore bref pour vérifier la sortie audio.", "ÉCOUTER", onSound)
        TestTile("05", "Rapport client", "Prépare un résumé partageable des informations de l'appareil.", "GÉNÉRER", onShare)
        Text("Les tests visuels et sonores demandent une vérification humaine. ORBIT ne déclare pas automatiquement un composant défectueux.", color = Muted, fontSize = 10.sp)
    }
}

@Composable
private fun TestTile(number: String, title: String, description: String, actionLabel: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(White).border(1.dp, Line, RoundedCornerShape(20.dp)).padding(15.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(13.dp)).background(Color(0xFFEDF3FF)), contentAlignment = Alignment.Center) {
            Text(number, color = Blue, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(description, color = Muted, fontSize = 10.sp, lineHeight = 15.sp)
            Text(actionLabel, color = Blue, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable(onClick = onClick).padding(top = 5.dp))
        }
    }
}

@Composable
private fun SensorsPage() {
    val context = LocalContext.current
    var reading by remember { mutableStateOf("En attente des mesures…") }
    val manager = remember { context.getSystemService(Context.SENSOR_SERVICE) as SensorManager }
    val accelerometer = remember { manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) }
    val sensors = remember { manager.getSensorList(Sensor.TYPE_ALL) }

    DisposableEffect(accelerometer) {
        if (accelerometer != null) {
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    reading = "X  ${"%.2f".format(Locale.getDefault(), event.values[0])}   •   Y  ${"%.2f".format(Locale.getDefault(), event.values[1])}   •   Z  ${"%.2f".format(Locale.getDefault(), event.values[2])} m/s²"
                }
                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
            manager.registerListener(listener, accelerometer, SensorManager.SENSOR_DELAY_UI)
            onDispose { manager.unregisterListener(listener) }
        } else {
            onDispose { }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("SENSEURS", color = Ink, fontSize = 25.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
        Text("Les instruments intégrés à ton téléphone.", color = Muted, fontSize = 12.sp)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Brush.linearGradient(listOf(Color(0xFFEAF2FF), White))).border(1.dp, Line, RoundedCornerShape(22.dp)).padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("ACCÉLÉROMÈTRE EN DIRECT", color = Blue, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Text(reading, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text("Bouge doucement ton téléphone pour voir les valeurs évoluer.", color = Muted, fontSize = 10.sp)
        }
        SectionHeading("CAPTEURS DISPONIBLES", "${sensors.size} détecté(s) par Android")
        sensors.forEach { sensor ->
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(White).border(1.dp, Line, RoundedCornerShape(14.dp)).padding(13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(Mint))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(sensor.name, color = Ink, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(sensor.vendor, color = Muted, fontSize = 9.sp)
                }
                Text(if (sensor.isWakeUpSensor) "WAKE" else "OK", color = Blue, fontSize = 8.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ScreenColorTest(onClose: () -> Unit) {
    val colors = listOf(Color.Black, Color.White, Color.Red, Color.Green, Color.Blue, Color(0xFF808080))
    val names = listOf("NOIR", "BLANC", "ROUGE", "VERT", "BLEU", "GRIS")
    var index by remember { mutableStateOf(0) }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier.fillMaxSize().background(colors[index]).clickable { index = (index + 1) % colors.size }.padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Text(names[index], color = if (index == 1 || index == 3) Color.DarkGray else Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                Text("Touche l'écran pour continuer", color = if (index == 1 || index == 3) Color.DarkGray else Color.White, fontSize = 11.sp)
                TextButton(onClick = onClose) { Text("TERMINER", color = if (index == 1 || index == 3) Color.DarkGray else Color.White) }
            }
        }
    }
}

@Composable
private fun TouchGridTest(onClose: () -> Unit) {
    val points = remember { mutableStateListOf<Offset>() }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color(0xFFF9FBFF))) {
            Canvas(
                Modifier.fillMaxSize().pointerInput(Unit) {
                    detectTapGestures { point ->
                        points.add(point)
                    }
                }
            ) {
                val stepX = size.width / 5f
                val stepY = size.height / 9f
                for (i in 1..4) drawLine(Color(0xFFD6E1F0), Offset(stepX * i, 0f), Offset(stepX * i, size.height), 1.dp.toPx())
                for (i in 1..8) drawLine(Color(0xFFD6E1F0), Offset(0f, stepY * i), Offset(size.width, stepY * i), 1.dp.toPx())
                points.forEach { drawCircle(Blue, radius = 9.dp.toPx(), center = it) }
            }
            Column(Modifier.align(Alignment.TopCenter).padding(top = 52.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("TEST TACTILE", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("${points.size} zone(s) touchée(s)", color = Muted, fontSize = 11.sp)
            }
            Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 42.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(onClick = { points.clear() }) { Text("EFFACER") }
                Button(onClick = onClose, colors = ButtonDefaults.buttonColors(containerColor = Ink)) { Text("TERMINER") }
            }
        }
    }
}

private fun runVibration(context: Context) {
    val vibrator = if (Build.VERSION.SDK_INT >= 31) {
        context.getSystemService(VibratorManager::class.java).defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    }
    if (Build.VERSION.SDK_INT >= 26) vibrator.vibrate(VibrationEffect.createOneShot(350, VibrationEffect.DEFAULT_AMPLITUDE))
    else {
        @Suppress("DEPRECATION")
        vibrator.vibrate(350)
    }
}

private fun runSoundTest() {
    val tone = ToneGenerator(AudioManager.STREAM_MUSIC, 75)
    tone.startTone(ToneGenerator.TONE_PROP_BEEP, 400)
    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ tone.release() }, 500)
}

private fun shareReport(context: Context, device: DeviceSnapshot) {
    val report = """
        ORBIT MOBILE LAB — RAPPORT APPAREIL
        Date : ${DateFormat.getDateTimeInstance().format(Date())}

        Appareil : ${device.manufacturer} ${device.model}
        Système : ${device.android}
        Batterie : ${if (device.battery >= 0) "${device.battery}%" else "Indisponible"}
        Température batterie : ${device.batteryTemp}
        État : ${device.batteryState}
        Stockage utilisé : ${device.storageUsed} / ${device.storageTotal}
        RAM utilisée : ${device.memoryUsed} / ${device.memoryTotal}
        Réseau : ${device.network}
        Capteurs détectés : ${device.sensorCount}

        Rapport généré localement par ORBIT. Les tests physiques nécessitent une vérification manuelle.
    """.trimIndent()
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "Rapport diagnostic ORBIT — ${device.model}")
        putExtra(Intent.EXTRA_TEXT, report)
    }
    context.startActivity(Intent.createChooser(intent, "Partager le rapport"))
}
