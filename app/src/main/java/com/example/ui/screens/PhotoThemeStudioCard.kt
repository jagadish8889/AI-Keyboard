package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoCameraBack
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.KeyboardPreferences
import com.example.data.model.KeyShapeStyle
import com.example.data.model.ThemeEditorStatus
import com.example.ui.keyboard.KeySoundType
import com.example.ui.keyboard.KeyboardFeedbackHelper
import com.example.ui.theme.AmberSpark
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.CustomThemeSwatches
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.KeyboardPhotoStorage
import com.example.ui.theme.KeyboardThemePreset
import com.example.ui.theme.LuminousIndigo
import com.example.ui.theme.MintSignal
import com.example.viewmodel.KeyCraftViewModel
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Subscription-gated Photo & Custom Theme Studio.
 * Uses Google Play-compliant zero-permission Android Photo Picker (PickVisualMedia).
 */
@Composable
fun PhotoThemeStudioCard(
    prefs: KeyboardPreferences,
    themeEditorStatus: ThemeEditorStatus?,
    isSubscriptionUnlocked: Boolean,
    isUnlocking: Boolean,
    viewModel: KeyCraftViewModel,
    onUnlockThemeEditor: () -> Unit,
    onOpenPlans: () -> Unit
) {
    val activeTheme = remember(prefs.themeId) { KeyboardThemePreset.fromId(prefs.themeId) }
    val keyShape = remember(prefs.keyShapeStyle) { KeyShapeStyle.fromId(prefs.keyShapeStyle) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.applyPickedPhotoTheme(uri)
        }
    }

    val photoBitmap = remember(prefs.photoBackgroundPath, prefs.photoBackgroundUpdatedAt, isSubscriptionUnlocked) {
        if (isSubscriptionUnlocked && prefs.photoBackgroundPath.isNotBlank()) {
            KeyboardPhotoStorage.loadBitmap(prefs.photoBackgroundPath)?.asImageBitmap()
        } else {
            null
        }
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            1.2.dp,
            if (isSubscriptionUnlocked) MintSignal.copy(alpha = 0.55f) else AmberSpark.copy(alpha = 0.55f)
        )
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.PhotoCameraBack,
                        contentDescription = null,
                        tint = if (isSubscriptionUnlocked) MintSignal else AmberSpark
                    )
                    Column {
                        Text(
                            text = "Photo Theme Studio",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isSubscriptionUnlocked) {
                                "Custom gallery wallpaper, glass key opacity & colors"
                            } else {
                                "Subscription / Theme Editor add-on required"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isSubscriptionUnlocked) MintSignal.copy(alpha = 0.16f) else AmberSpark.copy(alpha = 0.18f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (isSubscriptionUnlocked) Icons.Default.WorkspacePremium else Icons.Default.Lock,
                            contentDescription = null,
                            tint = if (isSubscriptionUnlocked) MintSignal else AmberSpark,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = if (isSubscriptionUnlocked) "PRO" else "LOCKED",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isSubscriptionUnlocked) MintSignal else AmberSpark
                        )
                    }
                }
            }

            // Live Mini Keyboard Preview (shows photo + dim + key opacity + shape + label color)
            LiveMiniKeyboardPreview(
                theme = activeTheme,
                keyShape = keyShape,
                photoBitmap = photoBitmap,
                dimOverlay = if (isSubscriptionUnlocked) prefs.photoBackgroundDim else 0.35f,
                keyOpacity = if (isSubscriptionUnlocked) prefs.keyOpacity else 0.85f,
                keyTextColor = if (isSubscriptionUnlocked) {
                    CustomThemeSwatches.toComposeColorOrNull(prefs.customKeyTextColorHex) ?: activeTheme.keyText
                } else activeTheme.keyText,
                accentColor = if (isSubscriptionUnlocked) {
                    CustomThemeSwatches.toComposeColorOrNull(prefs.customAccentColorHex) ?: activeTheme.aiAccentStart
                } else activeTheme.aiAccentStart,
                isLockedOverlay = !isSubscriptionUnlocked
            )

            if (!isSubscriptionUnlocked) {
                val priceLabel = themeEditorStatus?.let { status ->
                    if (status.price > 0.0) {
                        val formatted = if (status.price % 1.0 == 0.0) status.price.toInt().toString()
                        else String.format(Locale.US, "%.2f", status.price)
                        "Unlock ${status.currencySymbol}$formatted"
                    } else {
                        "Unlock Free"
                    }
                } ?: "Unlock Theme Studio"

                Text(
                    text = themeEditorStatus?.message?.takeIf { it.isNotBlank() }
                        ?: "Set any photo from your gallery as your keyboard background, adjust frosted key transparency, and customize key text & glow colors with an active Pro Subscription or Theme Editor unlock.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            onUnlockThemeEditor()
                            onOpenPlans()
                        },
                        enabled = !isUnlocking,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("photo_theme_unlock_button")
                    ) {
                        Icon(Icons.Default.WorkspacePremium, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(priceLabel, style = MaterialTheme.typography.labelLarge)
                    }
                    OutlinedButton(
                        onClick = onOpenPlans,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(0.9f)
                            .testTag("photo_theme_view_plans_button")
                    ) {
                        Text("View Plans", style = MaterialTheme.typography.labelLarge)
                    }
                }
            } else {
                // UNLOCKED CONTROLS: Pick Photo, Remove Photo, Dim Slider, Opacity Slider, Color Swatches
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pick_keyboard_photo_button")
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (prefs.photoBackgroundPath.isBlank()) "Choose Photo" else "Change Photo",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    if (prefs.photoBackgroundPath.isNotBlank()) {
                        OutlinedButton(
                            onClick = { viewModel.clearPhotoBackground() },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, CoralAlert.copy(alpha = 0.5f)),
                            modifier = Modifier.testTag("remove_keyboard_photo_button")
                        ) {
                            Icon(
                                Icons.Default.DeleteOutline,
                                contentDescription = "Remove photo",
                                tint = CoralAlert,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Remove", color = CoralAlert, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                // Photo Darkness / Dim Scrim Slider
                if (prefs.photoBackgroundPath.isNotBlank()) {
                    SliderSettingRow(
                        label = "Photo Dim Overlay",
                        valueText = "${(prefs.photoBackgroundDim * 100f).roundToInt()}%",
                        value = prefs.photoBackgroundDim,
                        range = 0.0f..0.85f,
                        testTag = "photo_dim_slider",
                        onValueChange = { viewModel.setPhotoBackgroundDim(it) }
                    )
                }

                // Keycap Transparency / Opacity Slider
                SliderSettingRow(
                    label = "Key Transparency / Opacity",
                    valueText = "${(prefs.keyOpacity * 100f).roundToInt()}%",
                    value = prefs.keyOpacity,
                    range = 0.0f..1.0f,
                    testTag = "key_opacity_slider",
                    onValueChange = { viewModel.setKeyOpacity(it) }
                )

                // Key Label Text Color Swatches
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Key Text Color",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CustomThemeSwatches.keyTextColors.forEach { swatch ->
                            val selected = prefs.customKeyTextColorHex == swatch.argbHex
                            ColorSwatchChip(
                                label = swatch.label,
                                color = if (swatch.argbHex == 0L) activeTheme.keyText else Color(swatch.argbHex.toInt()),
                                isAuto = swatch.argbHex == 0L,
                                selected = selected,
                                testTag = "key_text_color_${swatch.id}",
                                onClick = { viewModel.setCustomKeyTextColorHex(swatch.argbHex) }
                            )
                        }
                    }
                }

                // Accent / Glow Color Swatches
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Accent & AI Button Color",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CustomThemeSwatches.accentColors.forEach { swatch ->
                            val selected = prefs.customAccentColorHex == swatch.argbHex
                            ColorSwatchChip(
                                label = swatch.label,
                                color = if (swatch.argbHex == 0L) activeTheme.aiAccentStart else Color(swatch.argbHex.toInt()),
                                isAuto = swatch.argbHex == 0L,
                                selected = selected,
                                testTag = "key_accent_color_${swatch.id}",
                                onClick = { viewModel.setCustomAccentColorHex(swatch.argbHex) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveMiniKeyboardPreview(
    theme: KeyboardThemePreset,
    keyShape: KeyShapeStyle,
    photoBitmap: androidx.compose.ui.graphics.ImageBitmap?,
    dimOverlay: Float,
    keyOpacity: Float,
    keyTextColor: Color,
    accentColor: Color,
    isLockedOverlay: Boolean
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(114.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (photoBitmap == null && isLockedOverlay) {
                    Brush.linearGradient(listOf(LuminousIndigo.copy(alpha = 0.7f), ElectricCyan.copy(alpha = 0.55f), theme.boardBg))
                } else {
                    Brush.verticalGradient(listOf(theme.boardBg, theme.boardBg))
                }
            )
            .border(1.dp, theme.keyBorder.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
    ) {
        if (photoBitmap != null) {
            Image(
                bitmap = photoBitmap,
                contentDescription = "Keyboard photo preview",
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(Color.Black.copy(alpha = dimOverlay))
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            listOf(
                listOf("Q", "W", "E", "R", "T", "Y", "U", "I", "O", "P"),
                listOf("A", "S", "D", "F", "G", "H", "J", "K", "L")
            ).forEachIndexed { rowIdx, keys ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (rowIdx == 1) 10.dp else 0.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    keys.forEach { k ->
                        val bg = when {
                            keyShape.isBorderless || keyShape.isOutlineOnly -> Color.Transparent
                            else -> theme.keyBg.copy(alpha = keyOpacity)
                        }
                        val border = when {
                            keyShape.isBorderless -> null
                            keyShape.isOutlineOnly -> BorderStroke(1.dp, accentColor.copy(alpha = 0.75f))
                            else -> BorderStroke(0.5.dp, theme.keyBorder.copy(alpha = 0.5f))
                        }
                        Surface(
                            shape = RoundedCornerShape(keyShape.cornerRadiusDp.coerceAtMost(14).dp),
                            color = bg,
                            border = border,
                            modifier = Modifier
                                .weight(1f)
                                .height(27.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(k, fontSize = 11.sp, color = keyTextColor, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(keyShape.cornerRadiusDp.coerceAtMost(14).dp),
                    color = if (keyShape.isBorderless || keyShape.isOutlineOnly) Color.Transparent else theme.keySpecialBg.copy(alpha = keyOpacity),
                    border = if (keyShape.isOutlineOnly) BorderStroke(1.dp, accentColor.copy(alpha = 0.75f)) else null,
                    modifier = Modifier
                        .weight(1.3f)
                        .height(27.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("?123", fontSize = 10.sp, color = keyTextColor, fontWeight = FontWeight.Bold)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(keyShape.cornerRadiusDp.coerceAtMost(14).dp),
                    color = if (keyShape.isBorderless || keyShape.isOutlineOnly) Color.Transparent else theme.keyBg.copy(alpha = keyOpacity),
                    border = if (keyShape.isOutlineOnly) BorderStroke(1.dp, accentColor.copy(alpha = 0.75f)) else null,
                    modifier = Modifier
                        .weight(3.8f)
                        .height(27.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            if (photoBitmap != null) "Custom Photo Active" else "Live Preview",
                            fontSize = 10.sp,
                            color = keyTextColor.copy(alpha = 0.8f)
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(keyShape.cornerRadiusDp.coerceAtMost(14).dp),
                    color = accentColor,
                    modifier = Modifier
                        .weight(1.5f)
                        .height(27.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("✨ AI", fontSize = 10.sp, color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun ColorSwatchChip(
    label: String,
    color: Color,
    isAuto: Boolean,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier.testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(color)
                    .border(1.dp, Color.White.copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (selected) {
                    Icon(
                        Icons.Default.Check,
                        contentDescription = null,
                        tint = if (color == Color.White || color == Color(0xFFFDE047)) Color.Black else Color.White,
                        modifier = Modifier.size(11.dp)
                    )
                }
            }
            Text(
                text = if (isAuto) "Auto" else label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}

/**
 * Keyboard Size, Key Label Scale, Button Shape Style, Sound Volume & Vibration Intensity Controls.
 */
@Composable
fun KeyboardCustomizationCard(
    prefs: KeyboardPreferences,
    viewModel: KeyCraftViewModel
) {
    val context = LocalContext.current
    val view = LocalView.current

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column {
                    Text(
                        text = "Keyboard Size, Shape & Feedback",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Applies live to both the in-app keyboard & Android system IME",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 1. Key Button Shape Selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Key Button Style",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    KeyShapeStyle.entries.forEach { style ->
                        val selected = prefs.keyShapeStyle == style.id
                        Surface(
                            onClick = { viewModel.setKeyShapeStyle(style.id) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            else MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(
                                if (selected) 1.5.dp else 1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier.testTag("key_shape_${style.id}")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                // Visual mini keycap icon representing the shape
                                Box(
                                    modifier = Modifier
                                        .size(width = 34.dp, height = 24.dp)
                                        .clip(RoundedCornerShape(style.cornerRadiusDp.coerceAtMost(12).dp))
                                        .background(
                                            when {
                                                style.isBorderless || style.isOutlineOnly -> Color.Transparent
                                                selected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                                                else -> MaterialTheme.colorScheme.surfaceContainerHighest
                                            }
                                        )
                                        .then(
                                            if (style.isOutlineOnly) {
                                                Modifier.border(
                                                    1.4.dp,
                                                    MaterialTheme.colorScheme.primary,
                                                    RoundedCornerShape(style.cornerRadiusDp.coerceAtMost(12).dp)
                                                )
                                            } else if (!style.isBorderless) {
                                                Modifier.border(
                                                    0.8.dp,
                                                    MaterialTheme.colorScheme.outline,
                                                    RoundedCornerShape(style.cornerRadiusDp.coerceAtMost(12).dp)
                                                )
                                            } else Modifier
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "A",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Text(
                                    text = style.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }

            // 2. Keyboard Height / Size Scale + Quick Presets
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SliderSettingRow(
                    label = "Keyboard Height / Size",
                    valueText = "${(prefs.keyboardHeightScale * 100f).roundToInt()}%",
                    value = prefs.keyboardHeightScale,
                    range = 0.80f..1.35f,
                    testTag = "keyboard_height_slider",
                    onValueChange = { viewModel.setKeyboardHeightScale(it) }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "Compact" to 0.85f,
                        "Normal" to 1.00f,
                        "Tall" to 1.15f,
                        "XL" to 1.30f
                    ).forEach { (label, presetVal) ->
                        val active = kotlin.math.abs(prefs.keyboardHeightScale - presetVal) < 0.04f
                        Surface(
                            onClick = { viewModel.setKeyboardHeightScale(presetVal) },
                            shape = RoundedCornerShape(9.dp),
                            color = if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                            else MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(
                                1.dp,
                                if (active) MaterialTheme.colorScheme.primary else Color.Transparent
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // 3. Key Label / Font Size Scale
            SliderSettingRow(
                label = "Key Text / Label Size",
                valueText = "${(prefs.keyFontScale * 100f).roundToInt()}%",
                value = prefs.keyFontScale,
                range = 0.85f..1.35f,
                testTag = "key_font_scale_slider",
                onValueChange = { viewModel.setKeyFontScale(it) }
            )

            // 4. Keypress Sound Toggle + Volume Slider (with live preview click!)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            Icons.Default.VolumeUp,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(19.dp)
                        )
                        Column {
                            Text("Keypress Sound", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Audible mechanical click on key tap",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = prefs.soundEnabled,
                        onCheckedChange = { enabled ->
                            viewModel.setSoundEnabled(enabled)
                            if (enabled) {
                                KeyboardFeedbackHelper.triggerKeyFeedback(
                                    context, view, false, 0f, true, prefs.soundVolume, KeySoundType.STANDARD
                                )
                            }
                        },
                        modifier = Modifier.testTag("sound_enabled_switch")
                    )
                }
                if (prefs.soundEnabled) {
                    SliderSettingRow(
                        label = "Sound Volume",
                        valueText = "${(prefs.soundVolume * 100f).roundToInt()}%",
                        value = prefs.soundVolume,
                        range = 0.05f..1.0f,
                        testTag = "sound_volume_slider",
                        onValueChange = { viewModel.setSoundVolume(it) },
                        onValueChangeFinished = {
                            KeyboardFeedbackHelper.triggerKeyFeedback(
                                context, view, false, 0f, true, prefs.soundVolume, KeySoundType.STANDARD
                            )
                        }
                    )
                }
            }

            // 5. Haptic Vibration Toggle + Intensity Slider (with live preview buzz!)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            Icons.Default.Vibration,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(19.dp)
                        )
                        Column {
                            Text("Haptic Vibration", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Custom vibration strength on keypress",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = prefs.hapticFeedback,
                        onCheckedChange = { enabled ->
                            viewModel.setHapticFeedback(enabled)
                            if (enabled) {
                                KeyboardFeedbackHelper.triggerKeyFeedback(
                                    context, view, true, prefs.vibrationIntensity, false, 0f, KeySoundType.STANDARD
                                )
                            }
                        },
                        modifier = Modifier.testTag("haptic_enabled_switch")
                    )
                }
                if (prefs.hapticFeedback) {
                    SliderSettingRow(
                        label = "Vibration Intensity",
                        valueText = "${(prefs.vibrationIntensity * 100f).roundToInt()}%",
                        value = prefs.vibrationIntensity,
                        range = 0.05f..1.0f,
                        testTag = "vibration_intensity_slider",
                        onValueChange = { viewModel.setVibrationIntensity(it) },
                        onValueChangeFinished = {
                            KeyboardFeedbackHelper.triggerKeyFeedback(
                                context, view, true, prefs.vibrationIntensity, false, 0f, KeySoundType.STANDARD
                            )
                        }
                    )
                }
            }
        }
    }
}

/**
 * Extra Pro Keyboard Features (One-Handed Mode, Spacebar Cursor Swipe, Long-Press Symbols, Double-Space Period).
 */
@Composable
fun ProKeyboardFeaturesCard(
    prefs: KeyboardPreferences,
    viewModel: KeyCraftViewModel
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column {
                    Text("Pro Typing & Smart Controls", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "One-handed mode, glide cursor, clipboard history, D-pad & shortcuts",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // One-Handed Mode Segmented Selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "One-Handed Keyboard Mode",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("off" to "Full Width", "left" to "Left Hand", "right" to "Right Hand").forEach { (mode, label) ->
                        val active = prefs.oneHandedMode == mode
                        Surface(
                            onClick = { viewModel.setOneHandedMode(mode) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            else MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(
                                1.2.dp,
                                if (active) MaterialTheme.colorScheme.primary else Color.Transparent
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("one_handed_$mode")
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            ProSwitchItem(
                title = "Spacebar Cursor Swipe",
                subtitle = "Slide finger left or right across the spacebar to move cursor",
                checked = prefs.spacebarCursorSwipe,
                onCheckedChange = { viewModel.setSpacebarCursorSwipe(it) }
            )
            ProSwitchItem(
                title = "Double-Space Period",
                subtitle = "Double tap spacebar to insert a period and space automatically",
                checked = prefs.doubleSpacePeriod,
                onCheckedChange = { viewModel.setDoubleSpacePeriod(it) }
            )
            ProSwitchItem(
                title = "Long-Press Symbols on Letters",
                subtitle = "Hold Q-P for 1-0 and A-M for @ # $ _ & - + ( ) ! ?",
                checked = prefs.longPressSymbols,
                onCheckedChange = { viewModel.setLongPressSymbols(it) }
            )
            ProSwitchItem(
                title = "Dedicated Number Row",
                subtitle = "Always show digits 1-0 above the QWERTY keys",
                checked = prefs.showNumberRow,
                onCheckedChange = { viewModel.setShowNumberRow(it) }
            )
            ProSwitchItem(
                title = "Auto-Capitalization",
                subtitle = "Automatically capitalize after sentence punctuation",
                checked = prefs.autoCapitalize,
                onCheckedChange = { viewModel.setAutoCapitalize(it) }
            )
            ProSwitchItem(
                title = "App Dark Theme",
                subtitle = "Obsidian Slate dark canvas vs Frost Studio daylight",
                checked = prefs.appDarkMode,
                onCheckedChange = { viewModel.setAppDarkMode(it) }
            )
        }
    }
}

@Composable
private fun SliderSettingRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    testTag: String,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: (() -> Unit)? = null
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = range,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag)
        )
    }
}

@Composable
private fun ProSwitchItem(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
