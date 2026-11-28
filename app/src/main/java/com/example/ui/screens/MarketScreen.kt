package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.MarketIndex
import com.example.model.RiskMode
import com.example.model.SortMode
import com.example.model.StockQuote
import com.example.ui.TradingUiState
import com.example.ui.components.MiniSparklineChart
import com.example.ui.theme.BearRed
import com.example.ui.theme.BearRedBgDark
import com.example.ui.theme.BearRedBgLight
import com.example.ui.theme.BullGreen
import com.example.ui.theme.BullGreenBgDark
import com.example.ui.theme.BullGreenBgLight
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldBright
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlin.math.abs

private val SECTORS = listOf("All", "Banking", "IT", "Auto", "Energy", "Pharma", "FMCG", "Telecom")

@Composable
fun MarketScreen(
    state: TradingUiState,
    onSearchChanged: (String) -> Unit,
    onSectorSelected: (String) -> Unit,
    onSortSelected: (SortMode) -> Unit,
    onToggle24x7: (Boolean) -> Unit,
    onToggleHighRisk: (Boolean) -> Unit,
    onRefreshLive: () -> Unit,
    onStockClick: (StockQuote) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Market Schedule & Risk Strip
            item {
                MarketStatusAndRiskStrip(
                    isMarketOpenNow = state.isMarketOpenNow,
                    is24x7Enabled = state.is24x7MarketOpen,
                    isScheduledOpen = state.isScheduledMarketOpen,
                    riskMode = state.riskMode,
                    liveDataStatus = state.liveDataStatus,
                    isFetchingLive = state.isFetchingLive,
                    onToggle24x7 = onToggle24x7,
                    onToggleHighRisk = onToggleHighRisk,
                    onRefreshLive = onRefreshLive
                )
            }

            // Hero Account Equity Card
            item {
                HeroAccountCard(state = state)
            }

            // Live Breaking News Catalyst Ticker
            if (state.latestNews != null) {
                item {
                    NewsCatalystStrip(
                        headline = state.latestNews.headline,
                        sector = state.latestNews.sectorImpact,
                        impactPct = state.latestNews.impactPercent
                    )
                }
            }

            // NIFTY 50 & SENSEX Indices Row
            if (state.indices.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        state.indices.forEach { index ->
                            IndexMiniCard(
                                index = index,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Search & Filters
            item {
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = onSearchChanged,
                        placeholder = { Text("Search Indian stocks (Reliance, TCS, SBI...)") },
                        leadingIcon = {
                            Icon(Icons.Default.Search, contentDescription = "Search stocks")
                        },
                        trailingIcon = {
                            if (state.searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchChanged("") }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("stock_search_input")
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Sector Chips
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SECTORS.forEach { sector ->
                            FilterChip(
                                selected = state.selectedSector == sector,
                                onClick = { onSectorSelected(sector) },
                                label = { Text(sector) },
                                modifier = Modifier.testTag("sector_chip_${sector.lowercase()}")
                            )
                        }
                    }

                    // Sort Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Sort:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        SortMode.entries.forEach { mode ->
                            FilterChip(
                                selected = state.sortMode == mode,
                                onClick = { onSortSelected(mode) },
                                label = { Text(mode.label) },
                                modifier = Modifier.testTag("sort_chip_${mode.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            // Stock List
            if (state.filteredStocks.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No Indian stocks match \"${state.searchQuery}\"",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(state.filteredStocks, key = { it.symbol }) { stock ->
                    val ownedHolding = state.holdings.firstOrNull { it.symbol == stock.symbol }
                    StockMarketRowCard(
                        stock = stock,
                        ownedShares = ownedHolding?.shares,
                        ownedLeverage = ownedHolding?.leverage,
                        onClick = { onStockClick(stock) },
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MarketStatusAndRiskStrip(
    isMarketOpenNow: Boolean,
    is24x7Enabled: Boolean,
    isScheduledOpen: Boolean,
    riskMode: RiskMode,
    liveDataStatus: String,
    isFetchingLive: Boolean,
    onToggle24x7: (Boolean) -> Unit,
    onToggleHighRisk: (Boolean) -> Unit,
    onRefreshLive: () -> Unit
) {
    Surface(
        color = if (isMarketOpenNow) BullGreenBgLight else BearRedBgLight,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(if (isMarketOpenNow) BullGreen else BearRed)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = when {
                                is24x7Enabled -> "24/7 OPEN MARKET • Hours: 9:30 AM – 9:30 PM"
                                isScheduledOpen -> "REGULAR SESSION OPEN (9:30 AM – 9:30 PM)"
                                else -> "CLOSED • Regular: 9:30 AM – 9:30 PM"
                            },
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (isMarketOpenNow) Color(0xFF14532D) else Color(0xFF7F1D1D),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = liveDataStatus,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF1F2937),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                IconButton(
                    onClick = onRefreshLive,
                    enabled = !isFetchingLive,
                    modifier = Modifier.testTag("refresh_live_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Refresh live market data",
                        tint = Color(0xFF0F766E)
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Interactive 24/7 & High Risk Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Schedule,
                        contentDescription = null,
                        tint = Color(0xFF0F1F1D),
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "24/7 Open",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = Color(0xFF0F1F1D)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Switch(
                        checked = is24x7Enabled,
                        onCheckedChange = onToggle24x7,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = EmeraldPrimary
                        ),
                        modifier = Modifier.testTag("switch_24x7_market")
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Bolt,
                        contentDescription = null,
                        tint = if (riskMode == RiskMode.HIGH_RISK) BearRed else Color(0xFF0F1F1D),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = "High Risk 2.5x",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = if (riskMode == RiskMode.HIGH_RISK) BearRed else Color(0xFF0F1F1D)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Switch(
                        checked = riskMode == RiskMode.HIGH_RISK,
                        onCheckedChange = onToggleHighRisk,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = BearRed
                        ),
                        modifier = Modifier.testTag("switch_high_risk")
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroAccountCard(state: TradingUiState) {
    val pnlPos = state.totalPnlFromStartUsd >= 0.0
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF072622), EmeraldDeep, EmeraldPrimary)
                )
            )
            .padding(18.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "PAPER EQUITY (FAKE USD)",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = Color(0xFF99F6E4),
                        letterSpacing = 1.sp
                    )
                )
                Surface(
                    color = GoldBright.copy(alpha = 0.18f),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Text(
                        text = "${state.traderRank.title} • ${state.xp} XP",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = GoldBright,
                            fontWeight = FontWeight.Bold
                        ),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$${String.format("%,.2f", state.totalAccountEquityUsd)}",
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                )

                Surface(
                    color = if (pnlPos) BullGreen else BearRed,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (pnlPos) Icons.Default.TrendingUp else Icons.Default.TrendingDown,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "${if (pnlPos) "+" else "-"}$${String.format("%,.2f", abs(state.totalPnlFromStartUsd))}",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Free Cash: $${String.format("%,.2f", state.cashBalanceUsd)}",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        color = Color(0xFFD1FAE5)
                    )
                )
                Text(
                    text = "Positions: $${String.format("%,.2f", state.totalHoldingsMarketValueUsd)}",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        color = Color(0xFFD1FAE5)
                    )
                )
            }
        }
    }
}

@Composable
private fun NewsCatalystStrip(
    headline: String,
    sector: String,
    impactPct: Double
) {
    val isBull = impactPct >= 0.0
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Newspaper,
                contentDescription = "Market news",
                tint = GoldAccent,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            AnimatedContent(targetState = headline, label = "news_ticker") { text ->
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                color = if (isBull) BullGreenBgLight else BearRedBgLight,
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = sector,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = if (isBull) BullGreen else BearRed,
                        fontWeight = FontWeight.Bold
                    ),
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                )
            }
        }
    }
}

