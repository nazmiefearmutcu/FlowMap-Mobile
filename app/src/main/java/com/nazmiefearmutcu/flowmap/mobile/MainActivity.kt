package com.nazmiefearmutcu.flowmap.mobile

import com.nazmiefearmutcu.flowmap.mobile.core.tr
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import com.nazmiefearmutcu.flowmap.mobile.assistant.Bridge
import com.nazmiefearmutcu.flowmap.mobile.assistant.Nav
import com.nazmiefearmutcu.flowmap.mobile.data.AppGraph
import com.nazmiefearmutcu.flowmap.mobile.ui.screens.assistant.AssistantScreen
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import com.nazmiefearmutcu.flowmap.mobile.ui.brand.PixelLogoIcon
import com.nazmiefearmutcu.flowmap.mobile.ui.brand.PixelWordmark
import com.nazmiefearmutcu.flowmap.mobile.ui.screens.chart.ChartScreen
import com.nazmiefearmutcu.flowmap.mobile.ui.screens.home.HomeScreen
import com.nazmiefearmutcu.flowmap.mobile.ui.screens.markets.MarketsScreen
import com.nazmiefearmutcu.flowmap.mobile.ui.screens.me.MeScreen
import com.nazmiefearmutcu.flowmap.mobile.ui.screens.news.NewsScreen
import com.nazmiefearmutcu.flowmap.mobile.ui.theme.Fm
import com.nazmiefearmutcu.flowmap.mobile.ui.theme.FlowMapTheme
import com.nazmiefearmutcu.flowmap.mobile.ui.theme.FmPalette
import com.nazmiefearmutcu.flowmap.mobile.ui.theme.Palettes

class MainActivity : ComponentActivity() {
    /** Symbol to open on the chart, from a tapped alert notification. */
    private val openSymbol = mutableStateOf<String?>(null)

    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r -> asked?.complete(r.values.all { it }) }

    /** Android's permission dialog, for the assistant's tools. */
    private suspend fun ask(list: List<String>): Boolean = withContext(Dispatchers.Main) {
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return@withContext false
        val d = CompletableDeferred<Boolean>().also { asked = it }
        permissions.launch(list.toTypedArray())
        withTimeoutOrNull(120_000L) { d.await() } ?: false
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra("open_symbol")?.let { openSymbol.value = it }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        intent?.getStringExtra("open_symbol")?.let { openSymbol.value = it }
        Bridge.ask = ::ask
        applyBars(Fm.palette)
        setContent {
            val s = AppGraph.settings
            val mode by s.theme.collectAsState()
            val accent by s.accent.collectAsState()
            val style by s.colorStyle.collectAsState()
            val redUp by s.redUp.collectAsState()
            val customAccent by s.customAccent.collectAsState()
            val customUp by s.customUp.collectAsState()
            val customDown by s.customDown.collectAsState()
            val systemDark = isSystemInDarkTheme()
            val palette = remember(mode, accent, systemDark, customAccent) {
                Palettes.build(mode, accent, systemDark, if (customAccent != 0) androidx.compose.ui.graphics.Color(customAccent) else null)
            }
            val up = if (customUp != 0) androidx.compose.ui.graphics.Color(customUp) else androidx.compose.ui.graphics.Color.Unspecified
            val down = if (customDown != 0) androidx.compose.ui.graphics.Color(customDown) else androidx.compose.ui.graphics.Color.Unspecified
            // Applied during composition so this frame already draws with it, and again as a side
            // effect so screens composed earlier are invalidated through a normal snapshot write.
            Fm.apply(palette, style, redUp, up, down)
            androidx.compose.runtime.SideEffect { Fm.apply(palette, style, redUp, up, down) }
            LaunchedEffect(palette) { applyBars(palette) }
            FlowMapTheme(palette) { FlowMapRoot(openSymbol) }
        }
    }

    /** Status and navigation bar colours follow the theme. */
    private fun applyBars(p: FmPalette) {
        enableEdgeToEdge(
            statusBarStyle = if (p.dark) SystemBarStyle.dark(p.bg.toArgb()) else SystemBarStyle.light(p.bg.toArgb(), p.text.toArgb()),
            navigationBarStyle = if (p.dark) SystemBarStyle.dark(p.surface.toArgb()) else SystemBarStyle.light(p.surface.toArgb(), p.text.toArgb()),
        )
    }

    override fun onStart() {
        super.onStart()
        AppGraph.setForeground(true)
    }

    override fun onStop() {
        AppGraph.setForeground(false)
        super.onStop()
    }

    private companion object {
        /** Outlives the activity, so a rotation while the dialog is open does not lose the answer. */
        var asked: CompletableDeferred<Boolean>? = null
    }
}

