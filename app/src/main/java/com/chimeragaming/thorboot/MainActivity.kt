package com.chimeragaming.thorboot

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val Amber = Color(0xFFE9B44C)
val Grey = Color(0xFFA3A8AD)

val Colours = darkColorScheme(
    primary = Amber,
    onPrimary = Color(0xFF131517),
    background = Color(0xFF131517),
    onBackground = Color(0xFFECEDEE),
    surface = Color(0xFF131517),
    onSurface = Color(0xFFECEDEE),
    surfaceVariant = Color(0xFF2B2F33),
    onSurfaceVariant = Color(0xFFECEDEE),
    surfaceContainerHighest = Color(0xFF2B2F33),
    secondaryContainer = Color(0xFF3A3F44),
    outline = Color(0xFF50565C),
    outlineVariant = Color(0xFF2B2F33),
)

enum class Tab(val title: Int) { FAST_BOOT(R.string.fast_boot), IMAGE(R.string.image_boot), VIDEO(R.string.video_boot), SAVED(R.string.saved_tab) }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val manager = BootManager(applicationContext)
        setContent { MaterialTheme(colorScheme = Colours) { App(manager) } }
    }
}

@Composable
private fun App(manager: BootManager) {
    val scope = rememberCoroutineScope()
    var snapshot by remember { mutableStateOf<Snapshot?>(null) }
    var tab by remember { mutableStateOf(Tab.FAST_BOOT) }
    var screen by remember { mutableStateOf(ThorScreen.TOP) }
    val images = remember { ThorScreen.entries.associateWith(::ImageEditor) }
    val videos = remember { ThorScreen.entries.associateWith(::VideoEditor) }
    var busy by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    fun perform(vararg actions: () -> ShellResult) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            withContext(Dispatchers.IO) {
                error = actions.map { it() }.firstOrNull { !it.ok }?.output
                snapshot = manager.read()
            }
            busy = false
        }
    }

    LaunchedEffect(Unit) {
        snapshot = withContext(Dispatchers.IO) { manager.read() }
        busy = false
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .padding(horizontal = if (wideScreen()) 28.dp else 20.dp, vertical = if (wideScreen()) 16.dp else 8.dp),
    ) {
        Header(snapshot, busy, tab) { tab = it }
        val current = snapshot
        if (tab != Tab.FAST_BOOT) {
            val config = current?.state?.config
            val canApply = current?.state?.supported == true && !busy
            val applied = current?.restartNeeded == true && config?.showsOwn == true
            val apply = { file: File -> perform({ manager.useCustom(file, screen) }) }
            val restart = { perform({ manager.restart(); ShellResult(0, "") }) }
            val screens = @Composable {
                ScreenPicker(screen, { screen = it }, config?.bottom != null && !busy) { perform({ manager.clearBottom() }) }
            }
            if (tab == Tab.SAVED) {
                SavedTab(manager, config, canApply, applied, error, { saved -> perform({ manager.use(saved) }) }, restart)
                return@Column
            }
            // Each screen has its own editor state, so switching must not carry any over.
            key(screen) {
                if (tab == Tab.IMAGE) {
                    ImageScreen(images.getValue(screen), canApply, applied, error, apply, restart, screens)
                } else {
                    VideoScreen(videos.getValue(screen), canApply, applied, error, apply, restart, screens)
                }
            }
            return@Column
        }
        if (current == null) {
            if (!busy) {
                Body(stringResource(R.string.no_root), Modifier.padding(vertical = 16.dp))
                Button(onClick = { perform() }) { Text(stringResource(R.string.retry)) }
            }
            return@Column
        }
        Panes(leftWeight = 1.25f, second = { Times(current) }) {
            Options(current, busy, error, manager, ::perform)
        }
    }
}

@Composable
private fun Header(snapshot: Snapshot?, busy: Boolean, tab: Tab, onTab: (Tab) -> Unit) {
    val status = when {
        busy -> stringResource(R.string.working)
        snapshot != null -> stringResource(R.string.device_line, snapshot.state.model, snapshot.state.firmware)
        else -> ""
    }
    val wide = wideScreen()
    Row(Modifier.fillMaxWidth().padding(bottom = if (wide) 12.dp else 0.dp), verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.title), color = Colours.onBackground, fontSize = if (wide) 22.sp else 20.sp, fontWeight = FontWeight.SemiBold)
            if (wide) Body(stringResource(R.string.tagline))
        }
        Tab.entries.forEach {
            TextButton(onClick = { onTab(it) }, contentPadding = PaddingValues(horizontal = if (wide) 12.dp else 8.dp)) {
                Text(stringResource(it.title), color = if (it == tab) Amber else Grey, fontSize = 16.sp)
            }
        }
        if (wide) Body(status, Modifier.padding(start = 20.dp, bottom = 12.dp))
    }
    if (!wide) {
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
            Body(stringResource(R.string.tagline), Modifier.weight(1f))
            Body(status)
        }
    }
    HorizontalDivider()
}

