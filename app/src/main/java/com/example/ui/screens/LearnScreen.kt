package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AcademyCatalog
import com.example.model.LearnLesson
import com.example.ui.TradingUiState
import com.example.ui.theme.BearRed
import com.example.ui.theme.BearRedBgLight
import com.example.ui.theme.BullGreen
import com.example.ui.theme.BullGreenBgLight
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldBright

@Composable
fun LearnScreen(
    state: TradingUiState,
    onMarkLessonCompleted: (lessonId: String, xpReward: Int) -> Unit,
    onClaimQuizReward: (questionId: String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expandedLessonId by remember { mutableStateOf<String?>(AcademyCatalog.lessons.first().id) }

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
                AcademyHeroBanner(
                    rankTitle = state.traderRank.title,
                    xp = state.xp,
                    completedLessons = state.completedLessonIds.size,
                    totalLessons = AcademyCatalog.lessons.size
                )
            }

            item {
                InteractiveQuizCard(
                    claimedQuizIds = state.claimedQuizIds,
                    onClaimReward = onClaimQuizReward
                )
            }

            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.School,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Basic Trader Curriculum",
                        style = MaterialTheme.typography.titleLarge
                    )
                }
            }

            items(AcademyCatalog.lessons, key = { it.id }) { lesson ->
                val isCompleted = state.completedLessonIds.contains(lesson.id)
                val isExpanded = expandedLessonId == lesson.id
                LessonCard(
                    lesson = lesson,
                    isCompleted = isCompleted,
                    isExpanded = isExpanded,
                    onToggleExpand = {
                        expandedLessonId = if (isExpanded) null else lesson.id
                    },
                    onMarkCompleted = { onMarkLessonCompleted(lesson.id, lesson.xpReward) }
                )
            }
        }
    }
}

@Composable
private fun AcademyHeroBanner(
    rankTitle: String,
    xp: Int,
    completedLessons: Int,
    totalLessons: Int
) {
    val progress = if (totalLessons > 0) completedLessons.toFloat() / totalLessons.toFloat() else 0f

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0B2E2B)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.img_academy_banner),
                contentDescription = "Trading academy hero banner",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(164.dp)
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.25f),
                                Color(0xFF071E1C).copy(alpha = 0.92f)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(16.dp)
            ) {
                Surface(
                    color = GoldBright.copy(alpha = 0.22f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "TRADER ACADEMY • $rankTitle",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = GoldBright,
                            fontWeight = FontWeight.Bold
                        ),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Master Charts, Risk & Indian Equities",
                    style = MaterialTheme.typography.titleLarge.copy(color = Color.White)
                )
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    color = GoldBright,
                    trackColor = Color.White.copy(alpha = 0.24f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "$completedLessons of $totalLessons lessons completed • $xp Total XP",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFFD1FAE5)
                )
            }
        }
    }
}

@Composable
private fun InteractiveQuizCard(
    claimedQuizIds: Set<String>,
    onClaimReward: (String) -> Unit
) {
    val questions = AcademyCatalog.quizQuestions
    var currentIndex by remember { mutableIntStateOf(0) }
    var selectedOption by remember(currentIndex) { mutableStateOf<Int?>(null) }

    val q = questions[currentIndex]
    val alreadyClaimed = claimedQuizIds.contains(q.id)

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("academy_quiz_card")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Quiz,
                        contentDescription = null,
                        tint = GoldAccent
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Trader Quiz (${currentIndex + 1}/${questions.size})",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }
                Surface(
                    color = if (alreadyClaimed) BullGreenBgLight else GoldAccent.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = if (alreadyClaimed) "Claimed" else "+$${q.cashRewardUsd.toInt()} Bonus",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (alreadyClaimed) BullGreen else GoldAccent,
                            fontWeight = FontWeight.Bold
                        ),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = q.question,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
            )
            Spacer(modifier = Modifier.height(10.dp))

            q.options.forEachIndexed { idx, option ->
                val isSelected = selectedOption == idx
                val isCorrect = idx == q.correctIndex
                val answered = selectedOption != null

                val bg = when {
                    !answered -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    isCorrect -> BullGreenBgLight
                    isSelected -> BearRedBgLight
                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                }
                val textColor = when {
                    !answered -> MaterialTheme.colorScheme.onSurface
                    isCorrect -> Color(0xFF14532D)
                    isSelected -> Color(0xFF7F1D1D)
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }

                Surface(
                    color = bg,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = !answered) {
                            selectedOption = idx
                            if (idx == q.correctIndex) {
                                onClaimReward(q.id)
                            }
                        }
                        .testTag("quiz_option_$idx")
                ) {
                    Text(
                        text = option,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = textColor,
                            fontWeight = if (isSelected || (answered && isCorrect)) FontWeight.Bold else FontWeight.Normal
                        ),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                    )
                }
            }

            if (selectedOption != null) {
                Spacer(modifier = Modifier.height(8.dp))
                val wasRight = selectedOption == q.correctIndex
                Text(
                    text = if (wasRight) "Nice call! ${q.explanation}" else "Tip: ${q.explanation}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (wasRight) BullGreen else BearRed
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                OutlinedButton(
                    onClick = {
                        currentIndex = if (currentIndex == 0) questions.lastIndex else currentIndex - 1
                    },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Previous")
                }
                Button(
                    onClick = {
                        currentIndex = (currentIndex + 1) % questions.size
                    },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("quiz_next_button")
                ) {
                    Text("Next Question")
                }
            }
        }
    }
}

@Composable
private fun LessonCard(
    lesson: LearnLesson,
    isCompleted: Boolean,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onMarkCompleted: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("lesson_card_${lesson.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleExpand() },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "${lesson.category} • ${lesson.readTime}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                        if (isCompleted) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = "Completed",
                                tint = BullGreen,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = lesson.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }

                Icon(
                    imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (isExpanded) "Collapse lesson" else "Expand lesson"
                )
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    Text(
                        text = lesson.summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    lesson.keyPoints.forEach { point ->
                        Text(
                            text = "• $point",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        color = GoldAccent.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lightbulb,
                                contentDescription = null,
                                tint = GoldAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Pro Tip: ${lesson.proTip}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    if (!isCompleted) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = onMarkCompleted,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldPrimary,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("complete_lesson_${lesson.id}")
                        ) {
                            Text("Mark Learned (+${lesson.xpReward} XP)")
                        }
                    }
                }
            }
        }
    }
}
