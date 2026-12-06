package com.example.ui.keyboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.ShortText
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Spellcheck
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AiAction
import com.example.data.model.CountryLanguage
import com.example.data.model.KeyboardAiResult
import com.example.data.model.ToneOption
import com.example.data.model.WorldLanguages
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.KeyboardThemePreset
import com.example.ui.theme.MintSignal

@Composable
fun AiActionMenuDeck(
    theme: KeyboardThemePreset,
    onSelectAction: (AiAction) -> Unit,
    onBackToKeys: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(256.dp)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = theme.aiAccentStart,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "AI Writing Tools",
                    style = MaterialTheme.typography.titleSmall,
                    color = theme.keyText,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = "11 Actions",
                style = MaterialTheme.typography.labelSmall,
                color = theme.keyText.copy(alpha = 0.6f)
            )
        }

        Spacer(Modifier.height(8.dp))

        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            verticalArrangement = Arrangement.spacedBy(7.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            contentPadding = PaddingValues(bottom = 8.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(AiAction.entries, key = { it.id }) { action ->
                Surface(
                    onClick = { onSelectAction(action) },
                    shape = RoundedCornerShape(13.dp),
                    color = theme.keyBg,
                    border = BorderStroke(1.dp, action.accentColor.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .height(64.dp)
                        .testTag("ai_action_${action.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(action.accentColor.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = actionIcon(action),
                                contentDescription = action.label,
                                tint = action.accentColor,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text(
                            text = action.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = theme.keyText,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ToneChangerDeck(
    theme: KeyboardThemePreset,
    tones: List<ToneOption>,
    onSelectTone: (ToneOption) -> Unit,
    onAddCustomTone: () -> Unit,
    onBackToAiMenu: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(266.dp)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onBackToAiMenu,
                    modifier = Modifier
                        .size(34.dp)
                        .testTag("tone_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to AI tools",
                        tint = theme.keyText,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.width(4.dp))
                Column {
                    Text(
                        text = "Tone Changer",
                        style = MaterialTheme.typography.titleSmall,
                        color = theme.keyText,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Tap any tone to rewrite your draft instantly",
                        style = MaterialTheme.typography.bodySmall,
                        color = theme.keyText.copy(alpha = 0.65f)
                    )
                }
            }

            Surface(
                onClick = onAddCustomTone,
                shape = RoundedCornerShape(10.dp),
                color = theme.aiAccentStart.copy(alpha = 0.2f),
                border = BorderStroke(1.dp, theme.aiAccentStart.copy(alpha = 0.65f)),
                modifier = Modifier.testTag("keyboard_add_custom_tone_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Add custom tone",
                        tint = theme.aiAccentStart,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "Custom",
                        style = MaterialTheme.typography.labelMedium,
                        color = theme.aiAccentStart,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            verticalArrangement = Arrangement.spacedBy(7.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            contentPadding = PaddingValues(bottom = 8.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(tones, key = { it.id }) { tone ->
                Surface(
                    onClick = { onSelectTone(tone) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (tone.isCustom) theme.aiAccentEnd.copy(alpha = 0.16f) else theme.keyBg,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (tone.isCustom) theme.aiAccentEnd.copy(alpha = 0.55f) else theme.keyBorder.copy(alpha = 0.7f)
                    ),
                    modifier = Modifier
                        .height(54.dp)
                        .testTag("tone_option_${tone.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(text = tone.emoji, fontSize = 16.sp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tone.name,
                                style = MaterialTheme.typography.labelMedium,
                                color = theme.keyText,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (tone.isCustom) {
                                Text(
                                    text = "Custom",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = theme.aiAccentStart,
                                    fontSize = 9.sp
                                )
                            }
                        }
                    }
                }
            }

            // Extra "+ Add Custom Tone" tile at the end of the grid as well
            item {
                Surface(
                    onClick = onAddCustomTone,
                    shape = RoundedCornerShape(12.dp),
                    color = theme.keySpecialBg,
                    border = BorderStroke(1.dp, theme.aiAccentStart.copy(alpha = 0.6f)),
                    modifier = Modifier.height(54.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Add custom tone",
                            tint = theme.aiAccentStart,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Add Tone",
                            style = MaterialTheme.typography.labelMedium,
                            color = theme.aiAccentStart,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MultiTranslateDeck(
    theme: KeyboardThemePreset,
    selectedCodes: List<String>,
    pinnedCodes: List<String>,
    onToggleLanguage: (String) -> Unit,
    onTogglePin: (String) -> Unit,
    onTranslateNow: (List<CountryLanguage>) -> Unit,
    onBackToAiMenu: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedRegion by remember { mutableStateOf("All") }
    val regions = listOf("All", "Pinned", "Europe", "Middle East", "Asia", "Americas")

    val filteredLanguages = remember(searchQuery, selectedRegion, pinnedCodes) {
        WorldLanguages.all.filter { lang ->
            val matchesRegion = when (selectedRegion) {
                "All" -> true
                "Pinned" -> pinnedCodes.contains(lang.code)
                else -> lang.region == selectedRegion
            }
            val q = searchQuery.trim()
            val matchesQuery = q.isEmpty() ||
                lang.languageName.contains(q, ignoreCase = true) ||
                lang.countryName.contains(q, ignoreCase = true) ||
                lang.nativeName.contains(q, ignoreCase = true)
            matchesRegion && matchesQuery
        }
    }

    val selectedLanguages = remember(selectedCodes) {
        selectedCodes.mapNotNull { WorldLanguages.byCode(it) }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(312.dp)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        // Header + Search
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(
                onClick = onBackToAiMenu,
                modifier = Modifier
                    .size(34.dp)
                    .testTag("translate_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = theme.keyText,
                    modifier = Modifier.size(18.dp)
                )
            }
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text(
                        "Search country or language (Arabic, Czech, German...)",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(
                        Icons.Default.Search,
                        contentDescription = null,
                        tint = theme.aiAccentStart,
                        modifier = Modifier.size(16.dp)
                    )
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall.copy(color = theme.keyText),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = theme.aiAccentStart,
                    unfocusedBorderColor = theme.keyBorder,
                    focusedContainerColor = theme.keySpecialBg,
                    unfocusedContainerColor = theme.keySpecialBg
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("translate_search_input")
            )
        }

        Spacer(Modifier.height(6.dp))

        // Region filter pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            regions.forEach { region ->
                val active = selectedRegion == region
                Surface(
                    onClick = { selectedRegion = region },
                    shape = RoundedCornerShape(20.dp),
                    color = if (active) theme.aiAccentStart.copy(alpha = 0.22f) else theme.keySpecialBg,
                    border = BorderStroke(
                        1.dp,
                        if (active) theme.aiAccentStart else theme.keyBorder.copy(alpha = 0.6f)
                    )
                ) {
                    Text(
                        text = region,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (active) theme.aiAccentStart else theme.keyText.copy(alpha = 0.8f),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        // Selected languages multi-pill bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Targets (${selectedLanguages.size}):",
                style = MaterialTheme.typography.labelSmall,
                color = theme.keyText.copy(alpha = 0.65f)
            )
            selectedLanguages.forEach { lang ->
                Surface(
                    onClick = { onToggleLanguage(lang.code) },
                    shape = RoundedCornerShape(10.dp),
                    color = theme.aiAccentStart.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, theme.aiAccentStart.copy(alpha = 0.55f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(lang.flag, fontSize = 12.sp)
                        Text(
                            text = lang.languageName,
                            style = MaterialTheme.typography.labelSmall,
                            color = theme.keyText
                        )
                        if (selectedLanguages.size > 1) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Remove ${lang.languageName}",
                                tint = theme.keyText.copy(alpha = 0.7f),
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        // Country-wise multi-select language list
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            items(filteredLanguages, key = { it.code }) { lang ->
                val isSelected = selectedCodes.contains(lang.code)
                val isPinned = pinnedCodes.contains(lang.code)
                Surface(
                    onClick = { onToggleLanguage(lang.code) },
                    shape = RoundedCornerShape(11.dp),
                    color = if (isSelected) theme.aiAccentStart.copy(alpha = 0.16f) else theme.keyBg,
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) theme.aiAccentStart else theme.keyBorder.copy(alpha = 0.55f)
                    ),
                    modifier = Modifier.testTag("lang_item_${lang.code}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = lang.flag, fontSize = 20.sp)
                        Spacer(Modifier.width(9.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = lang.languageName,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = theme.keyText
                                )
                                Text(
                                    text = lang.nativeName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = theme.aiAccentStart
                                )
                            }
                            Text(
                                text = "${lang.countryName} • ${lang.region}",
                                style = MaterialTheme.typography.bodySmall,
                                color = theme.keyText.copy(alpha = 0.62f),
                                fontSize = 11.sp
                            )
                        }
                        IconButton(
                            onClick = { onTogglePin(lang.code) },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = if (isPinned) Icons.Default.Star else Icons.Default.StarBorder,
                                contentDescription = "Pin ${lang.languageName}",
                                tint = if (isPinned) Color(0xFFFBBF24) else theme.keyText.copy(alpha = 0.45f),
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isSelected) theme.aiAccentStart else theme.keySpecialBg
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = "Selected",
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        // Translate CTA
        Button(
            onClick = { onTranslateNow(selectedLanguages) },
            shape = RoundedCornerShape(13.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
            contentPadding = PaddingValues(0.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(Brush.horizontalGradient(listOf(theme.aiAccentStart, theme.aiAccentEnd)))
                .testTag("run_multi_translate_button")
        ) {
            Icon(
                Icons.Default.Translate,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (selectedLanguages.size == 1) {
                    "Translate to ${selectedLanguages.first().languageName}"
                } else {
                    "Multi-Translate to ${selectedLanguages.size} Languages"
                },
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun AskAiDeck(
    theme: KeyboardThemePreset,
    query: String,
    onQueryChange: (String) -> Unit,
    onSubmit: (String?) -> Unit,
    onBackToAiMenu: () -> Unit
) {
    val quickPrompts = listOf(
        "Write a polite follow-up message",
        "Give me 3 strong opening lines",
        "Turn my draft into bullet points",
        "Write a warm thank-you note"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(246.dp)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBackToAiMenu, modifier = Modifier.size(34.dp)) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = theme.keyText,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.width(4.dp))
            Text(
                text = "Ask AI Anything",
                style = MaterialTheme.typography.titleSmall,
                color = theme.keyText,
                fontWeight = FontWeight.Bold
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = {
                    Text(
                        "Ask AI to write, explain, brainstorm...",
                        style = MaterialTheme.typography.bodySmall
                    )
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = theme.keyText),
                shape = RoundedCornerShape(13.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = theme.aiAccentStart,
                    unfocusedBorderColor = theme.keyBorder,
                    focusedContainerColor = theme.keySpecialBg,
                    unfocusedContainerColor = theme.keySpecialBg
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("ask_ai_input")
            )
            Surface(
                onClick = { onSubmit(query) },
                shape = RoundedCornerShape(13.dp),
                color = theme.aiAccentStart,
                modifier = Modifier
                    .size(50.dp)
                    .testTag("ask_ai_send_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send Ask AI prompt",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        Text(
            text = "Instant Prompts",
            style = MaterialTheme.typography.labelSmall,
            color = theme.keyText.copy(alpha = 0.65f)
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            quickPrompts.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    pair.forEach { prompt ->
                        Surface(
                            onClick = { onSubmit(prompt) },
                            shape = RoundedCornerShape(10.dp),
                            color = theme.keyBg,
                            border = BorderStroke(1.dp, theme.keyBorder.copy(alpha = 0.65f)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = prompt,
                                style = MaterialTheme.typography.bodySmall,
                                color = theme.keyText.copy(alpha = 0.9f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AiResultPreviewCard(
    result: KeyboardAiResult,
    theme: KeyboardThemePreset,
    onReplace: (String) -> Unit,
    onInsert: (String) -> Unit,
    onCopy: (String) -> Unit,
    onRegenerate: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        color = theme.toolbarBg,
        border = BorderStroke(1.dp, theme.aiAccentStart.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag("ai_result_preview_card")
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            when (result) {
                KeyboardAiResult.Idle -> Unit

                is KeyboardAiResult.Loading -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                strokeWidth = 2.2.dp,
                                color = theme.aiAccentStart,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "${result.actionLabel}...",
                                style = MaterialTheme.typography.labelLarge,
                                color = theme.keyText
                            )
                        }
                        IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Cancel", tint = theme.keyText.copy(alpha = 0.7f), modifier = Modifier.size(16.dp))
                        }
                    }
                }

                is KeyboardAiResult.StreamingText -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = theme.aiAccentStart, modifier = Modifier.size(15.dp))
                            Text(result.actionLabel, style = MaterialTheme.typography.labelMedium, color = theme.aiAccentStart)
                        }
                        CircularProgressIndicator(strokeWidth = 2.dp, color = theme.aiAccentStart, modifier = Modifier.size(14.dp))
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = result.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = theme.keyText,
                        modifier = Modifier
                            .heightIn(max = 120.dp)
                            .verticalScroll(rememberScrollState())
                    )
                }

                is KeyboardAiResult.TextResult -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MintSignal, modifier = Modifier.size(16.dp))
                            Text(
                                text = result.actionLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = MintSignal
                            )
                        }
                        Row {
                            IconButton(onClick = onRegenerate, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Default.Refresh, contentDescription = "Regenerate", tint = theme.keyText.copy(alpha = 0.8f), modifier = Modifier.size(17.dp))
                            }
                            IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = theme.keyText.copy(alpha = 0.7f), modifier = Modifier.size(17.dp))
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = result.resultText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = theme.keyText,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 128.dp)
                            .verticalScroll(rememberScrollState())
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            onClick = { onReplace(result.resultText) },
                            shape = RoundedCornerShape(10.dp),
                            color = theme.aiAccentStart,
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                                .testTag("ai_replace_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("Replace", style = MaterialTheme.typography.labelMedium, color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                        Surface(
                            onClick = { onInsert(result.resultText) },
                            shape = RoundedCornerShape(10.dp),
                            color = theme.keyBg,
                            border = BorderStroke(1.dp, theme.keyBorder),
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                                .testTag("ai_insert_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("Insert", style = MaterialTheme.typography.labelMedium, color = theme.keyText)
                            }
                        }
                        Surface(
                            onClick = { onCopy(result.resultText) },
                            shape = RoundedCornerShape(10.dp),
                            color = theme.keySpecialBg,
                            border = BorderStroke(1.dp, theme.keyBorder),
                            modifier = Modifier
                                .height(36.dp)
                                .testTag("ai_copy_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Copy", tint = theme.keyText, modifier = Modifier.size(14.dp))
                                Text("Copy", style = MaterialTheme.typography.labelMedium, color = theme.keyText)
                            }
                        }
                    }
                }

                is KeyboardAiResult.MultiTranslationResult -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "Multi-Translate (${result.translations.size})",
                                style = MaterialTheme.typography.labelLarge,
                                color = theme.aiAccentStart
                            )
                            Text(
                                text = "Detected: ${result.detectedSource}",
                                style = MaterialTheme.typography.labelSmall,
                                color = theme.keyText.copy(alpha = 0.65f)
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (result.translations.size > 1) {
                                Surface(
                                    onClick = {
                                        val combined = result.translations.joinToString("\n") {
                                            "${it.flag} ${it.languageName}: ${it.translatedText}"
                                        }
                                        onReplace(combined)
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    color = theme.aiAccentStart.copy(alpha = 0.2f)
                                ) {
                                    Text(
                                        text = "Use All",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = theme.aiAccentStart,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "Close translations", tint = theme.keyText.copy(alpha = 0.7f), modifier = Modifier.size(17.dp))
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 175.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        result.translations.forEach { item ->
                            Surface(
                                shape = RoundedCornerShape(11.dp),
                                color = theme.keyBg,
                                border = BorderStroke(1.dp, theme.keyBorder.copy(alpha = 0.6f))
                            ) {
                                Column(modifier = Modifier.padding(9.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(item.flag, fontSize = 15.sp)
                                            Text(
                                                text = "${item.languageName} (${item.countryName})",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = theme.aiAccentStart
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(
                                                text = "Replace",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MintSignal,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .clickable { onReplace(item.translatedText) }
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                            Text(
                                                text = "Copy",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = theme.keyText.copy(alpha = 0.75f),
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .clickable { onCopy(item.translatedText) }
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = item.translatedText,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = theme.keyText
                                    )
                                    if (item.pronunciationHint.isNotBlank()) {
                                        Text(
                                            text = item.pronunciationHint,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = theme.keyText.copy(alpha = 0.6f),
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                is KeyboardAiResult.SmartRepliesResult -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Smart Reply Suggestions",
                            style = MaterialTheme.typography.labelLarge,
                            color = theme.aiAccentStart
                        )
                        Row {
                            IconButton(onClick = onRegenerate, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Default.Refresh, contentDescription = "Regenerate replies", tint = theme.keyText.copy(alpha = 0.8f), modifier = Modifier.size(16.dp))
                            }
                            IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = theme.keyText.copy(alpha = 0.7f), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 170.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        result.replies.forEach { option ->
                            Surface(
                                onClick = { onReplace(option.replyText) },
                                shape = RoundedCornerShape(11.dp),
                                color = theme.keyBg,
                                border = BorderStroke(1.dp, theme.aiAccentStart.copy(alpha = 0.4f))
                            ) {
                                Column(modifier = Modifier.padding(9.dp)) {
                                    Text(
                                        text = option.styleLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = theme.aiAccentStart,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = option.replyText,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = theme.keyText
                                    )
                                }
                            }
                        }
                    }
                }

                is KeyboardAiResult.Error -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = result.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = CoralAlert,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            onClick = onRegenerate,
                            shape = RoundedCornerShape(8.dp),
                            color = CoralAlert.copy(alpha = 0.2f)
                        ) {
                            Text(
                                text = "Retry",
                                style = MaterialTheme.typography.labelSmall,
                                color = CoralAlert,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                        IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Close error", tint = theme.keyText.copy(alpha = 0.7f), modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}

fun actionIcon(action: AiAction): ImageVector = when (action) {
    AiAction.GRAMMAR -> Icons.Default.Spellcheck
    AiAction.TONE_CHANGE -> Icons.Default.Mood
    AiAction.REPLY -> Icons.AutoMirrored.Filled.Reply
    AiAction.TRANSLATE -> Icons.Default.Translate
    AiAction.ENHANCE_WORD -> Icons.Default.AutoFixHigh
    AiAction.ASK_AI -> Icons.Default.Psychology
    AiAction.CONTINUE_WRITING -> Icons.Default.EditNote
    AiAction.MAKE_LONGER -> Icons.Default.UnfoldMore
    AiAction.SUMMARIZE -> Icons.Default.FormatListBulleted
    AiAction.EMAIL_WRITING -> Icons.Default.Email
    AiAction.MAKE_SHORTER -> Icons.Default.UnfoldLess
}