@Composable
private fun Options(
    snapshot: Snapshot,
    busy: Boolean,
    error: String?,
    manager: BootManager,
    perform: (Array<out () -> ShellResult>) -> Unit,
) {
    val state = snapshot.state
    val config = state.config
    val enabled = state.supported && !busy
    fun act(vararg actions: () -> ShellResult) = perform(actions)

    if (!state.supported) Notice(stringResource(R.string.wrong_device))
    if (config.showsOwn) Body(stringResource(R.string.custom_active), Modifier.padding(vertical = 8.dp))
    if (state.guardTripped) Notice(stringResource(R.string.guard_tripped))
    if (config.otherAnimation) Notice(stringResource(R.string.other_module))
    error?.let { Notice(stringResource(R.string.failed, it)) }

    Option(R.string.fast_boot, R.string.fast_boot_note, config.skipAnimation && config.displayFix && config.bottom == null, enabled, large = true) { on ->
        act({ manager.setSkipAnimation(on) }, { manager.setDisplayFix(on) }, { manager.clearBottom() })
    }
    if (snapshot.restartNeeded) {
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.pending), Modifier.weight(1f), color = Amber, fontSize = 15.sp)
            Button(onClick = { act({ manager.restart(); ShellResult(0, "") }) }, enabled = !busy) {
                Text(stringResource(R.string.restart))
            }
        }
    }
    HorizontalDivider()
    Option(R.string.skip_animation, R.string.skip_animation_note, config.skipAnimation, enabled) { on ->
        act({ manager.setSkipAnimation(on) }, { manager.clearBottom() })
    }
    Option(R.string.fix_delay, R.string.fix_delay_note, config.displayFix, enabled) { on ->
        act({ manager.setDisplayFix(on) })
    }
    var asking by remember { mutableStateOf(false) }
    val known = state.logo != Logo.UNKNOWN
    Option(R.string.logo, if (known) R.string.logo_note else R.string.logo_unknown, state.logo == Logo.HIDDEN, enabled && known) { on ->
        if (on) asking = true else act({ manager.setLogoHidden(false) })
    }
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(stringResource(R.string.logo_title)) },
            text = { Text(stringResource(R.string.logo_warning)) },
            confirmButton = {
                Button(onClick = { asking = false; act({ manager.setLogoHidden(true) }) }) { Text(stringResource(R.string.logo_confirm)) }
            },
            dismissButton = { TextButton(onClick = { asking = false }) { Text(stringResource(R.string.cancel)) } },
            containerColor = Colours.surfaceVariant,
        )
    }
    HorizontalDivider()

    OutlinedButton(
        onClick = {
            val logo = if (state.logo == Logo.HIDDEN) arrayOf({ manager.setLogoHidden(false) }) else emptyArray()
            act({ manager.setSkipAnimation(false) }, { manager.setDisplayFix(false) }, { manager.clearBottom() }, *logo)
        },
        enabled = !busy && (state.logo == Logo.HIDDEN || config.animation != null || config.bottom != null || config.displayFix || state.guardTripped),
        modifier = Modifier.padding(top = 12.dp),
    ) { Text(stringResource(R.string.restore)) }
    Body(stringResource(R.string.uninstall_note), Modifier.padding(top = 10.dp))
}

@Composable
private fun Option(title: Int, note: Int, checked: Boolean, enabled: Boolean, large: Boolean = false, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .alpha(if (enabled) 1f else 0.55f)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 16.dp)) {
            Text(stringResource(title), color = Colours.onBackground, fontSize = if (large) 20.sp else 16.sp)
            Body(stringResource(note))
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun Times(snapshot: Snapshot) {
    val stock = BootStats.of(snapshot.records, BootConfig.STOCK)
    val current = BootStats.of(snapshot.records, snapshot.bootedWith)
    Text(
        stringResource(R.string.times),
        Modifier.padding(top = 12.dp, bottom = 6.dp),
        color = Colours.onBackground,
        fontSize = 20.sp,
    )
    if (current == null) {
        Body(stringResource(R.string.times_empty))
        return
    }
    snapshot.records.lastOrNull { it.bootId == snapshot.state.bootId }?.let {
        TimeRow(stringResource(R.string.this_start), seconds(it.millis.toDouble()), "")
        HorizontalDivider()
    }
    TimeRow("", stringResource(R.string.stock), stringResource(R.string.current))
    TimeRow(stringResource(R.string.average), seconds(stock?.average), seconds(current.average))
    TimeRow(stringResource(R.string.best), seconds(stock?.best?.toDouble()), seconds(current.best.toDouble()))
    TimeRow(stringResource(R.string.worst), seconds(stock?.worst?.toDouble()), seconds(current.worst.toDouble()))
    TimeRow(stringResource(R.string.runs), (stock?.runs ?: 0).toString(), current.runs.toString())
    if (!snapshot.bootedWith.isStock) {
        val summary = when {
            stock == null -> stringResource(R.string.need_stock)
            stock.average >= current.average -> {
                val saved = stock.average - current.average
                stringResource(R.string.saved, seconds(saved), (saved / stock.average * 100).roundToInt())
            }
            else -> stringResource(R.string.slower, seconds(abs(stock.average - current.average)))
        }
        Text(summary, Modifier.padding(top = 8.dp), color = if (stock == null) Grey else Amber, fontSize = 16.sp)
    }
    Body(stringResource(R.string.times_note), Modifier.padding(top = 10.dp))
    Body(stringResource(R.string.icon_credit), Modifier.padding(top = 10.dp))
}

@Composable
private fun TimeRow(label: String, first: String, second: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Text(label, Modifier.weight(1f), color = Grey, fontSize = 15.sp)
        Text(first, Modifier.weight(1f), color = Colours.onBackground, fontSize = 15.sp)
        Text(second, Modifier.weight(1.2f), color = Colours.onBackground, fontSize = 15.sp)
    }
}

@Composable
private fun seconds(millis: Double?) =
    if (millis == null) stringResource(R.string.none) else stringResource(R.string.seconds, millis / 1000)

@Composable
fun Notice(text: String) = Text(text, Modifier.padding(vertical = 8.dp), color = Amber, fontSize = 15.sp)

@Composable
fun Body(text: String, modifier: Modifier = Modifier) = 
    Text(text, modifier, color = Grey, fontSize = 13.sp, lineHeight = 17.sp)
