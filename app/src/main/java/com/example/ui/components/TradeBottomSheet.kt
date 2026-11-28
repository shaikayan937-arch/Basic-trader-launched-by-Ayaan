package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.model.HoldingUi
import com.example.model.StockQuote
import com.example.ui.theme.BearRed
import com.example.ui.theme.BullGreen
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TradeBottomSheet(
    stock: StockQuote,
    holding: HoldingUi?,
    cashBalanceUsd: Double,
    isMarketOpenNow: Boolean,
    onDismiss: () -> Unit,
    onBuy: (marginUsd: Double, leverage: Int, stopLossPct: Double?, takeProfitPct: Double?) -> Unit,
    onSell: (dollarAmountUsd: Double, sellAll: Boolean) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var amountText by remember(stock.symbol) { mutableStateOf("250") }
    var selectedLeverage by remember(stock.symbol) { mutableIntStateOf(1) }
    var stopLossPct by remember(stock.symbol) { mutableStateOf<Double?>(5.0) }
    var takeProfitPct by remember(stock.symbol) { mutableStateOf<Double?>(15.0) }
    var showCandles by remember(stock.symbol) { mutableStateOf(true) }

    val parsedAmount = amountText.toDoubleOrNull() ?: 0.0
    val notionalPreview = parsedAmount * selectedLeverage
    val estimatedShares = if (stock.priceUsd > 0.0) notionalPreview / stock.priceUsd else 0.0
    val previewLiqPrice = if (selectedLeverage > 1) {
        stock.priceUsd * (1.0 - (0.85 / selectedLeverage))
    } else null

    val isPositive = stock.changePercent >= 0.0
    val changeColor = if (isPositive) BullGreen else BearRed

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stock.symbol,
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = stock.sector,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Text(
                        text = stock.name,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "$${String.format("%.2f", stock.priceUsd)}",
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Text(
                        text = "₹${String.format("%,.0f", stock.priceInr)} • ${if (isPositive) "+" else ""}${String.format("%.2f", stock.changePercent)}%",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            color = changeColor,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Fundamentals & Chart Mode Switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "P/E ${stock.peRatio} • Beta ${stock.betaRisk} • ${stock.marketCapLabel}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = showCandles,
                        onClick = { showCandles = true },
                        label = { Text("Candles") },
                        leadingIcon = {
                            Icon(Icons.Default.CandlestickChart, contentDescription = "Candlestick view")
                        },
                        modifier = Modifier.testTag("chart_candles_chip")
                    )
                    FilterChip(
                        selected = !showCandles,
                        onClick = { showCandles = false },
                        label = { Text("Line") },
                        leadingIcon = {
                            Icon(Icons.Default.ShowChart, contentDescription = "Line view")
                        },
                        modifier = Modifier.testTag("chart_line_chip")
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Interactive Canvas Chart
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                    .padding(10.dp)
            ) {
                InteractiveStockChart(
                    candles = stock.candles,
                    showCandlesticks = showCandles,
                    entryPriceUsd = holding?.avgCostUsd,
                    liquidationPriceUsd = holding?.liquidationPriceUsd ?: previewLiqPrice,
                    modifier = Modifier.matchParentSize()
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Day Low: $${String.format("%.2f", stock.dayLowUsd)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Day High: $${String.format("%.2f", stock.dayHighUsd)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Owned Position Banner
            if (holding != null) {
                Spacer(modifier = Modifier.height(10.dp))
                val pnlPos = holding.unrealizedPnlUsd >= 0
                val pnlColor = if (pnlPos) BullGreen else BearRed
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Owned: ${String.format("%.2f", holding.shares)} sh (${holding.leverage}x)",
                                style = MaterialTheme.typography.labelLarge
                            )
                            Text(
                                text = "${if (pnlPos) "+" else "-"}$${String.format("%.2f", abs(holding.unrealizedPnlUsd))} (${String.format("%.1f", holding.returnOnMarginPct)}%)",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = pnlColor
                                )
                            )
                        }
                        if (holding.liquidationPriceUsd != null) {
                            Text(
                                text = "Avg $${String.format("%.2f", holding.avgCostUsd)} • Margin $${String.format("%.2f", holding.marginUsedUsd)} • Liq $${String.format("%.2f", holding.liquidationPriceUsd)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = BearRed
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Cash & Leverage Selector (Higher Risk Feature)
            Text(
                text = "Available Cash: $${String.format("%,.2f", cashBalanceUsd)}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Leverage / Risk Multiplier",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(1 to "1x Safe", 2 to "2x Risky", 5 to "5x High Risk").forEach { (lev, label) ->
                    val selected = selectedLeverage == lev
                    val bg = when {
                        selected && lev == 5 -> BearRed.copy(alpha = 0.14f)
                        selected && lev == 2 -> GoldAccent.copy(alpha = 0.16f)
                        selected -> MaterialTheme.colorScheme.primaryContainer
                        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    }
                    val borderCol = when {
                        selected && lev == 5 -> BearRed
                        selected && lev == 2 -> GoldAccent
                        selected -> MaterialTheme.colorScheme.primary
                        else -> Color.Transparent
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(bg)
                            .border(1.5.dp, borderCol, RoundedCornerShape(10.dp))
                            .clickable { selectedLeverage = lev }
                            .padding(vertical = 10.dp)
                            .testTag("leverage_${lev}x"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (lev >= 2) {
                                Icon(
                                    imageVector = Icons.Default.Bolt,
                                    contentDescription = null,
                                    tint = if (lev == 5) BearRed else GoldAccent,
                                    modifier = Modifier.height(14.dp)
                                )
                            }
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
            }

            if (previewLiqPrice != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = "Margin warning",
                        tint = BearRed,
                        modifier = Modifier.height(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${selectedLeverage}x Margin buys $${String.format("%,.0f", notionalPreview)} exposure • Auto-liquidates at $${String.format("%.2f", previewLiqPrice)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = BearRed
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Amount Input & Presets
            OutlinedTextField(
                value = amountText,
                onValueChange = { input ->
                    if (input.isEmpty() || input.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                        amountText = input
                    }
                },
                label = { Text("Margin / Cash Amount (Fake USD)") },
                prefix = { Text("$ ") },
                supportingText = {
                    Text(
                        text = "Est. ${String.format("%.2f", estimatedShares)} shares ($${String.format("%,.2f", notionalPreview)} position)",
                        fontFamily = JetBrainsMonoFontFamily
                    )
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("trade_amount_input")
            )

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(100, 250, 500, 1000, 2500).forEach { preset ->
                    FilterChip(
                        selected = parsedAmount.toInt() == preset,
                        onClick = { amountText = preset.toString() },
                        label = { Text("$$preset") },
                        modifier = Modifier.testTag("preset_$preset")
                    )
                }
                FilterChip(
                    selected = false,
                    onClick = {
                        val half = (cashBalanceUsd * 0.5).coerceAtLeast(0.0)
                        amountText = String.format("%.2f", half)
                    },
                    label = { Text("50%") },
                    modifier = Modifier.testTag("preset_half")
                )
                FilterChip(
                    selected = false,
                    onClick = {
                        amountText = String.format("%.2f", cashBalanceUsd.coerceAtLeast(0.0))
                    },
                    label = { Text("MAX") },
                    modifier = Modifier.testTag("preset_max")
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Stop-Loss & Take-Profit Guardrails
            Text(
                text = "Auto Stop-Loss & Take-Profit (Optional)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = stopLossPct == 5.0,
                    onClick = { stopLossPct = if (stopLossPct == 5.0) null else 5.0 },
                    label = { Text("SL -5%") },
                    modifier = Modifier.testTag("sl_5_chip")
                )
                FilterChip(
                    selected = stopLossPct == 10.0,
                    onClick = { stopLossPct = if (stopLossPct == 10.0) null else 10.0 },
                    label = { Text("SL -10%") },
                    modifier = Modifier.testTag("sl_10_chip")
                )
                FilterChip(
                    selected = takeProfitPct == 15.0,
                    onClick = { takeProfitPct = if (takeProfitPct == 15.0) null else 15.0 },
                    label = { Text("TP +15%") },
                    modifier = Modifier.testTag("tp_15_chip")
                )
                FilterChip(
                    selected = takeProfitPct == 30.0,
                    onClick = { takeProfitPct = if (takeProfitPct == 30.0) null else 30.0 },
                    label = { Text("TP +30%") },
                    modifier = Modifier.testTag("tp_30_chip")
                )
            }

            if (!isMarketOpenNow) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Market Closed (Regular: 9:30 AM – 9:30 PM). Turn ON 24/7 Open Market in the header to trade anytime.",
                    style = MaterialTheme.typography.labelMedium,
                    color = BearRed
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Buy & Sell Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = {
                        onBuy(parsedAmount, selectedLeverage, stopLossPct, takeProfitPct)
                        onDismiss()
                    },
                    enabled = parsedAmount > 0.0 && parsedAmount <= cashBalanceUsd + 0.01 && isMarketOpenNow,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BullGreen,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("buy_confirm_button")
                ) {
                    Text(
                        text = "BUY ${selectedLeverage}x",
                        fontWeight = FontWeight.Bold
                    )
                }

                Button(
                    onClick = {
                        onSell(parsedAmount, false)
                        onDismiss()
                    },
                    enabled = holding != null && parsedAmount > 0.0 && isMarketOpenNow,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BearRed,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("sell_confirm_button")
                ) {
                    Text("SELL", fontWeight = FontWeight.Bold)
                }
            }

            if (holding != null) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        onSell(0.0, true)
                        onDismiss()
                    },
                    enabled = isMarketOpenNow,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("sell_all_button")
                ) {
                    Text(
                        text = "Close Full Position ($${String.format("%,.2f", holding.positionValueUsd)})",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
