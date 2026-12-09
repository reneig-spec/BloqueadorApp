package com.example.bloqueador

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

class BlockActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val pkg = intent.getStringExtra("pkg") ?: ""
        val label = try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
        } catch (e: Exception) { pkg }
        setContent {
            BloqueadorTheme {
                val cs = MaterialTheme.colorScheme
                val ctx = LocalContext.current
                var status by remember { mutableStateOf(UnlockFlow.status(ctx, pkg)) }

                LaunchedEffect(pkg) {
                    while (true) {
                        status = UnlockFlow.status(ctx, pkg)
                        delay(1000)
                    }
                }

                Column(
                    Modifier.fillMaxSize().background(cs.background).padding(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        Modifier.size(96.dp).clip(CircleShape).background(cs.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) { Text("🔒", fontSize = 40.sp) }
                    Spacer(Modifier.height(24.dp))
                    Text(
                        "$label está bloqueado",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = cs.onBackground,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Esse horário foi definido por você.",
                        color = cs.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(32.dp))
                    Button(onClick = { goHome() }) { Text("Voltar") }

                    Spacer(Modifier.height(24.dp))
                    when (val st = status) {
                        is UnlockFlow.Status.None -> {
                            TextButton(onClick = { UnlockFlow.startWait(ctx, pkg); status = UnlockFlow.status(ctx, pkg) }) {
                                Text("Desbloquear agora (espera de ${UnlockFlow.waitMinutes(ctx)} min)")
                            }
                        }
                        is UnlockFlow.Status.Waiting -> {
                            val m = st.secondsLeft / 60
                            val s = st.secondsLeft % 60
                            Text(
                                "Liberando em %d:%02d".format(m, s),
                                color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium
                            )
                            Spacer(Modifier.height(4.dp))
                            TextButton(onClick = { UnlockFlow.cancelWait(ctx, pkg); status = UnlockFlow.status(ctx, pkg) }) {
                                Text("Cancelar")
                            }
                        }
                        is UnlockFlow.Status.Ready -> {
                            Button(
                                colors = ButtonDefaults.buttonColors(containerColor = cs.tertiaryContainer, contentColor = cs.onTertiaryContainer),
                                onClick = {
                                    UnlockFlow.confirmUnlock(ctx, pkg)
                                    status = UnlockFlow.status(ctx, pkg)
                                }
                            ) { Text("Desbloquear por ${UnlockFlow.grantMinutes(ctx)} minutos") }
                        }
                        is UnlockFlow.Status.Unlocked -> {
                            Text(
                                "Desbloqueado por mais ${st.minutesLeft} min",
                                color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() = goHome()

    private fun goHome() {
        startActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        finish()
    }
}
