package io.github.hespius.onsite.ui.settings.appearance

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.hespius.onsite.R
import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.model.ColorSource
import io.github.hespius.onsite.domain.model.ThemeMode
import io.github.hespius.onsite.ui.component.OnsiteCard
import io.github.hespius.onsite.ui.component.OnsitePreview
import io.github.hespius.onsite.ui.component.OnsitePreviews
import io.github.hespius.onsite.ui.component.SectionHeader
import io.github.hespius.onsite.ui.component.SubScreenScaffold
import io.github.hespius.onsite.ui.theme.OnsiteRadius
import io.github.hespius.onsite.ui.theme.OnsiteSizes
import io.github.hespius.onsite.ui.theme.OnsiteSpacing
import io.github.hespius.onsite.ui.theme.isDarkTheme
import io.github.hespius.onsite.ui.theme.onsiteColorScheme

private const val PRESETS_PER_ROW = 4
private const val LARGE_FONT_SCALE = 1.3f
private const val DARK_CHECK_LUMINANCE = 0.4f
private val SwatchSize = 40.dp
private val PreviewSwatchSize = 52.dp
private val ThemeModes =
    listOf(
        ThemeMode.DARK to R.string.appearance_mode_dark,
        ThemeMode.LIGHT to R.string.appearance_mode_light,
        ThemeMode.SYSTEM to R.string.appearance_mode_system,
    )

/** Hilt-backed entry point of the Appearance sub-screen. Saving stores the draft; the screen goes back once the write succeeds. */
@Composable
fun AppearanceRoute(
    onBack: () -> Unit,
    onOpenPro: () -> Unit,
    viewModel: AppearanceViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.saved.collect { onBack() } }
    val callbacks =
        AppearanceCallbacks(
            onThemeMode = viewModel::setThemeMode,
            onWallpaper = viewModel::selectWallpaper,
            onPreset = viewModel::selectPreset,
            onHexChange = viewModel::setHex,
            onSave = { viewModel.save() },
            onOpenPro = onOpenPro,
        )
    AppearanceScreen(state, callbacks, onBack, wallpaperSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
}

@Composable
fun AppearanceScreen(
    state: AppearanceUiState,
    callbacks: AppearanceCallbacks,
    onBack: () -> Unit,
    wallpaperSupported: Boolean,
) {
    SubScreenScaffold(title = stringResource(R.string.appearance_title), onBack = onBack) {
        ThemeSection(state.appearance.themeMode, callbacks.onThemeMode)
        ColorSection(state, callbacks, wallpaperSupported)
        PreviewSection(state.appearance, wallpaperSupported)
        SaveSection(state.canSave, state.saving, state.saveFailed, callbacks.onSave)
    }
}