private enum class Dest(private val labelEn: String, val icon: ImageVector) {
    HOME("Home", Icons.Default.Home),
    MARKETS("Markets", Icons.Default.BarChart),
    CHART("Chart", Icons.Default.ShowChart),
    NEWS("News", Icons.AutoMirrored.Filled.Article),
    ME("Me", Icons.Default.Person);


    val label: String get() = com.nazmiefearmutcu.flowmap.mobile.core.tr(labelEn, when (this) { HOME -> "Ana sayfa"; MARKETS -> "Piyasalar"; CHART -> "Grafik"; NEWS -> "Haberler"; ME -> "Profil" })
}

@Composable
private fun FlowMapRoot(openSymbol: MutableState<String?>) {
    // The open tab and Home sub-tab are kept across launches.
    var destIndex by com.nazmiefearmutcu.flowmap.mobile.ui.components.rememberPrefInt("dest", 0)
    val dest = Dest.entries.getOrElse(destIndex) { Dest.HOME }
    var homeTab by com.nazmiefearmutcu.flowmap.mobile.ui.components.rememberPrefInt("home_tab", 0)
    var fullscreen by rememberSaveable { mutableStateOf(false) }
    var assistant by rememberSaveable { mutableStateOf(false) }
    val accepted by AppGraph.settings.disclaimerAccepted.collectAsState()
    val settings = AppGraph.settings
    val interests by settings.personal.interests.collectAsState()
    val editing by settings.editingInterests.collectAsState()
    if (interests.markets.isEmpty() || editing) {
        com.nazmiefearmutcu.flowmap.mobile.ui.components.InterestSetup(interests, {
            settings.applyInterests(it)
            destIndex = Dest.HOME.ordinal
            homeTab = 0
            fullscreen = false
        }, { settings.editingInterests.value = false })
        if (!accepted) DisclaimerDialog { settings.acceptDisclaimer() }
        return
    }
    // Turning the phone sideways on the Chart tab shows the chart alone, as on exchange apps.
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val hideChrome = fullscreen || (landscape && dest == Dest.CHART)
    LaunchedEffect(openSymbol.value) {
        openSymbol.value?.let { AppGraph.settings.setSymbol(it); destIndex = Dest.CHART.ordinal; assistant = false; openSymbol.value = null }
    }
    LaunchedEffect(Unit) {
        Bridge.nav.collect { n ->
            assistant = false
            fullscreen = false
            when (n) {
                is Nav.Chart -> { AppGraph.settings.setSymbol(n.symbol); destIndex = Dest.CHART.ordinal }
                is Nav.Screen -> when (val tab = listOf("overview", "liq_map", "liq_data", "long_short", "funding").indexOf(n.name)) {
                    -1 -> destIndex = when (n.name) { "markets" -> Dest.MARKETS; "chart" -> Dest.CHART; "news" -> Dest.NEWS; "profile" -> Dest.ME; else -> Dest.HOME }.ordinal
                    else -> { homeTab = tab; destIndex = Dest.HOME.ordinal }
                }
            }
        }
    }
    val alertBanner = remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        AppGraph.alerts.fired.collect { a ->
            alertBanner.value = "🔔 " + a.describe()
            kotlinx.coroutines.delay(6_000)
            alertBanner.value = null
        }
    }

    BackHandler(enabled = fullscreen || dest != Dest.HOME) {
        if (fullscreen) fullscreen = false else destIndex = Dest.HOME.ordinal
    }
    val openChart: (String) -> Unit = { s -> AppGraph.settings.setSymbol(s); destIndex = Dest.CHART.ordinal }
    val openLiqMap: (String) -> Unit = { s -> settings.setMarket(com.nazmiefearmutcu.flowmap.mobile.data.Market.CRYPTO); settings.setSymbol(s); homeTab = 1; destIndex = Dest.HOME.ordinal }

    Column(Modifier.fillMaxSize().background(Fm.bg)) {
        Box(Modifier.weight(1f).fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars)) {
            when (dest) {
                Dest.HOME -> HomeScreen(homeTab, { homeTab = it }, openChart, { assistant = true }, fullscreen) { fullscreen = it }
                Dest.MARKETS -> MarketsScreen(openChart, openLiqMap)
                Dest.CHART -> ChartScreen(fullscreen) { fullscreen = it }
                Dest.NEWS -> NewsScreen()
                Dest.ME -> MeScreen()
            }
        }
        if (!hideChrome) BottomBar(dest) { destIndex = it.ordinal; fullscreen = false }
        else Spacer(Modifier.windowInsetsPadding(WindowInsets.navigationBars))
    }
    if (assistant) AssistantScreen { assistant = false }
    alertBanner.value?.let { msg ->
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars), contentAlignment = Alignment.TopCenter) {
            Text(
                msg, color = Fm.text, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(12.dp).clip(RoundedCornerShape(14.dp)).background(Fm.surfaceTop).clickable { alertBanner.value = null }.padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
    }
    if (!accepted) DisclaimerDialog { AppGraph.settings.acceptDisclaimer() }
}

