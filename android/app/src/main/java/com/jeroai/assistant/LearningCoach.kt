package com.jeroai.assistant

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private data class Lesson(val title: String, val keywords: List<String>, val explanation: String)

private val tradingLessons = listOf(
    Lesson(
        "Market structure",
        listOf("structure", "swing", "higher high", "lower low", "trend"),
        "Market structure describes how price swings develop. A sequence of higher highs and higher lows is commonly used to describe an uptrend; lower highs and lower lows describe a downtrend. One swing alone does not prove a trend change. Study several swings and the timeframe."
    ),
    Lesson(
        "Support and resistance",
        listOf("support", "resistance", "zone", "level"),
        "Support and resistance are areas where price has previously reacted. Treat them as zones, not exact guaranteed turning points. A level can fail, and a breakout can later be retested. Mark observations first and test the idea on historical charts."
    ),
    Lesson(
        "Indicators",
        listOf("indicator", "rsi", "moving average", "macd", "momentum"),
        "Indicators transform price or volume data into a simplified view. A moving average smooths past prices; RSI measures recent momentum; MACD compares moving averages. Indicators lag because they use past data. Learn what each measures and avoid treating a signal as certainty."
    ),
    Lesson(
        "Risk and reward",
        listOf("risk", "reward", "ratio", "stop", "position size"),
        "Risk/reward compares the distance from an example entry to a stop level with the distance to an example target. It is a planning measurement, not a prediction. Real outcomes also depend on spread, slippage, fees, gaps and execution. Practise with hypothetical values only."
    ),
    Lesson(
        "Trading journal",
        listOf("journal", "review", "mistake", "discipline", "psychology"),
        "A useful journal records the reason for a simulated setup, the conditions observed, what would invalidate the idea, and what happened afterward. Review groups of examples rather than judging a method from one outcome. Include mistakes and rule-following, not just wins."
    ),
    Lesson(
        "Backtesting",
        listOf("backtest", "testing", "strategy", "historical", "sample"),
        "Backtesting applies clearly written rules to historical data. Define entry, exit, costs and timeframe before reviewing results. Avoid changing rules after seeing each outcome. Use separate in-sample and out-of-sample periods and remember that historical performance does not guarantee future results."
    )
)

@androidx.compose.runtime.Composable
fun OfflineLearningCoach() {
    var question by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf("Ask about a trading concept, or choose a lesson below. This offline coach uses a small built-in learning library; it is not a live-market AI analyst.") }
    var selected by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF122033)), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("OFFLINE LEARNING COACH", color = Color(0xFF9BAFC4), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Text("Learn trading concepts without an internet connection.", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = question,
                    onValueChange = { question = it },
                    label = { Text("Ask about a concept") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2
                )
                androidx.compose.material3.Button(
                    onClick = {
                        val q = question.trim().lowercase()
                        val match = tradingLessons.firstOrNull { lesson ->
                            lesson.keywords.any { keyword -> q.contains(keyword) }
                        }
                        answer = when {
                            q.isBlank() -> "Type a concept such as market structure, support, RSI, risk/reward, journaling or backtesting."
                            match != null -> "${match.title}\n\n${match.explanation}"
                            else -> "I don't have a matching lesson for that wording yet. Try one of the topics below. This offline library does not fetch live prices or analyse charts."
                        }
                        selected = match?.title
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("ASK OFFLINE COACH") }
                Text(answer, color = Color.White, fontSize = 13.sp)
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF122033)), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("LEARNING LIBRARY", color = Color(0xFF9BAFC4), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                tradingLessons.forEach { lesson ->
                    FilterChip(
                        selected = selected == lesson.title,
                        onClick = {
                            selected = lesson.title
                            question = lesson.title
                            answer = "${lesson.title}\n\n${lesson.explanation}"
                        },
                        label = { Text(lesson.title) }
                    )
                }
            }
        }
        Text(
            "Educational content only. This tool does not recommend trades or promise profitable results.",
            color = Color(0xFF9BAFC4),
            fontSize = 11.sp
        )
    }
}
