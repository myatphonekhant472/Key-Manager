package me.gcworld.keymanager

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun shareText(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, "Share"))
}

@Composable
fun ScreenColumn(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) { content() }
}

@Composable
fun ScreenTitle(title: String, subtitle: String, palette: Palette) {
    Column {
        Text(title, color = palette.text, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
        if (subtitle.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(subtitle, color = palette.muted, fontSize = 14.sp, lineHeight = 20.sp)
        }
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    body: String,
    confirmText: String,
    palette: Palette,
    danger: Boolean = true,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.bgBottom.copy(alpha = 0.94f),
        shape = RoundedCornerShape(28.dp),
        title = { Text(title, color = palette.text, fontWeight = FontWeight.Bold) },
        text = { Text(body, color = palette.muted) },
        confirmButton = {
            PressButton(confirmText, palette, danger = danger) { onConfirm() }
        },
        dismissButton = {
            PressButton("မလုပ်တော့ဘူး (Cancel)", palette) { onDismiss() }
        }
    )
}

@Composable
fun BusyRow(text: String, palette: Palette) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(color = palette.accent, modifier = Modifier.width(20.dp).height(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, color = palette.muted, fontSize = 14.sp)
    }
}

// ---------------------------------------------------------------------------
// Setup: Outline
// ---------------------------------------------------------------------------

@Composable
fun SetupOutlineScreen(
    palette: Palette,
    initialUrl: String,
    initialFingerprint: String,
    onSave: (url: String, fingerprint: String) -> Unit,
    onSkip: (() -> Unit)?,
    onBack: (() -> Unit)?
) {
    var paste by remember { mutableStateOf("") }
    var url by remember { mutableStateOf(initialUrl) }
    var fingerprint by remember { mutableStateOf(initialFingerprint) }
    var status by remember { mutableStateOf<String?>(null) }
    var statusOk by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    ScreenColumn {
        ScreenTitle(
            "Outline Server ချိတ်မယ်",
            "Outline server ရဲ့ access.txt ကို paste လုပ်ရင် URL + fingerprint အလိုအလျောက် ဖြည့်ပေးမယ်။ " +
                "ဒီ data တွေက ဖုန်းထဲမှာပဲ encrypted သိမ်းထားမယ်။",
            palette
        )
        Field(
            "access.txt paste လုပ်ပါ (JSON)",
            paste, palette, singleLine = false,
            placeholder = "{\"apiUrl\":\"https://...\",\"certSha256\":\"...\"}"
        ) { paste = it }
        PressButton("Paste ကနေ ဖြည့်မယ် (Parse)", palette, Modifier.fillMaxWidth()) {
            val parsed = Util.parseAccessTxt(paste)
            if (parsed == null) {
                statusOk = false
                status = "Paste လုပ်ထားတာ ဖတ်မရပါ — access.txt JSON အပြည့် ဟုတ်လား စစ်ပါ"
            } else {
                url = parsed.apiUrl
                if (parsed.certSha256.isNotBlank()) fingerprint = parsed.certSha256
                statusOk = true
                status = "ဖြည့်ပြီးပါပြီ ✓ အောက်မှာ စစ်ပြီး Test / Save လုပ်ပါ"
            }
        }
        Field("Management API URL", url, palette, placeholder = "https://example.com:12345/your-path") {
            url = it
        }
        Field("certSha256 fingerprint", fingerprint, palette, placeholder = "AA:BB:CC:...") {
            fingerprint = it
        }
        InfoText(
            "Fingerprint က Outline ရဲ့ self-signed certificate ကို စစ်ဖို့ပါ။ " +
                "မထည့်ရင် ချိတ်မရနိုင်ပါ။",
            palette
        )
        if (busy) BusyRow("ချိတ်ကြည့်နေတယ်…", palette)
        status?.let {
            Text(
                it,
                color = if (statusOk) palette.accent else Color(0xFFFF8A8A),
                fontSize = 14.sp
            )
        }
        PressButton(
            "ချိတ်ကြည့်မယ် (Test connection)", palette, Modifier.fillMaxWidth(),
            enabled = url.isNotBlank() && !busy
        ) {
            busy = true; status = null
            scope.launch {
                try {
                    val count = withContext(Dispatchers.IO) {
                        OutlineApi(url.trim(), fingerprint.trim()).testConnection()
                    }
                    statusOk = true
                    status = "ချိတ်မိပါတယ် ✓ Key $count ခု ရှိတယ်"
                } catch (e: Exception) {
                    statusOk = false
                    status = e.message ?: "ချိတ်မရပါ"
                } finally {
                    busy = false
                }
            }
        }
        PressButton(
            "သိမ်းမယ် (Save)", palette, Modifier.fillMaxWidth(),
            enabled = url.isNotBlank() && !busy
        ) { onSave(url.trim(), fingerprint.trim()) }
        if (onSkip != null) {
            PressButton("ကျော်မယ် (Skip for now)", palette, Modifier.fillMaxWidth()) { onSkip() }
        }
        if (onBack != null) {
            PressButton("နောက်ပြန် (Back)", palette, Modifier.fillMaxWidth()) { onBack() }
        Spacer(Modifier.height(76.dp))
        }
    }
}

