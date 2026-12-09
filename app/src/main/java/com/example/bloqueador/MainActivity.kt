package com.example.bloqueador

import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import java.util.UUID

private val DIAS = listOf("Dom", "Seg", "Ter", "Qua", "Qui", "Sex", "Sáb")

class MainActivity : ComponentActivity() {
    private var serviceOn by mutableStateOf(false)
    private var paused by mutableStateOf(false)
    private val rules = mutableStateListOf<Rule>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        rules.addAll(RuleStore.load(this))
        paused = RuleStore.isPausedToday(this)
        setContent {
            BloqueadorTheme {
                Screen(
                    serviceOn = serviceOn,
                    paused = paused,
                    rules = rules,
                    onPause = { v -> RuleStore.setPausedToday(this, v); paused = RuleStore.isPausedToday(this) },
                    onSave = { r ->
                        val i = rules.indexOfFirst { it.id == r.id }
                        if (i >= 0) rules[i] = r else rules.add(r)
                        RuleStore.save(this, rules)
                    },
                    onToggle = { r ->
                        val i = rules.indexOfFirst { it.id == r.id }
                        if (i >= 0) { rules[i] = r.copy(on = !r.on); RuleStore.save(this, rules) }
                    },
                    onDelete = { r -> rules.removeAll { it.id == r.id }; RuleStore.save(this, rules) },
                    onOpenSettings = { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: ""
        serviceOn = enabled.contains("$packageName/${BlockerService::class.java.name}")
        paused = RuleStore.isPausedToday(this)
    }
}

private fun fmt(m: Int) = "%02d:%02d".format(m / 60, m % 60)

private fun slotLabel(s: Slot) = if (s.start == s.end) "Dia todo" else "${fmt(s.start)} – ${fmt(s.end)}"

private fun daysLabel(d: Set<Int>) = when {
    d.size == 7 -> "Todos os dias"
    d == setOf(2, 3, 4, 5, 6) -> "Dias úteis"
    d == setOf(1, 7) -> "Fins de semana"
    else -> d.sorted().joinToString(" · ") { DIAS[it - 1] }
}

private fun loadApps(c: Context): List<Pair<String, String>> {
    val pm = c.packageManager
    val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(i, 0)
        .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
        .filter { it.first != c.packageName }
        .distinctBy { it.first }
        .sortedBy { it.second.lowercase() }
}

@Composable
private fun AppIcon(pkg: String, size: Dp = 44.dp) {
    val ctx = LocalContext.current
    val bmp = remember(pkg) {
        try { ctx.packageManager.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap() } catch (e: Exception) { null }
    }
    if (bmp != null) {
        Image(bmp, contentDescription = null, modifier = Modifier.size(size).clip(RoundedCornerShape(12.dp)))
    } else {
        Spacer(Modifier.size(size))
    }
}

@Composable
private fun Screen(
    serviceOn: Boolean,
    paused: Boolean,
    rules: List<Rule>,
    onPause: (Boolean) -> Unit,
    onSave: (Rule) -> Unit,
    onToggle: (Rule) -> Unit,
    onDelete: (Rule) -> Unit,
    onOpenSettings: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    var sheetOpen by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Rule?>(null) }
    var deleting by remember { mutableStateOf<Rule?>(null) }
    var settingsOpen by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = cs.background,
        topBar = {
            TopAppBar(
                title = {},
                actions = {
                    IconButton(onClick = { settingsOpen = true }) {
                        Icon(Icons.Default.Settings, contentDescription = "Configurações")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = cs.background)
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { editing = null; sheetOpen = true },
                containerColor = cs.primary,
                contentColor = cs.onPrimary
            ) { Text("+  Nova regra", fontWeight = FontWeight.SemiBold) }
        }
    ) { pad ->
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp,
                top = pad.calculateTopPadding() + 16.dp,
                bottom = pad.calculateBottomPadding() + 96.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
                    Text("Bloqueador", style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold, color = cs.onBackground)
                    val n = rules.count { it.on }
                    Text(
                        if (rules.isEmpty()) "Nenhuma regra ainda" else "$n de ${rules.size} regras ativas",
                        color = cs.onSurfaceVariant
                    )
                }
            }
            if (!serviceOn) item { ServiceCard(onOpenSettings) }
            item { PauseCard(paused, onPause) }
            if (rules.isEmpty()) {
                item {
                    Text(
                        "Toque em \"Nova regra\" para escolher um app, os dias e os horários de bloqueio.",
                        modifier = Modifier.fillMaxWidth().padding(32.dp),
                        textAlign = TextAlign.Center,
                        color = cs.onSurfaceVariant
                    )
                }
            } else {
                items(rules, key = { it.id }) { r ->
                    RuleCard(
                        r,
                        onEdit = { editing = r; sheetOpen = true },
                        onToggle = { onToggle(r) },
                        onDelete = { deleting = r }
                    )
                }
            }
        }
    }

    if (sheetOpen) {
        RuleSheet(
            initial = editing,
            onDismiss = { sheetOpen = false },
            onSave = { onSave(it); sheetOpen = false }
        )
    }
    deleting?.let { r ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Excluir regra?") },
            text = { Text("A regra de ${r.label} será removida.") },
            confirmButton = { TextButton(onClick = { onDelete(r); deleting = null }) { Text("Excluir") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancelar") } }
        )
    }
    if (settingsOpen) SettingsDialog(onDismiss = { settingsOpen = false })
}

