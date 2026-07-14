package com.topistudios.englishcompanion

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun ProfileScreen(uiState: AppUiState, onClearHistory: () -> Unit) {
    val totalSessions = uiState.pastSessions.size + if (uiState.messages.any { it.isUser }) 1 else 0
    val totalMessages = uiState.pastSessions.sumOf { it.messageCount } + uiState.messages.size

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Text("Profile", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 20.sp)
        Spacer(Modifier.height(16.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF1E2440)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Person, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(28.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text("English Learner", color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Currently practicing: ", color = TextSecondary, fontSize = 12.sp)
                    Icon(
                        uiState.currentMode.icon,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(uiState.currentMode.label, color = TextSecondary, fontSize = 12.sp)
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard(title = "Streak", value = "${uiState.sessionScore}", modifier = Modifier.weight(1f))
            StatCard(title = "Sessions", value = "$totalSessions", modifier = Modifier.weight(1f))
            StatCard(title = "Messages", value = "$totalMessages", modifier = Modifier.weight(1f))
        }

        Spacer(Modifier.height(24.dp))

        Text(
            "Saved tips",
            color = TextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.height(4.dp))
        Text("${uiState.savedTips.size} tips collected", color = TextPrimary, fontSize = 14.sp)

        Spacer(Modifier.weight(1f))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF2A1A1A))
                .clickable(onClick = onClearHistory)
                .padding(14.dp),
            horizontalArrangement = Arrangement.Center
        ) {
            Text("Clear history and tips", color = Color(0xFFEF4444), fontWeight = FontWeight.Medium, fontSize = 14.sp)
        }
    }
}

@Composable
private fun StatCard(title: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(CardDark)
            .padding(vertical = 14.dp, horizontal = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Spacer(Modifier.height(4.dp))
        Text(title, color = TextSecondary, fontSize = 11.sp)
    }
}