// ---------------------------------------------------------------------------
// Outline: create + detail
// ---------------------------------------------------------------------------

@Composable
fun CreateOutlineScreen(
    palette: Palette,
    store: Store,
    onBack: () -> Unit,
    onCreated: () -> Unit,
    notify: (String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var limitGb by remember { mutableStateOf<Long?>(100L) }
    var months by remember { mutableStateOf(1) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    ScreenColumn {
        ScreenTitle("Outline Key အသစ်", "နာမည်၊ GB limit နဲ့ သက်တမ်း ရွေးပါ။", palette)
        Field("Key နာမည်", name, palette, placeholder = "ဥပမာ — Ko Aung") { name = it }
        Text("GB limit", color = palette.muted, fontSize = 14.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("100 GB", limitGb == 100L, palette) { limitGb = 100L }
            Chip("300 GB", limitGb == 300L, palette) { limitGb = 300L }
            Chip("Unlimited", limitGb == null, palette) { limitGb = null }
        }
        Text("သက်တမ်း (လပေါင်း) — app ထဲမှာ မှတ်ထားမယ်", color = palette.muted, fontSize = 14.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1, 3, 6).forEach { m ->
                Chip("$m လ", months == m, palette) { months = m }
            }
        }
        if (busy) BusyRow("Key ထုတ်နေတယ်…", palette)
        error?.let { ErrorBox(it, palette) }
        PressButton(
            "Key ထုတ်မယ် (Create)", palette, Modifier.fillMaxWidth(),
            enabled = name.isNotBlank() && !busy
        ) {
            busy = true; error = null
            scope.launch {
                try {
                    val id = withContext(Dispatchers.IO) {
                        OutlineApi(store.outlineUrl, store.outlineFingerprint)
                            .createKey(name.trim(), limitGb)
                    }
                    store.setExpiryNote(id, Util.plusMonths(months))
                    notify("${name.trim()} အတွက် key ထုတ်ပြီးပါပြီ ✓")
                    onCreated()
                } catch (e: Exception) {
                    error = e.message ?: "Key ထုတ်မရပါ"
                } finally {
                    busy = false
                }
            }
        }
        PressButton("နောက်ပြန် (Back)", palette, Modifier.fillMaxWidth()) { onBack() }
        Spacer(Modifier.height(76.dp))
    }
}

@Composable
fun OutlineDetailScreen(
    key: OutlineKey,
    palette: Palette,
    store: Store,
    onBack: () -> Unit,
    onChanged: () -> Unit,
    notify: (String) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var renameText by remember { mutableStateOf(key.name) }
    var limitGb by remember {
        mutableStateOf(key.limitBytes?.let { it / Util.GB })
    }
    var extendMonths by remember { mutableStateOf(1) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    val expiry = store.expiryNote(key.id)
    val days = expiry?.let { Util.daysLeft(it) }

    fun run(label: String, block: (OutlineApi) -> Unit, after: () -> Unit) {
        busy = true; error = null
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    block(OutlineApi(store.outlineUrl, store.outlineFingerprint))
                }
                notify(label)
                after()
            } catch (e: Exception) {
                error = e.message ?: "မအောင်မြင်ပါ"
            } finally {
                busy = false
            }
        }
    }

    ScreenColumn {
        ScreenTitle(
            key.name,
            "သုံးပြီး ${Util.usedLimitText(key.usedBytes, key.limitBytes)}" +
                (if (expiry != null) " · သက်တမ်း ${Util.formatDate(expiry)}" +
                    " (${days ?: 0} ရက်ကျန်)" else " · သက်တမ်း မမှတ်ထားပါ"),
            palette
        )
        if (key.activityKnown) {
            val active = Util.isActive(key.lastSeenMillis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .width(9.dp).height(9.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            if (active) Color(0xFF2EE6A8)
                            else Color.White.copy(alpha = 0.35f)
                        )
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    Util.statusText(key.lastSeenMillis) +
                        (key.peakDevices?.takeIf { it > 0 }
                            ?.let { " · Peak $it device (30 ရက်)" } ?: ""),
                    color = if (active) Color(0xFF2EE6A8) else palette.muted,
                    fontSize = 14.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                )
            }
        }
        ProgressThin(
            Util.fractionUsed(key.usedBytes, key.limitBytes), palette, Modifier.fillMaxWidth()
        )

        Text("Access key (ss://)", color = palette.muted, fontSize = 14.sp)
        Text(
            key.accessUrl.ifBlank { "—" },
            color = palette.text, fontSize = 13.sp,
            modifier = Modifier
                .fillMaxWidth()
                .glass(palette, RoundedCornerShape(22.dp), strong = true)
                .padding(15.dp)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PressButton("Copy ကူးမယ်", palette, Modifier.weight(1f)) {
                clipboard.setText(AnnotatedString(key.accessUrl))
                notify("Access key copy ကူးပြီးပါပြီ ✓")
            }
            PressButton("Share ပို့မယ်", palette, Modifier.weight(1f)) {
                shareText(context, key.accessUrl)
            }
        }

        Spacer(Modifier.height(4.dp))
        Field("နာမည်ပြောင်းမယ်", renameText, palette) { renameText = it }
        PressButton(
            "နာမည် သိမ်းမယ် (Rename)", palette, Modifier.fillMaxWidth(),
            enabled = renameText.isNotBlank() && renameText.trim() != key.name && !busy
        ) {
            run("နာမည်ပြောင်းပြီးပါပြီ ✓", { it.rename(key.id, renameText.trim()) }) { onChanged() }
        }

        Text("GB limit ပြောင်းမယ်", color = palette.muted, fontSize = 14.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("100 GB", limitGb == 100L, palette) { limitGb = 100L }
            Chip("300 GB", limitGb == 300L, palette) { limitGb = 300L }
            Chip("Unlimited", limitGb == null, palette) { limitGb = null }
        }
        PressButton(
            "Limit သိမ်းမယ်", palette, Modifier.fillMaxWidth(), enabled = !busy
        ) {
            val gb = limitGb
            run("Limit ပြောင်းပြီးပါပြီ ✓", { api ->
                if (gb == null) api.clearLimit(key.id) else api.setLimit(key.id, gb)
            }) { onChanged() }
        }

        Text("သက်တမ်း တိုးမယ် (app မှတ်စု)", color = palette.muted, fontSize = 14.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1, 3, 6).forEach { m ->
                Chip("+$m လ", extendMonths == m, palette) { extendMonths = m }
            }
        }
        PressButton("သက်တမ်း တိုးမယ်", palette, Modifier.fillMaxWidth(), enabled = !busy) {
            val base = maxOf(System.currentTimeMillis(), expiry ?: 0L)
            store.setExpiryNote(key.id, Util.plusMonths(extendMonths, base))
            notify("${key.name} သက်တမ်း $extendMonths လ တိုးပြီးပါပြီ ✓")
            onChanged()
        }

        if (busy) BusyRow("လုပ်နေတယ်…", palette)
        error?.let { ErrorBox(it, palette) }

        PressButton(
            "Key ဖျက်မယ် (Delete)", palette, Modifier.fillMaxWidth(),
            enabled = !busy, danger = true
        ) { confirmDelete = true }
        PressButton("နောက်ပြန် (Back)", palette, Modifier.fillMaxWidth()) { onBack() }
        Spacer(Modifier.height(76.dp))
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = "Key ဖျက်မှာ သေချာလား?",
            body = "\"${key.name}\" ရဲ့ Outline key ကို အပြီးဖျက်မယ်။ " +
                "ဒီ key ကို သုံးလို့ မရတော့ပါ။ ပြန်ယူလို့ မရပါ။",
            confirmText = "ဖျက်မယ် (Delete)",
            palette = palette,
            onConfirm = {
                confirmDelete = false
                run("${key.name} key ဖျက်ပြီးပါပြီ", { it.delete(key.id) }) {
                    store.clearExpiryNote(key.id)
                    onChanged()
                }
            },
            onDismiss = { confirmDelete = false }
        )
    }
}