@Composable
private fun ThemeSection(
    selected: ThemeMode,
    onThemeMode: (ThemeMode) -> Unit,
) {
    SectionHeader(stringResource(R.string.appearance_theme))
    if (isLargeFont()) {
        Column(Modifier.fillMaxWidth().selectableGroup()) {
            ThemeModes.forEach { (mode, label) ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = OnsiteSizes.touchTarget)
                        .selectable(selected = mode == selected, onClick = { onThemeMode(mode) }, role = Role.RadioButton)
                        .testTag("appearance_mode_${mode.name.lowercase()}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(OnsiteSpacing.md),
                ) {
                    RadioButton(selected = mode == selected, onClick = null)
                    Text(stringResource(label), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    } else {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            ThemeModes.forEachIndexed { index, (mode, label) ->
                SegmentedButton(
                    selected = mode == selected,
                    onClick = { onThemeMode(mode) },
                    shape = SegmentedButtonDefaults.itemShape(index, ThemeModes.size),
                    icon = {},
                    modifier = Modifier.heightIn(min = OnsiteSizes.touchTarget).testTag("appearance_mode_${mode.name.lowercase()}"),
                ) {
                    Text(stringResource(label), maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

/** True when the user's font scale is large enough that side-by-side short labels would break. */
@Composable
private fun isLargeFont(): Boolean = LocalDensity.current.fontScale > LARGE_FONT_SCALE

@Composable
private fun ColorSection(
    state: AppearanceUiState,
    callbacks: AppearanceCallbacks,
    wallpaperSupported: Boolean,
) {
    val source = state.appearance.colorSource
    SectionHeader(stringResource(R.string.appearance_color))
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(OnsiteSpacing.md)) {
        if (wallpaperSupported) {
            WallpaperOption(selected = source is ColorSource.Wallpaper, onClick = callbacks.onWallpaper)
        }
        OnsiteCard(Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.appearance_presets), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Column(Modifier.padding(top = OnsiteSpacing.sm), verticalArrangement = Arrangement.spacedBy(OnsiteSpacing.xs)) {
                ColorSource.PRESETS.map { it.argb }.chunked(PRESETS_PER_ROW).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        row.forEach { seed ->
                            PresetSwatch(seed, selected = (source as? ColorSource.Seed)?.argb == seed, onClick = { callbacks.onPreset(seed) })
                        }
                    }
                }
            }
        }
    }
    if (state.companyColorLocked) {
        LockedCompanyColor(callbacks.onOpenPro)
    } else {
        OnsiteCard(Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.appearance_company), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            HexColorField(
                value = state.hex,
                isError = state.hexInvalid,
                onValueChange = callbacks.onHexChange,
                modifier = Modifier.padding(top = OnsiteSpacing.sm),
            )
        }
    }
}

/** Stands in for the hex field on the standard plan: one button that opens the Onsite Pro screen. */
@Composable
private fun LockedCompanyColor(onOpenPro: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    OnsiteCard(Modifier.fillMaxWidth(), padding = OnsiteSpacing.sm) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = OnsiteSizes.touchTarget)
                .clickable(role = Role.Button, onClick = onOpenPro)
                .padding(horizontal = OnsiteSpacing.sm)
                .testTag("appearance_company_locked"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(OnsiteSpacing.md),
        ) {
            Icon(Icons.Filled.Lock, contentDescription = null, tint = colors.onSurfaceVariant)
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.appearance_company), style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                Text(stringResource(R.string.appearance_company_locked_hint), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun WallpaperOption(
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    OnsiteCard(Modifier.fillMaxWidth(), padding = OnsiteSpacing.sm) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = OnsiteSizes.touchTarget)
                .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
                .padding(horizontal = OnsiteSpacing.sm)
                .testTag("appearance_color_wallpaper"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(OnsiteSpacing.md),
        ) {
            RadioButton(selected = selected, onClick = null)
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.appearance_wallpaper), style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                Text(stringResource(R.string.appearance_wallpaper_hint), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun PresetSwatch(
    seed: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val hex = HexColorParser.format(seed)
    val description = stringResource(R.string.appearance_preset_description, hex)
    val color = Color(seed)
    Box(
        Modifier
            .size(OnsiteSizes.touchTarget)
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .semantics { contentDescription = description }
            .testTag("appearance_preset_${hex.removePrefix("#")}"),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(SwatchSize)
                .background(color, CircleShape)
                .border(
                    width = if (selected) 3.dp else 1.dp,
                    color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = readableOn(color))
        }
    }
}

@Composable
private fun PreviewSection(
    appearance: Appearance,
    wallpaperSupported: Boolean,
) {
    val scheme = previewScheme(appearance, wallpaperSupported)
    val ownColor = (appearance.colorSource as? ColorSource.Seed)?.argb?.let { Color(it) } ?: scheme.primary
    val colors = MaterialTheme.colorScheme
    SectionHeader(stringResource(R.string.appearance_preview_title))
    OnsiteCard(Modifier.fillMaxWidth().testTag("appearance_preview_result")) {
        Row(
            Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.testTag("appearance_preview_own"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(OnsiteSpacing.md),
        ) {
            Box(Modifier.size(PreviewSwatchSize).background(ownColor, RoundedCornerShape(OnsiteRadius.chip)))
            Column {
                Text(stringResource(R.string.appearance_preview_own), style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
                Text(HexColorParser.format(ownColor.toArgb()), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
        val items =
            listOf(
                PreviewItem(R.string.appearance_preview_accent, scheme.primary, scheme.onPrimary, outlined = false),
                PreviewItem(R.string.appearance_preview_background, scheme.background, scheme.onBackground, outlined = true),
                PreviewItem(R.string.appearance_preview_text, scheme.surface, scheme.onSurface, outlined = true),
            )
        if (isLargeFont()) {
            Column(Modifier.padding(top = OnsiteSpacing.md), verticalArrangement = Arrangement.spacedBy(OnsiteSpacing.sm)) {
                items.forEach { PreviewTile(it, vertical = false) }
            }
        } else {
            Row(Modifier.fillMaxWidth().padding(top = OnsiteSpacing.md), horizontalArrangement = Arrangement.SpaceBetween) {
                items.forEach { PreviewTile(it, vertical = true, modifier = Modifier.weight(1f)) }
            }
        }
        Text(
            stringResource(R.string.appearance_preview_note),
            Modifier.padding(top = OnsiteSpacing.md),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
    }
}

private data class PreviewItem(
    val label: Int,
    val background: Color,
    val content: Color,
    val outlined: Boolean,
)

/** A colour square ("Aa" in its content colour) with its caption under it, or beside it when [vertical] is false. */
@Composable
private fun PreviewTile(
    item: PreviewItem,
    vertical: Boolean,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(OnsiteRadius.chip)
    val swatch: @Composable () -> Unit = {
        Box(
            Modifier
                .size(PreviewSwatchSize)
                .background(item.background, shape)
                .then(if (item.outlined) Modifier.border(BorderStroke(1.dp, MaterialTheme.colorScheme.outline), shape) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            Text("Aa", style = MaterialTheme.typography.titleSmall, color = item.content, maxLines = 1, softWrap = false)
        }
    }
    val caption: @Composable () -> Unit = {
        Text(
            stringResource(item.label),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
    if (vertical) {
        Column(
            modifier.semantics(mergeDescendants = true) {
            },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(OnsiteSpacing.xs),
        ) {
            swatch()
            caption()
        }
    } else {
        Row(
            modifier.semantics(mergeDescendants = true) {
            },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(OnsiteSpacing.md),
        ) {
            swatch()
            caption()
        }
    }
}

@Composable
private fun SaveSection(
    canSave: Boolean,
    saving: Boolean,
    saveFailed: Boolean,
    onSave: () -> Unit,
) {
    Button(
        onClick = onSave,
        enabled = canSave && !saving,
        shape = RoundedCornerShape(OnsiteRadius.chip),
        modifier = Modifier.fillMaxWidth().heightIn(min = OnsiteSizes.touchTarget).testTag("appearance_save"),
    ) {
        Text(stringResource(R.string.appearance_save))
    }
    if (saveFailed) {
        Text(
            stringResource(R.string.appearance_save_failed),
            Modifier.testTag("appearance_save_failed").semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }
    if (!canSave) {
        Text(
            stringResource(R.string.appearance_save_blocked),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }
    Box(Modifier.size(OnsiteSpacing.lg))
}

/** The scheme the theme would generate for [appearance], so the preview is exactly what saving gives. */
@Composable
private fun previewScheme(
    appearance: Appearance,
    wallpaperSupported: Boolean,
): ColorScheme {
    val systemDark = isSystemInDarkTheme()
    val context = LocalContext.current
    return remember(appearance, systemDark, wallpaperSupported) {
        val wallpaper =
            if (appearance.colorSource is ColorSource.Wallpaper && wallpaperSupported && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (isDarkTheme(appearance, systemDark)) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            } else {
                null
            }
        onsiteColorScheme(appearance, systemDark, wallpaper)
    }
}

private fun readableOn(background: Color): Color = if (background.luminance() > DARK_CHECK_LUMINANCE) Color.Black else Color.White

private val PreviewSeed = 0xFFE30613.toInt()

@OnsitePreviews
@Composable
private fun AppearanceScreenPreview() {
    OnsitePreview { AppearanceScreen(AppearanceUiState(), AppearanceCallbacks(), onBack = {}, wallpaperSupported = true) }
}

@OnsitePreviews
@Composable
private fun AppearanceScreenCompanyColorPreview() {
    OnsitePreview {
        AppearanceScreen(
            AppearanceUiState(Appearance(ThemeMode.LIGHT, ColorSource.Seed(PreviewSeed)), hex = "#E30613"),
            AppearanceCallbacks(),
            onBack = {},
            wallpaperSupported = false,
        )
    }
}

@OnsitePreviews
@Composable
private fun AppearanceScreenInvalidHexPreview() {
    OnsitePreview {
        AppearanceScreen(AppearanceUiState(hex = "#E3", hexInvalid = true), AppearanceCallbacks(), onBack = {}, wallpaperSupported = true)
    }
}

@OnsitePreviews
@Composable
private fun AppearanceScreenCompanyColorLockedPreview() {
    OnsitePreview {
        AppearanceScreen(AppearanceUiState(companyColorLocked = true), AppearanceCallbacks(), onBack = {}, wallpaperSupported = true)
    }
}
