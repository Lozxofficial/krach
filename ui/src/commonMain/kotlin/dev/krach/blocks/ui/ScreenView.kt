package dev.krach.blocks.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.krach.blocks.screen.UiEvent
import dev.krach.blocks.screen.UiHost
import dev.krach.blocks.screen.UiNode
import kotlinx.coroutines.channels.Channel

/**
 * Holds the screen a running program is showing.
 *
 * Presses and keystrokes go into a channel that [show] drains on the interpreter's own coroutine,
 * so a block program's screen never runs two things at once - the same bargain the server blocks
 * make, and for the same reason.
 */
class ComposeUiHost : UiHost {

    var screen by mutableStateOf<UiNode?>(null)
        private set

    private var events: Channel<UiEvent>? = null

    override suspend fun show(initial: UiNode, handle: suspend (UiEvent) -> UiNode) {
        val channel = Channel<UiEvent>(Channel.UNLIMITED)
        screen = initial
        events = channel
        try {
            for (event in channel) {
                screen = handle(event)
            }
        } finally {
            events = null
            screen = null
        }
    }

    /** Called from the drawn screen; ignored when no program is showing one. */
    fun send(event: UiEvent) {
        events?.trySend(event)
    }
}

/** Draws what a block program asked for. */
@Composable
fun ScreenView(node: UiNode, onEvent: (UiEvent) -> Unit) {
    when (node) {
        is UiNode.Column -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            node.children.forEach { ScreenView(it, onEvent) }
        }

        is UiNode.Row -> Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            node.children.forEach { ScreenView(it, onEvent) }
        }

        is UiNode.Text -> Text(
            text = node.text,
            style = if (node.heading) {
                MaterialTheme.typography.headlineSmall
            } else {
                MaterialTheme.typography.bodyLarge
            },
        )

        is UiNode.Button -> Button(onClick = { onEvent(UiEvent(node.actionId)) }) {
            Text(node.label)
        }

        is UiNode.Field -> OutlinedTextField(
            value = node.value,
            onValueChange = { onEvent(UiEvent(node.fieldId, it)) },
            label = { Text(node.label) },
            singleLine = true,
        )

        UiNode.Space -> Spacer(Modifier.height(8.dp))
    }
}
