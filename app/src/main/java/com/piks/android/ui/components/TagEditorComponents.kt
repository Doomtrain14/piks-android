package com.piks.android.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.piks.android.ui.theme.PiksThemeColors

private val STARTER_TAG_SUGGESTIONS = listOf(
    "family",
    "travel",
    "friends",
    "food",
    "nature",
    "pets",
    "work",
    "receipts",
    "memories",
    "favorites",
)

/**
 * Shared smart tagging UI used in Lightbox Quick Tag Sheet, Lightbox Info Sheet,
 * and Multi-Select Bulk Tagging Sheet.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PiksTagEditorSection(
    currentTags: List<String>,
    recentTags: List<String>,
    libraryTags: List<String>,
    contextSuggestions: List<String> = emptyList(),
    onAddTag: (String) -> Unit,
    onRemoveTag: ((String) -> Unit)? = null,
    placeholder: String = "Add a tag (e.g. travel)",
    modifier: Modifier = Modifier,
) {
    val c = PiksThemeColors.current
    var input by remember { mutableStateOf("") }
    val query = input.trim().lowercase()

    val currentLower = remember(currentTags) { currentTags.map { it.lowercase() }.toSet() }

    val filteredRecent = remember(recentTags, currentLower, query) {
        recentTags
            .filter { it.lowercase() !in currentLower }
            .filter { query.isEmpty() || it.lowercase().contains(query) }
            .take(8)
    }

    val recentLower = remember(filteredRecent) { filteredRecent.map { it.lowercase() }.toSet() }

    val filteredSuggestions = remember(libraryTags, contextSuggestions, currentLower, recentLower, query) {
        val merged = LinkedHashMap<String, String>()
        for (tag in contextSuggestions) {
            val clean = tag.trim()
            if (clean.length in 2..32) merged.putIfAbsent(clean.lowercase(), clean)
        }
        for (tag in libraryTags) {
            val clean = tag.trim()
            if (clean.isNotEmpty()) merged.putIfAbsent(clean.lowercase(), clean)
        }
        for (tag in STARTER_TAG_SUGGESTIONS) {
            merged.putIfAbsent(tag.lowercase(), tag)
        }
        merged.values
            .filter { it.lowercase() !in currentLower && it.lowercase() !in recentLower }
            .filter { query.isEmpty() || it.lowercase().contains(query) }
            .take(10)
    }

    fun submitInput() {
        val clean = input.trim().removePrefix("#").trim()
        if (clean.isNotEmpty() && clean.lowercase() !in currentLower) {
            onAddTag(clean)
            input = ""
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (currentTags.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                currentTags.forEach { tag ->
                    InputChip(
                        selected = true,
                        onClick = { onRemoveTag?.invoke(tag) },
                        label = { Text("#$tag") },
                        trailingIcon = if (onRemoveTag != null) {
                            {
                                Icon(
                                    Icons.Outlined.Close,
                                    contentDescription = "Remove $tag",
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        } else {
                            null
                        },
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                placeholder = {
                    Text(placeholder, color = c.subtle, style = MaterialTheme.typography.bodyMedium)
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submitInput() }),
                shape = RoundedCornerShape(8.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = c.surface,
                    unfocusedContainerColor = c.surfaceSubtle.copy(alpha = 0.7f),
                    focusedBorderColor = c.accent,
                    unfocusedBorderColor = c.border,
                    focusedTextColor = c.ink,
                    unfocusedTextColor = c.ink,
                    cursorColor = c.accent,
                ),
                textStyle = MaterialTheme.typography.bodyMedium,
            )
            IconButton(
                onClick = { submitInput() },
                enabled = input.trim().isNotEmpty(),
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (input.trim().isNotEmpty()) c.accent else c.surfaceSubtle),
            ) {
                Icon(
                    Icons.Outlined.Add,
                    contentDescription = "Add tag",
                    tint = if (input.trim().isNotEmpty()) Color.White else c.subtle,
                )
            }
        }

        if (filteredRecent.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.History,
                        contentDescription = null,
                        tint = c.muted,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "Recently used",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.muted,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    filteredRecent.forEach { tag ->
                        SuggestionTagPill(
                            label = tag,
                            highlighted = true,
                            onClick = {
                                onAddTag(tag)
                                input = ""
                            },
                        )
                    }
                }
            }
        }

        if (filteredSuggestions.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.LocalOffer,
                        contentDescription = null,
                        tint = c.muted,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "Suggested",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.muted,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    filteredSuggestions.forEach { tag ->
                        SuggestionTagPill(
                            label = tag,
                            highlighted = false,
                            onClick = {
                                onAddTag(tag)
                                input = ""
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SuggestionTagPill(
    label: String,
    highlighted: Boolean,
    onClick: () -> Unit,
) {
    val c = PiksThemeColors.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (highlighted) c.accentSoft else c.surfaceSubtle)
            .border(
                width = 1.dp,
                color = if (highlighted) c.accent.copy(alpha = 0.28f) else c.border,
                shape = RoundedCornerShape(999.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = Icons.Outlined.Add,
            contentDescription = null,
            tint = if (highlighted) c.accent else c.muted,
            modifier = Modifier.size(13.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (highlighted) c.accentInk else c.ink,
            fontWeight = FontWeight.Medium,
        )
    }
}
