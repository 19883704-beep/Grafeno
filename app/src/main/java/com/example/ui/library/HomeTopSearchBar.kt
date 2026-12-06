package com.example.ui.library

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import com.example.core.model.AppBackdropMode
import com.example.core.model.MediaCategory
import com.example.core.model.MotionProfile
import com.example.ui.components.FrostedGlassSurface
import com.example.ui.theme.LocalLumaVisualConfig
import com.example.ui.theme.LumaTransitions
import com.example.ui.theme.PearlSurface
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

@Immutable
private data class CategoryChipBounds(
    val leftPx: Float,
    val widthPx: Float,
)

/**
 * Redesigned luminous frosted-glass top filter & morphing search bar.
 * - Category chips live inside a translucent glass dock with a 120Hz sliding glow capsule.
 * - Tapping the search orb smoothly slides & fades the category dock out horizontally while
 *   expanding the search capsule across the full horizontal width of the bar.
 */
@Composable
fun NetflixHomeTopBar(
    selectedCategory: MediaCategory,
    isSearchExpanded: Boolean,
    searchQuery: String,
    onSelectCategory: (MediaCategory) -> Unit,
    onToggleSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onClearSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val visualConfig = LocalLumaVisualConfig.current
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    val density = LocalDensity.current

    val searchActive = isSearchExpanded || searchQuery.isNotEmpty()
    val searchProgress by animateFloatAsState(
        targetValue = if (searchActive) 1f else 0f,
        animationSpec = LumaTransitions.floatSpec(visualConfig, baseMs = 240, dampingRatio = 0.80f, stiffness = 360f),
        label = "home_search_horizontal_morph",
    )

    LaunchedEffect(searchActive) {
        if (searchActive) {
            runCatching { focusRequester.requestFocus() }
        } else {
            focusManager.clearFocus()
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .height(50.dp),
    ) {
        val barMaxWidth = maxWidth
        val orbSize = 48.dp
        val dockGap = 10.dp
        val dockMaxWidth = (barMaxWidth - orbSize - dockGap).coerceAtLeast(120.dp)

        // Category Frosted Dock — smoothly slides horizontally left and fades out during search morph
        if (searchProgress < 0.995f) {
            val dockAlpha = (1f - searchProgress * 1.55f).coerceIn(0f, 1f)
            val dockScale = 1f - (0.055f * searchProgress)
            val slideOutPx = with(density) { 84.dp.toPx() }

            CategoryGlassDock(
                selectedCategory = selectedCategory,
                enabled = !searchActive,
                onSelectCategory = onSelectCategory,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .widthIn(max = dockMaxWidth)
                    .graphicsLayer {
                        alpha = dockAlpha
                        translationX = -searchProgress * slideOutPx
                        scaleX = dockScale
                        scaleY = dockScale
                    },
            )
        }

        // Morphing Search Orb -> Full-Width Horizontal Search Bar (anchored right)
        val currentWidth = lerp(orbSize, barMaxWidth, searchProgress)
        val searchOrbInteraction = remember { MutableInteractionSource() }
        val searchOrbPressed by searchOrbInteraction.collectIsPressedAsState()
        val orbPressScale by animateFloatAsState(
            targetValue = if (!searchActive && searchOrbPressed) 0.92f else 1f,
            animationSpec = LumaTransitions.floatSpec(visualConfig, baseMs = 150, dampingRatio = 0.72f),
            label = "search_orb_press_scale",
        )

        val searchTint = when {
            visualConfig.isLight -> PearlSurface
            visualConfig.backdropMode == AppBackdropMode.AMOLED_PURE -> Color(0xFF0C0F16)
            else -> Color(0xFF141D2E)
        }
        val expandedGlowAlpha = (0.14f + 0.34f * searchProgress).coerceIn(0f, 0.55f)
        val activeBorderColor = visualConfig.accentColor.copy(alpha = expandedGlowAlpha)

        Surface(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(currentWidth)
                .height(orbSize)
                .graphicsLayer {
                    scaleX = orbPressScale
                    scaleY = orbPressScale
                }
                .drawBehind {
                    if (searchProgress > 0.05f) {
                        drawRoundRect(
                            color = visualConfig.accentColor.copy(alpha = 0.14f * searchProgress),
                            topLeft = Offset(-2.dp.toPx(), 2.dp.toPx()),
                            size = size.copy(
                                width = size.width + 4.dp.toPx(),
                                height = size.height + 2.dp.toPx(),
                            ),
                            cornerRadius = CornerRadius(24.dp.toPx(), 24.dp.toPx()),
                        )
                    }
                },
            shape = RoundedCornerShape(24.dp),
            color = searchTint.copy(
                alpha = if (visualConfig.isLight) {
                    val t = ((visualConfig.glassCardOpacity - 0.25f) / 0.65f).coerceIn(0f, 1f)
                    (0.58f + t * 0.34f + 0.06f * searchProgress).coerceIn(0.54f, 0.96f)
                } else {
                    0.64f + 0.18f * searchProgress
                },
            ),
            shadowElevation = 0.dp,
            border = BorderStroke(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        if (searchProgress > 0.12f) {
                            activeBorderColor
                        } else if (visualConfig.isLight) {
                            Color.White.copy(alpha = (visualConfig.glassBorderOpacity * 2.1f).coerceIn(0.32f, 0.90f))
                        } else {
                            Color.White.copy(alpha = visualConfig.glassBorderOpacity.coerceIn(0.12f, 0.36f))
                        },
                        if (visualConfig.isLight) {
                            visualConfig.accentColor.copy(alpha = 0.22f + 0.28f * searchProgress)
                        } else {
                            visualConfig.accentColor.copy(alpha = 0.18f + 0.30f * searchProgress)
                        },
                    ),
                ),
            ),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = if (visualConfig.isLight) {
                                listOf(
                                    Color.White.copy(alpha = 0.65f),
                                    Color.Transparent,
                                )
                            } else {
                                listOf(
                                    Color.White.copy(alpha = 0.07f),
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.14f),
                                )
                            },
                        ),
                    ),
            ) {
                // Collapsed state: centered Search Orb button
                if (!searchActive && searchProgress < 0.18f) {
                    val iconAlpha = (1f - searchProgress / 0.18f).coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = searchOrbInteraction,
                                indication = null,
                                onClick = onToggleSearch,
                            )
                            .testTag("home_search_toggle"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Buscar",
                            tint = visualConfig.inkPrimary,
                            modifier = Modifier
                                .size(20.dp)
                                .graphicsLayer { alpha = iconAlpha },
                        )
                    }
                }

                // Expanded state: leading search icon, input, clear text, close collapse orb
                if (searchActive || searchProgress >= 0.12f) {
                    val contentAlpha = ((searchProgress - 0.15f) / 0.85f).coerceIn(0f, 1f)
                    val contentSlidePx = with(density) { 18.dp.toPx() * (1f - contentAlpha) }

                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 14.dp, end = 4.dp)
                            .graphicsLayer {
                                alpha = contentAlpha
                                translationX = contentSlidePx
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = visualConfig.accentColor,
                            modifier = Modifier.size(20.dp),
                        )

                        Spacer(modifier = Modifier.width(10.dp))

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = "Buscar título, estudio o género…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = visualConfig.inkTertiary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = onSearchQueryChange,
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = visualConfig.inkPrimary,
                                ),
                                cursorBrush = SolidColor(visualConfig.accentColor),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequester)
                                    .testTag("home_search_input"),
                            )
                        }

                        AnimatedVisibility(
                            visible = searchQuery.isNotEmpty(),
                            enter = fadeIn(tween(120)) + scaleIn(initialScale = 0.8f),
                            exit = fadeOut(tween(100)) + scaleOut(targetScale = 0.8f),
                        ) {
                            IconButton(
                                onClick = { onSearchQueryChange("") },
                                modifier = Modifier
                                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                    .testTag("home_search_clear"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Backspace,
                                    contentDescription = "Borrar texto",
                                    tint = visualConfig.inkSecondary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }

                        IconButton(
                            onClick = {
                                focusManager.clearFocus()
                                onClearSearch()
                            },
                            modifier = Modifier
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .testTag("home_search_toggle"),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(visualConfig.accentColor.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Cerrar búsqueda",
                                    tint = visualConfig.accentColor,
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryGlassDock(
    selectedCategory: MediaCategory,
    enabled: Boolean,
    onSelectCategory: (MediaCategory) -> Unit,
    modifier: Modifier = Modifier,
) {
    val visualConfig = LocalLumaVisualConfig.current
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    val chipBounds = remember { mutableStateMapOf<MediaCategory, CategoryChipBounds>() }

    val indicatorLeftPx = remember { Animatable(0f) }
    val indicatorWidthPx = remember { Animatable(0f) }
    var hasInitializedIndicator by remember { mutableStateOf(false) }

    val activeBounds = chipBounds[selectedCategory]
    LaunchedEffect(activeBounds, visualConfig.motionProfile, visualConfig.animationCurve, visualConfig.animationSpeedScale) {
        val bounds = activeBounds ?: return@LaunchedEffect
        if (!hasInitializedIndicator || visualConfig.motionProfile == MotionProfile.INSTANT) {
            indicatorLeftPx.snapTo(bounds.leftPx)
            indicatorWidthPx.snapTo(bounds.widthPx)
            hasInitializedIndicator = true
        } else {
            val spec = LumaTransitions.floatSpec(visualConfig, baseMs = 220, dampingRatio = 0.72f, stiffness = 420f)
            coroutineScope {
                launch { indicatorLeftPx.animateTo(bounds.leftPx, spec) }
                launch { indicatorWidthPx.animateTo(bounds.widthPx, spec) }
            }
        }
    }

    LaunchedEffect(selectedCategory, activeBounds) {
        val bounds = activeBounds ?: return@LaunchedEffect
        val viewportWidth = scrollState.viewportSize
        if (viewportWidth > 0) {
            val targetScroll = (bounds.leftPx + bounds.widthPx / 2f - viewportWidth / 2f)
                .toInt()
                .coerceIn(0, scrollState.maxValue)
            scrollState.animateScrollTo(targetScroll)
        }
    }

    FrostedGlassSurface(
        modifier = modifier.height(48.dp),
        shape = RoundedCornerShape(24.dp),
        containerAlpha = if (visualConfig.isLight) 0.78f else 0.64f,
    ) {
        Box(
            modifier = Modifier
                .horizontalScroll(scrollState)
                .padding(4.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            // Sliding luminous glass active capsule
            if (hasInitializedIndicator && indicatorWidthPx.value > 0f) {
                val offsetDp = with(density) { indicatorLeftPx.value.toDp() }
                val widthDp = with(density) { indicatorWidthPx.value.toDp() }
                val accent = visualConfig.accentColor
                val gradientBottom = lerp(accent, Color.Black, if (visualConfig.isLight) 0.10f else 0.22f)

                Box(
                    modifier = Modifier
                        .offset(x = offsetDp)
                        .width(widthDp)
                        .height(40.dp)
                        .drawBehind {
                            drawRoundRect(
                                color = accent.copy(alpha = if (visualConfig.isLight) 0.18f else 0.28f),
                                topLeft = Offset(0f, 3.dp.toPx()),
                                size = size,
                                cornerRadius = CornerRadius(20.dp.toPx(), 20.dp.toPx()),
                            )
                        }
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(accent, gradientBottom),
                            ),
                        ),
                ) {
                    // Subtle top specular highlight rim
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0.0f to Color.White.copy(alpha = if (visualConfig.isLight) 0.28f else 0.24f),
                                    0.45f to Color.Transparent,
                                ),
                            ),
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                MediaCategory.entries.forEach { category ->
                    val selected = category == selectedCategory
                    CategoryDockChip(
                        label = category.label,
                        selected = selected,
                        enabled = enabled,
                        testTag = "home_filter_${category.name.lowercase()}",
                        onClick = { onSelectCategory(category) },
                        modifier = Modifier.onGloballyPositioned { coords ->
                            val left = coords.positionInParent().x
                            val width = coords.size.width.toFloat()
                            val prev = chipBounds[category]
                            if (prev == null || prev.leftPx != left || prev.widthPx != width) {
                                chipBounds[category] = CategoryChipBounds(left, width)
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryDockChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val visualConfig = LocalLumaVisualConfig.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val pressScale by animateFloatAsState(
        targetValue = when {
            pressed -> 0.93f
            selected -> 1.02f
            else -> 1f
        },
        animationSpec = LumaTransitions.floatSpec(visualConfig, baseMs = 160, dampingRatio = 0.72f),
        label = "category_chip_scale",
    )

    val textColor by animateColorAsState(
        targetValue = if (selected) visualConfig.onAccentColor else visualConfig.inkSecondary,
        animationSpec = LumaTransitions.colorSpec(visualConfig, baseMs = 160),
        label = "category_chip_text_color",
    )

    Box(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .padding(horizontal = 13.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            ),
            color = textColor,
            maxLines = 1,
            softWrap = false,
        )
    }
}