// ---------------------------------------------------------------------------
// Settings + Lock
// ---------------------------------------------------------------------------

@Composable
fun SettingsScreen(
    palette: Palette,
    store: Store,
    onBack: () -> Unit,
    onEditOutline: () -> Unit,
    notify: (String) -> Unit
) {
    var lockOn by remember { mutableStateOf(store.lockEnabled) }
    var confirmRemove by remember { mutableStateOf<String?>(null) }
    // Re-read config state after edits by keying on these reads each recomposition.
    val outlineOn = store.outlineConfigured

    ScreenColumn {
        ScreenTitle("Settings", "Server ချိတ်ဆက်မှုနဲ့ app lock ကို ဒီမှာ ပြင်နိုင်တယ်။", palette)

        Row(
            Modifier
                .fillMaxWidth()
                .glass(palette, RoundedCornerShape(24.dp))
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("App lock (လက်ဗွေ / PIN)", color = palette.text, fontSize = 16.sp)
                Text(
                    "App ဖွင့်တိုင်း လက်ဗွေ ဒါမှမဟုတ် ဖုန်း PIN တောင်းမယ်",
                    color = palette.muted, fontSize = 13.sp
                )
            }
            Switch(
                checked = lockOn,
                onCheckedChange = {
                    lockOn = it
                    store.lockEnabled = it
                    notify(if (it) "App lock ဖွင့်ပြီးပါပြီ" else "App lock ပိတ်ပြီးပါပြီ")
                },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = palette.bgBottom,
                    checkedTrackColor = palette.accent,
                    uncheckedThumbColor = palette.muted,
                    uncheckedTrackColor = palette.button
                )
            )
        }

        Spacer(Modifier.height(4.dp))
        Text("Outline server", color = palette.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        InfoText(
            if (outlineOn) "ချိတ်ထားပါတယ် ✓ (${store.outlineUrl})"
            else "မချိတ်ရသေးပါ",
            palette
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PressButton(
                if (outlineOn) "ပြင်မယ် (Edit)" else "ချိတ်မယ် (Set up)",
                palette, Modifier.weight(1f)
            ) { onEditOutline() }
            if (outlineOn) {
                PressButton("ဖြုတ်မယ် (Remove)", palette, Modifier.weight(1f), danger = true) {
                    confirmRemove = "outline"
                }
            }
        }

        Spacer(Modifier.height(4.dp))
        Text("အကူအညီ / Help", color = palette.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        InfoText("Error ရှိရင် Telegram မှာ ဆက်သွယ်ပါ (@Arcade2028)", palette)
        val context = LocalContext.current
        PressButton("Telegram မှာ ဆက်သွယ်မယ်", palette, Modifier.fillMaxWidth()) {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/Arcade2028"))
            )
        }

        Spacer(Modifier.height(8.dp))
        InfoText("Key Manager v1.0.4 · Credentials တွေက ဒီဖုန်းထဲမှာပဲ encrypted သိမ်းထားတယ်။", palette)
        PressButton("နောက်ပြန် (Back)", palette, Modifier.fillMaxWidth()) { onBack() }
        Spacer(Modifier.height(76.dp))
    }

    when (confirmRemove) {
        "outline" -> ConfirmDialog(
            title = "Outline ချိတ်ဆက်မှု ဖြုတ်မလား?",
            body = "သိမ်းထားတဲ့ URL နဲ့ fingerprint ကို ဖုန်းထဲက ဖျက်မယ်။ Server ပေါ်က key တွေ မပျက်ပါ။",
            confirmText = "ဖြုတ်မယ် (Remove)",
            palette = palette,
            onConfirm = {
                store.clearOutline()
                store.skipOutline = true
                confirmRemove = null
                notify("Outline ချိတ်ဆက်မှု ဖြုတ်ပြီးပါပြီ")
                onBack()
            },
            onDismiss = { confirmRemove = null }
        )
    }
}

@Composable
fun LockScreen(palette: Palette, onUnlockClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .glass(palette, RoundedCornerShape(34.dp), strong = true)
                .padding(26.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Key Manager", color = palette.text, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(10.dp))
            Text(
                "ဆက်သုံးဖို့ လက်ဗွေ ဒါမှမဟုတ် ဖုန်း PIN နဲ့ ဖွင့်ပါ။",
                color = palette.muted,
                fontSize = 14.sp,
                lineHeight = 20.sp
            )
            Spacer(Modifier.height(26.dp))
            PressButton("ဖွင့်မယ် (Unlock)", palette, Modifier.fillMaxWidth()) { onUnlockClick() }
        }
    }
}
