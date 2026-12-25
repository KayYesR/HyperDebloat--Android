package io.github.kayyesr.hyperdebloat.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.kayyesr.hyperdebloat.core.AdStep

@Composable
fun AdsScreen(vm: MainViewModel) {
    val state by vm.ads.collectAsState()
    AdsContent(state, onOpen = vm::openAd, onDone = vm::adDone, onSkip = vm::adSkip, onAgain = vm::adAgain,
        onFreezeMsa = vm::freezeMsa, onFinish = vm::finishAds, onBack = vm::goHome)
}

/** The ad settings that apply to this phone, one at a time. Opened: the button turns into "Done". */
@Composable
fun AdsContent(
    state: AdsState,
    onOpen: (AdStep) -> Unit,
    onDone: (String) -> Unit,
    onSkip: (String) -> Unit,
    onAgain: (String) -> Unit,
    onFreezeMsa: () -> Unit,
    onFinish: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val current = state.current
    val list = rememberLazyListState()
    LaunchedEffect(current?.id) {
        val i = state.steps.indexOfFirst { it.id == current?.id }
        // The step before it stays visible, so the tick that was just earned can be seen.
        if (i > 1) list.animateScrollToItem(i - 1)
    }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.safeDrawingPadding()) {
            Row(Modifier.padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                Column(Modifier.weight(1f)) {
                    Text("Turn off ads", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text("${state.steps.count { it.id in state.done }} of ${state.steps.size} done", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            LazyColumn(state = list, modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                itemsIndexed(state.steps, key = { _, s -> s.id }) { n, s ->
                    val stepState = when {
                        s.id == current?.id -> StepState.CURRENT
                        s.id in state.done -> StepState.DONE
                        else -> StepState.LATER
                    }
                    val opened = state.opened == s.id
                    StepCard(n + 1, s.title + if (s.id in state.skipped) " (skipped)" else "", stepState,
                        s.doThis.mapIndexed { i, l -> if (s.doThis.size > 1) "${i + 1}. $l" else l }.joinToString("\n"),
                        doneText = "Done. Tap to do it again.",
                        button = if (opened) "Done, next" else "Open",
                        onClick = { if (opened) onDone(s.id) else onOpen(s) },
                        secondary = if (opened) "Open again" else "Skip",
                        onSecondary = { if (opened) onOpen(s) else onSkip(s.id) },
                        onCardClick = if (stepState == StepState.DONE || s.id in state.skipped) ({ onAgain(s.id) }) else null,
                        extra = {
                            Spacer(Modifier.height(10.dp))
                            Text("Wrong screen? ${s.path}. Names can differ a little.", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (s.note.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                Text(s.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                            }
                            if (s.id == "msa") {
                                Spacer(Modifier.height(10.dp))
                                OutlinedButton(onClick = onFreezeMsa, modifier = Modifier.fillMaxWidth()) { Text("Optional: freeze msa") }
                                Text("Stops msa completely. Undo it with Bring apps back.", style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        })
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp).navigationBarsPadding()) {
                if (current == null) PulsingButton("Finish", onFinish)
                else TextButton(onClick = onFinish, modifier = Modifier.fillMaxWidth()) { Text("Skip the rest") }
            }
        }
    }
}