@Composable
private fun SettingsDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var wait by remember { mutableStateOf(UnlockFlow.waitMinutes(ctx).toString()) }
    var grant by remember { mutableStateOf(UnlockFlow.grantMinutes(ctx).toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Configurações de desbloqueio") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Quando um app bloqueado é aberto, dá para pedir para desbloquear. " +
                        "Esses valores controlam quanto tempo isso leva.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = wait,
                    onValueChange = { v -> if (v.all { it.isDigit() } && v.length <= 3) wait = v },
                    label = { Text("Tempo de espera (minutos)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = grant,
                    onValueChange = { v -> if (v.all { it.isDigit() } && v.length <= 3) grant = v },
                    label = { Text("Duração do desbloqueio (minutos)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                wait.toIntOrNull()?.let { if (it > 0) UnlockFlow.setWaitMinutes(ctx, it) }
                grant.toIntOrNull()?.let { if (it > 0) UnlockFlow.setGrantMinutes(ctx, it) }
                onDismiss()
            }) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun ServiceCard(onOpenSettings: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = cs.errorContainer, contentColor = cs.onErrorContainer)
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text("Serviço desativado", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text("Ative o Bloqueador em Acessibilidade para os bloqueios funcionarem.",
                style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(12.dp))
            Button(onClick = onOpenSettings) { Text("Abrir configurações") }
        }
    }
}

@Composable
private fun PauseCard(paused: Boolean, onChange: (Boolean) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (paused) cs.tertiaryContainer else cs.surface,
            contentColor = if (paused) cs.onTertiaryContainer else cs.onSurface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (paused) "Bloqueios pausados hoje" else "Pausar bloqueios hoje",
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold
                )
                Text(
                    if (paused) "Voltam a valer amanhã." else "Libera todos os apps só por hoje.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Switch(checked = paused, onCheckedChange = onChange)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RuleCard(r: Rule, onEdit: () -> Unit, onToggle: () -> Unit, onDelete: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = cs.surface, contentColor = cs.onSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(Modifier.clickable { onEdit() }.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).alpha(if (r.on) 1f else 0.5f), verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(r.pkg)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(r.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(daysLabel(r.days), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                }
                Switch(checked = r.on, onCheckedChange = { onToggle() })
            }
            Spacer(Modifier.height(12.dp))
            FlowRow(
                Modifier.alpha(if (r.on) 1f else 0.5f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                r.slots.forEach { s ->
                    Surface(shape = RoundedCornerShape(50), color = cs.primaryContainer) {
                        Text(
                            slotLabel(s),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.labelLarge,
                            color = cs.onPrimaryContainer
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onEdit) { Text("Editar") }
                TextButton(onClick = onDelete) { Text("Excluir") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun RuleSheet(initial: Rule?, onDismiss: () -> Unit, onSave: (Rule) -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var app by remember { mutableStateOf(initial?.let { it.pkg to it.label }) }
    var days by remember { mutableStateOf(initial?.days ?: setOf(2, 3, 4, 5, 6)) }
    var slots by remember { mutableStateOf(initial?.slots ?: listOf(Slot(12 * 60, 14 * 60))) }
    var picking by remember { mutableStateOf(false) }

    fun pick(v: Int, set: (Int) -> Unit) =
        TimePickerDialog(ctx, { _, h, m -> set(h * 60 + m) }, v / 60, v % 60, true).show()

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = cs.surface) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                if (initial == null) "Nova regra" else "Editar regra",
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold
            )

            Text("App", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
            OutlinedButton(onClick = { picking = true }, modifier = Modifier.fillMaxWidth()) {
                app?.let { AppIcon(it.first, 24.dp); Spacer(Modifier.width(8.dp)) }
                Text(app?.second ?: "Escolher app")
            }

            Text("Dias", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DIAS.forEachIndexed { i, n ->
                    val d = i + 1
                    FilterChip(
                        selected = d in days,
                        onClick = { days = if (d in days) days - d else days + d },
                        label = { Text(n) }
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { days = (1..7).toSet() }) { Text("Todos") }
                TextButton(onClick = { days = setOf(2, 3, 4, 5, 6) }) { Text("Úteis") }
                TextButton(onClick = { days = setOf(1, 7) }) { Text("Fim de semana") }
            }

            Text("Horários de bloqueio", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
            slots.forEachIndexed { i, s ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { pick(s.start) { v -> slots = slots.toMutableList().also { it[i] = it[i].copy(start = v) } } },
                        modifier = Modifier.weight(1f)
                    ) { Text(fmt(s.start)) }
                    Text("até", color = cs.onSurfaceVariant)
                    OutlinedButton(
                        onClick = { pick(s.end) { v -> slots = slots.toMutableList().also { it[i] = it[i].copy(end = v) } } },
                        modifier = Modifier.weight(1f)
                    ) { Text(fmt(s.end)) }
                    if (slots.size > 1) {
                        TextButton(onClick = { slots = slots.toMutableList().also { it.removeAt(i) } }) { Text("✕") }
                    }
                }
            }
            TextButton(onClick = { slots = slots + Slot(18 * 60, 20 * 60) }) { Text("+ Adicionar horário") }
            Text(
                "Início e fim iguais = dia todo. Fim menor que o início atravessa a meia-noite.",
                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant
            )

            Button(
                modifier = Modifier.fillMaxWidth(),
                enabled = app != null && days.isNotEmpty() && slots.isNotEmpty(),
                onClick = {
                    onSave(
                        Rule(
                            initial?.id ?: UUID.randomUUID().toString(),
                            app!!.first, app!!.second, days, slots, initial?.on ?: true
                        )
                    )
                }
            ) { Text("Salvar") }
        }
    }

    if (picking) {
        AppPickerDialog(onDismiss = { picking = false }, onPick = { app = it; picking = false })
    }
}

@Composable
private fun AppPickerDialog(onDismiss: () -> Unit, onPick: (Pair<String, String>) -> Unit) {
    val ctx = LocalContext.current
    val apps = remember { loadApps(ctx) }
    var q by remember { mutableStateOf("") }
    val filtered = apps.filter { it.second.contains(q, ignoreCase = true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Escolher app") },
        text = {
            Column {
                OutlinedTextField(
                    value = q, onValueChange = { q = it },
                    placeholder = { Text("Buscar") },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.heightIn(max = 380.dp)) {
                    items(filtered, key = { it.first }) { a ->
                        Row(
                            Modifier.fillMaxWidth().clickable { onPick(a) }.padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AppIcon(a.first, 36.dp)
                            Spacer(Modifier.width(12.dp))
                            Text(a.second)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Fechar") } }
    )
}
