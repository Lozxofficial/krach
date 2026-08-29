package dev.krach.blocks.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The console and the generated Kotlin, side by side on a big screen and tabbed on a small one. */
@Composable
fun OutputPanel(state: EditorState, modifier: Modifier = Modifier) {
    var tab by remember { mutableStateOf(0) }
    Column(modifier) {
        TabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Console") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Kotlin") })
        }
        // weight, not fillMaxSize: a Column child that fills would overflow past the tabs.
        when (tab) {
            0 -> ConsolePanel(state, Modifier.weight(1f).fillMaxWidth())
            else -> CodePanel(state, Modifier.weight(1f).fillMaxWidth())
        }
    }
}

@Composable
fun ConsolePanel(state: EditorState, modifier: Modifier = Modifier) {
    val listState = rememberLazyListState()

    LaunchedEffect(state.console.size) {
        if (state.console.isNotEmpty()) listState.scrollToItem(state.console.size - 1)
    }

    Column(modifier.background(KrachColors.consoleBackground)) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (state.console.isEmpty()) {
                Text(
                    text = "Press Run to see what your blocks do.",
                    color = KrachColors.consoleText.copy(alpha = 0.55f),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(12.dp),
                )
            }
            SelectionContainer {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    itemsIndexed(state.console) { _, line ->
                        Text(
                            text = line.text.ifEmpty { " " },
                            color = when (line.kind) {
                                ConsoleKind.ERROR -> KrachColors.consoleError
                                ConsoleKind.INFO -> KrachColors.consoleText.copy(alpha = 0.6f)
                                ConsoleKind.PROMPT -> KrachColors.consolePrompt
                                ConsoleKind.ANSWER -> KrachColors.consoleText.copy(alpha = 0.8f)
                                ConsoleKind.OUTPUT -> KrachColors.consoleText
                            },
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                        )
                    }
                }
            }
        }

        val prompt = state.pendingPrompt
        if (prompt != null) {
            AnswerRow(prompt) { state.submitAnswer(it) }
        }
    }
}

@Composable
private fun AnswerRow(prompt: String, onSubmit: (String) -> Unit) {
    var answer by remember(prompt) { mutableStateOf("") }
    HorizontalDivider()
    Row(
        modifier = Modifier.fillMaxWidth().padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = answer,
            onValueChange = { answer = it },
            singleLine = true,
            label = { Text(prompt, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            modifier = Modifier.weight(1f),
        )
        Button(onClick = { onSubmit(answer) }) { Text("Answer") }
    }
}

@Composable
fun CodePanel(state: EditorState, modifier: Modifier = Modifier) {
    val code = state.generatedKotlin
    Column(modifier.background(MaterialTheme.colorScheme.surface)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "This is what your blocks mean in Kotlin.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            CopyButton(code)
        }
        HorizontalDivider()
        SelectionContainer(Modifier.weight(1f).fillMaxWidth()) {
            Text(
                text = code,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .horizontalScroll(rememberScrollState())
                    .padding(12.dp),
            )
        }
    }
}

@Composable
private fun CopyButton(code: String) {
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            kotlinx.coroutines.delay(1500)
            copied = false
        }
    }
    TextButton(
        onClick = {
            clipboard.setText(AnnotatedString(code))
            copied = true
        },
    ) { Text(if (copied) "Copied" else "Copy") }
}
