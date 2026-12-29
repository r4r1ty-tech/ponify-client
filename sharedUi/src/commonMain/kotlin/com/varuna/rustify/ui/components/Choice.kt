// sharedUi/src/commonMain/kotlin/com/varuna/rustify/ui/components/Choice.kt
package com.varuna.rustify.ui.components

import androidx.compose.material3.MaterialTheme

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Two or three ways of one thing, side by side in one pill. */
@Composable
fun Choice(options: List<String>, chosen: Int, modifier: Modifier = Modifier, onChoose: (Int) -> Unit) {
    Row(modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(4.dp)) {
        options.forEachIndexed { i, name ->
            val on = i == chosen
            val back by animateColorAsState(if (on) MaterialTheme.colorScheme.primary else Color.Transparent)
            Text(
                name, color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, maxLines = 1,
                fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                modifier = Modifier.clip(CircleShape).background(back).selectable(on, role = Role.Tab) { onChoose(i) }.padding(horizontal = 18.dp, vertical = 9.dp),
            )
        }
    }
}
