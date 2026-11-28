package com.example.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.HoldingUi
import com.example.model.TradeRecordUi
import com.example.ui.TradingUiState
import com.example.ui.components.SectorAllocationBar
import com.example.ui.components.SectorSlice
import com.example.ui.theme.BearRed
import com.example.ui.theme.BearRedBgLight
import com.example.ui.theme.BullGreen
import com.example.ui.theme.BullGreenBgLight
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldVibrant
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@Composable
fun PortfolioScreen(
    state: TradingUiState,
    onManageHolding: (String) -> Unit,
    onCloseHolding: (String) -> Unit,
    onGoToMarket: () -> Unit,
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
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                PortfolioSummaryCard(state = state)
            }

            if (state.holdings.isNotEmpty()) {
                item {
                    SectorBreakdownCard(holdings = state.holdings)
                }
            }

            item {
                Text(
                    text = "Active Positions (${state.holdings.size})",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            if (state.holdings.isEmpty()) {
                item {
                    EmptyPortfolioCard(onGoToMarket = onGoToMarket)
                }
            } else {
                items(state.holdings, key = { it.symbol }) { holding ->
                    HoldingCard(
                        holding = holding,
                        isMarketOpen = state.isMarketOpenNow,
                        onManage = { onManageHolding(holding.symbol) },
                        onCloseAll = { onCloseHolding(holding.symbol) }
                    )
                }
            }

            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Trade & Risk Ledger (${state.tradeHistory.size})",
                        style = MaterialTheme.typography.titleLarge
                    )
                }
            }

            if (state.tradeHistory.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Text(
                            text = "No trades executed yet. Tap any Indian stock on the Market tab to place your first paper trade!",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(state.tradeHistory, key = { it.id }) { trade ->
                    TradeHistoryRow(trade = trade)
                }
            }
        }
    }
}

@Composable
private fun PortfolioSummaryCard(state: TradingUiState) {
    val pnlPos = state.totalUnrealizedPnlUsd >= 0
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.AccountBalanceWallet,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Portfolio Overview",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                Text(
                    text = "$${String.format("%,.2f", state.totalAccountEquityUsd)}",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    )
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MetricColumn("Free Cash", "$${String.format("%,.2f", state.cashBalanceUsd)}")
                MetricColumn("Margin Locked", "$${String.format("%,.2f", state.totalMarginLockedUsd)}")
                MetricColumn(
                    label = "Open P&L",
                    value = "${if (pnlPos) "+" else "-"}$${String.format("%,.2f", abs(state.totalUnrealizedPnlUsd))}",
                    valueColor = if (pnlPos) BullGreen else BearRed
                )
            }
        }
    }
}

@Composable
private fun MetricColumn(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = JetBrainsMonoFontFamily,
                color = valueColor,
                fontWeight = FontWeight.Bold
            )
        )
    }
}

@Composable
private fun SectorBreakdownCard(holdings: List<HoldingUi>) {
    val palette = listOf(
        EmeraldPrimary,
        GoldAccent,
        EmeraldVibrant,
        BullGreen,
        Color(0xFF3B82F6),
        Color(0xFFA855F7)
    )
    val grouped = holdings
        .groupBy { it.sector }
        .entries
        .mapIndexed { idx, entry ->
            SectorSlice(
                sector = entry.key,
                amountUsd = entry.value.sumOf { it.positionValueUsd },
                color = palette[idx % palette.size]
            )
        }
        .sortedByDescending { it.amountUsd }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.PieChart,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Sector Exposure",
                    style = MaterialTheme.typography.titleMedium
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            SectorAllocationBar(slices = grouped)
        }
    }
}

@Composable
private fun EmptyPortfolioCard(onGoToMarket: () -> Unit) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Default.PieChart,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(44.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Your portfolio is 100% Cash ($10,000)",
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Pick top Indian companies like RELIANCE, TCS, or TATAMOTORS and test 1x–5x trades with Stop-Loss guardrails.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(14.dp))
            Button(
                onClick = onGoToMarket,
                modifier = Modifier.testTag("empty_portfolio_explore_button")
            ) {
                Text("Explore Indian Market")
            }
        }
    }
}

@Composable
private fun HoldingCard(
    holding: HoldingUi,
    isMarketOpen: Boolean,
    onManage: () -> Unit,
    onCloseAll: () -> Unit
) {
    val pnlPos = holding.unrealizedPnlUsd >= 0
    val pnlColor = if (pnlPos) BullGreen else BearRed

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("holding_card_${holding.symbol}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = holding.symbol,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    if (holding.leverage > 1) {
                        Surface(
                            color = BearRedBgLight,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Bolt,
                                    contentDescription = null,
                                    tint = BearRed,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "${holding.leverage}x",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = BearRed,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }
                        }
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${if (pnlPos) "+" else "-"}$${String.format("%,.2f", abs(holding.unrealizedPnlUsd))}",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            color = pnlColor,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Text(
                        text = "${if (pnlPos) "+" else ""}${String.format("%.2f", holding.returnOnMarginPct)}% ROI",
                        style = MaterialTheme.typography.labelSmall.copy(color = pnlColor)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "${String.format("%.2f", holding.shares)} sh • Avg $${String.format("%.2f", holding.avgCostUsd)} -> Now $${String.format("%.2f", holding.currentPriceUsd)}",
                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (holding.stopLossPct != null) {
                    Surface(color = BearRedBgLight, shape = RoundedCornerShape(6.dp)) {
                        Text(
                            text = "SL -${holding.stopLossPct.toInt()}%",
                            style = MaterialTheme.typography.labelSmall.copy(color = BearRed),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                if (holding.takeProfitPct != null) {
                    Surface(color = BullGreenBgLight, shape = RoundedCornerShape(6.dp)) {
                        Text(
                            text = "TP +${holding.takeProfitPct.toInt()}%",
                            style = MaterialTheme.typography.labelSmall.copy(color = BullGreen),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                if (holding.liquidationPriceUsd != null) {
                    Surface(color = GoldAccent.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
                        Text(
                            text = "Liq $${String.format("%.2f", holding.liquidationPriceUsd)}",
                            style = MaterialTheme.typography.labelSmall.copy(color = GoldAccent),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onManage,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("manage_holding_${holding.symbol}")
                ) {
                    Text("Trade / Chart")
                }
                Button(
                    onClick = onCloseAll,
                    enabled = isMarketOpen,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BearRed,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("close_holding_${holding.symbol}")
                ) {
                    Text("Close Position")
                }
            }
        }
    }
}

@Composable
private fun TradeHistoryRow(trade: TradeRecordUi) {
    val timeText = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(trade.timestampMs))
    val badgeColor = when (trade.actionType) {
        "BUY" -> EmeraldPrimary
        "TAKE_PROFIT", "QUIZ_BONUS" -> BullGreen
        "LIQUIDATED", "STOP_LOSS", "SELL" -> BearRed
        else -> MaterialTheme.colorScheme.primary
    }

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = badgeColor.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(5.dp)
                    ) {
                        Text(
                            text = trade.actionType.replace("_", " "),
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = badgeColor,
                                fontWeight = FontWeight.Bold
                            ),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = trade.symbol,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }
                if (trade.note.isNotBlank()) {
                    Text(
                        text = "${trade.note} • $timeText",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "$${String.format("%,.2f", trade.totalUsd)}",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    )
                )
                if (trade.actionType != "BUY") {
                    val pos = trade.pnlUsd >= 0
                    Text(
                        text = "${if (pos) "+" else "-"}$${String.format("%.2f", abs(trade.pnlUsd))}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (pos) BullGreen else BearRed,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }
        }
    }
}