@Composable
private fun BottomBar(current: Dest, onSelect: (Dest) -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Fm.surface).windowInsetsPadding(WindowInsets.navigationBars).padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Dest.entries.forEach { d ->
            val sel = d == current
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(26.dp)).background(if (sel) Fm.bg else Fm.surface)
                    .clickable { onSelect(d) }.padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(d.icon, d.label, tint = if (sel) Fm.cyan else Fm.textDim, modifier = Modifier.size(26.dp))
                Text(d.label, color = if (sel) Fm.cyan else Fm.textDim, fontSize = 12.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
    }
}

@Composable
private fun DisclaimerDialog(onAccept: () -> Unit) {
    AlertDialog(
        onDismissRequest = {},
        containerColor = Fm.surface,
        icon = { PixelLogoIcon(48.dp) },
        title = { PixelWordmark(height = 20.dp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tr("Welcome to FlowMap Mobile.", "FlowMap Mobile'a hoş geldin."), color = Fm.text, fontWeight = FontWeight.SemiBold)
                Text(tr("FlowMap shows public market data from Binance, Bybit, OKX, Hyperliquid, Nasdaq, TradingView and Yahoo Finance. Every chart shows recorded data: nothing is modelled or estimated.", "FlowMap, Binance, Bybit, OKX, Hyperliquid, Nasdaq, TradingView ve Yahoo Finance'ın herkese açık piyasa verilerini gösterir. Her grafik kayıtlı veriyi gösterir: hiçbir şey modellenmez ya da tahmin edilmez."), color = Fm.textDim)
                Text(tr("It is not investment advice, is not a broker and cannot place trades. Data can be delayed or incomplete.", "Yatırım tavsiyesi değildir; FlowMap aracı kurum değildir ve işlem yapamaz. Veriler gecikmeli ya da eksik olabilir."), color = Fm.yellow)
                Spacer(Modifier.height(2.dp))
            }
        },
        confirmButton = { TextButton(onClick = onAccept) { Text(tr("I understand", "Anladım"), color = Fm.cyan, fontWeight = FontWeight.Bold) } },
    )
}