@Composable
private fun IndexMiniCard(
    index: MarketIndex,
    modifier: Modifier = Modifier
) {
    val pos = index.changePercent >= 0.0
    val color = if (pos) BullGreen else BearRed
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = index.name,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                )
                Text(
                    text = if (index.isLive) "LIVE" else "SIM",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (index.isLive) BullGreen else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = String.format("%,.1f", index.value),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    )
                )
                Text(
                    text = "${if (pos) "+" else ""}${String.format("%.2f", index.changePercent)}%",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        color = color,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }
    }
}

@Composable
private fun StockMarketRowCard(
    stock: StockQuote,
    ownedShares: Double?,
    ownedLeverage: Int?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isPos = stock.changePercent >= 0.0
    val changeColor = if (isPos) BullGreen else BearRed
    val pillBg = if (isPos) BullGreenBgLight else BearRedBgLight

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("stock_card_${stock.symbol}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left Ticker Badge
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stock.symbol.take(3),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Name & Sector & Beta
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stock.symbol,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1
                    )
                    if (ownedShares != null) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            color = GoldAccent.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(5.dp)
                        ) {
                            Text(
                                text = "${ownedLeverage ?: 1}x",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = GoldAccent,
                                    fontWeight = FontWeight.Bold
                                ),
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                Text(
                    text = stock.name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${stock.sector} • ₹${String.format("%,.0f", stock.priceInr)} • β ${stock.betaRisk}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Mini Sparkline
            MiniSparklineChart(
                prices = stock.priceHistory,
                isPositive = isPos,
                modifier = Modifier
                    .width(56.dp)
                    .height(32.dp)
            )

            Spacer(modifier = Modifier.width(10.dp))

            // Price & Change Pill
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "$${String.format("%.2f", stock.priceUsd)}",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    )
                )
                Spacer(modifier = Modifier.height(3.dp))
                Surface(
                    color = pillBg,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = "${if (isPos) "+" else ""}${String.format("%.2f", stock.changePercent)}%",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = changeColor,
                            fontWeight = FontWeight.Bold
                        ),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}
