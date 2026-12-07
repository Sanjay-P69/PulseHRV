package com.pulsehrv.app.mobile

import androidx.compose.animation.*
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex

private data class LuxuryCardStyle(
    val colors: List<Color>,
    val accent: Color
)

private val luxuryCardPalette = listOf(
    LuxuryCardStyle(listOf(Color(0xFF0F3D3E), Color(0xFF081F21)), Color(0xFF2DD4BF)), // 0: Deep Emerald-Teal
    LuxuryCardStyle(listOf(Color(0xFF172554), Color(0xFF0B132B)), Color(0xFF60A5FA)), // 1: Royal Sapphire-Indigo
    LuxuryCardStyle(listOf(Color(0xFF3F2E18), Color(0xFF1F160A)), Color(0xFFFBBF24)), // 2: Warm Smoked Bronze-Gold
    LuxuryCardStyle(listOf(Color(0xFF27303F), Color(0xFF131820)), Color(0xFF94A3B8)), // 3: Brushed Titanium-Slate
    LuxuryCardStyle(listOf(Color(0xFF2E1642), Color(0xFF170A22)), Color(0xFFC084FC))  // 4: Deep Plum-Amethyst
)

/**
 * True CRED-style Vertical Overlapping Wallet Deck with 5-card luxury metallic-matte palette.
 */
@Composable
fun <T> CredCardDeck(
    items: List<T>,
    itemKey: (T) -> Any,
    chipLabel: (T) -> String,
    featuredContent: @Composable (T) -> Unit,
    peekingHeaderContent: @Composable (T) -> Unit,
    expandedContent: @Composable (T) -> Unit = featuredContent,
    viewDetailsLabel: String? = "View details >",
    onViewDetails: ((T) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return

    var selectedIndex by remember(items.size) { mutableIntStateOf(0) }
    val safeIndex = selectedIndex.coerceIn(0, items.lastIndex)
    val featuredItem = items[safeIndex]
    val remainingItems = items.filterIndexed { index, _ -> index != safeIndex }
    val featuredStyle = luxuryCardPalette[safeIndex % luxuryCardPalette.size]

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 1. TOP QUICK-JUMP STRIP ("ALL (N)" + scrollable timestamp chips)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = HealthColors.innerSurface,
                border = BorderStroke(1.dp, HealthColors.cardBorder),
                modifier = Modifier.clickable { selectedIndex = 0 }
            ) {
                Text(
                    text = "ALL (${items.size})",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = HealthColors.titleColor,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                itemsIndexed(items) { idx, item ->
                    val isSelected = idx == safeIndex
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (isSelected) HealthColors.neutral.copy(alpha = 0.22f)
                                else HealthColors.innerSurface
                            )
                            .border(
                                1.dp,
                                if (isSelected) HealthColors.neutral.copy(alpha = 0.7f)
                                else HealthColors.cardBorder,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { selectedIndex = idx }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = chipLabel(item),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.5.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (isSelected) HealthColors.neutral else HealthColors.subtitleColor,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 2. ACTIVE TOP CARD (Tap to advance to next card in time sequence with smooth transition)
        AnimatedContent(
            targetState = safeIndex,
            transitionSpec = {
                (slideInVertically(animationSpec = tween(280)) { it / 5 } +
                    fadeIn(animationSpec = tween(260)) +
                    scaleIn(initialScale = 0.94f, animationSpec = tween(280)))
                    .togetherWith(
                        slideOutVertically(animationSpec = tween(220)) { -it / 6 } +
                            fadeOut(animationSpec = tween(200))
                    )
            },
            label = "activeCardTransition"
        ) { targetIdx ->
            val currentItem = items[targetIdx]
            val currentStyle = luxuryCardPalette[targetIdx % luxuryCardPalette.size]
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .zIndex((items.size + 2).toFloat())
                    .shadow(elevation = 10.dp, shape = RoundedCornerShape(18.dp), clip = false)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Brush.linearGradient(currentStyle.colors))
                    .border(1.dp, currentStyle.accent.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                    .clickable {
                        if (items.size > 1) {
                            selectedIndex = (targetIdx + 1) % items.size
                        } else {
                            onViewDetails?.invoke(currentItem)
                        }
                    }
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    featuredContent(currentItem)

                    if (onViewDetails != null && viewDetailsLabel != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(Color.Black.copy(alpha = 0.28f))
                                    .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(20.dp))
                                    .clickable { onViewDetails(currentItem) }
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = viewDetailsLabel,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = Color.White,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. STEPPED OVERLAPPING DECK BENEATH (peeks 16-20.dp, progressive scaleX)
        if (remainingItems.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy((-18).dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                remainingItems.take(5).forEachIndexed { idx, item ->
                    val originalIdx = items.indexOfFirst { itemKey(it) == itemKey(item) }.coerceAtLeast(idx + 1)
                    val style = luxuryCardPalette[originalIdx % luxuryCardPalette.size]
                    val targetScale = (1f - (idx + 1) * 0.05f).coerceAtLeast(0.80f)
                    val animatedScale by animateFloatAsState(
                        targetValue = targetScale,
                        animationSpec = spring(dampingRatio = 0.82f, stiffness = 360f),
                        label = "deckScale"
                    )
                    val zOrder = (remainingItems.size - idx).toFloat()

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .zIndex(zOrder)
                            .graphicsLayer { scaleX = animatedScale }
                            .shadow(elevation = (6 - idx).coerceAtLeast(1).dp, shape = RoundedCornerShape(18.dp), clip = false)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Brush.linearGradient(style.colors))
                            .border(1.dp, style.accent.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                            .clickable { selectedIndex = originalIdx }
                    ) {
                        peekingHeaderContent(item)
                    }
                }
            }
        }
    }
}
