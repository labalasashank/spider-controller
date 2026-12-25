package com.spidercontroller.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spidercontroller.app.model.ConnectionPhase
import com.spidercontroller.app.model.ConnectionUiState
import com.spidercontroller.app.ui.components.SpiderEmblem
import com.spidercontroller.app.ui.theme.SpiderColors

@Composable
fun ConnectionScreen(
    connection: ConnectionUiState,
    onHostChange: (String) -> Unit,
    onPortChange: (String) -> Unit,
    onPinChange: (String) -> Unit,
    onConnectClick: () -> Unit,
    onOpenLayoutPreview: () -> Unit
) {
    val isBusy = connection.phase == ConnectionPhase.CONNECTING || connection.phase == ConnectionPhase.PAIRING
    val statusColor = when (connection.phase) {
        ConnectionPhase.CONNECTED -> SpiderColors.StatusConnected
        ConnectionPhase.CONNECTING, ConnectionPhase.PAIRING -> SpiderColors.StatusConnecting
        ConnectionPhase.ERROR -> SpiderColors.StatusError
        ConnectionPhase.DISCONNECTED -> SpiderColors.AccentBlue
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF191321), SpiderColors.Background),
                    radius = 1200f
                )
            )
            .padding(horizontal = 24.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(SpiderColors.SurfaceCard.copy(alpha = 0.94f))
                .border(1.dp, SpiderColors.BorderSubtle, RoundedCornerShape(20.dp))
                .padding(horizontal = 28.dp, vertical = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(28.dp)
        ) {
            // Brand / Status Column
            Column(
                modifier = Modifier.weight(0.95f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                SpiderEmblem(modifier = Modifier.size(84.dp))
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "SPIDER CONTROLLER",
                    color = SpiderColors.TextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.5.sp
                )
                Text(
                    text = "WIRELESS PC GAMEPAD",
                    color = SpiderColors.AccentRed,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp
                )
                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(statusColor.copy(alpha = 0.14f))
                        .border(1.dp, statusColor.copy(alpha = 0.55f), RoundedCornerShape(50))
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(statusColor)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = connection.phase.name,
                        color = statusColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = connection.statusMessage,
                    color = SpiderColors.TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 2
                )
            }

            // Form Column
            Column(
                modifier = Modifier.weight(1.15f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val fieldColors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = SpiderColors.AccentBlue,
                    unfocusedBorderColor = SpiderColors.BorderSubtle,
                    focusedTextColor = SpiderColors.TextPrimary,
                    unfocusedTextColor = SpiderColors.TextPrimary,
                    focusedLabelColor = SpiderColors.AccentBlue,
                    unfocusedLabelColor = SpiderColors.TextSecondary,
                    cursorColor = SpiderColors.AccentRed,
                    focusedContainerColor = SpiderColors.BackgroundElevated,
                    unfocusedContainerColor = SpiderColors.BackgroundElevated
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = connection.host,
                        onValueChange = onHostChange,
                        label = { Text("PC Local IP", fontSize = 11.sp) },
                        placeholder = { Text("192.168.1.100") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.weight(1.6f)
                    )
                    OutlinedTextField(
                        value = connection.port,
                        onValueChange = onPortChange,
                        label = { Text("Port", fontSize = 11.sp) },
                        placeholder = { Text("8765") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = fieldColors,
                        modifier = Modifier.weight(0.8f)
                    )
                }

                OutlinedTextField(
                    value = connection.pin,
                    onValueChange = onPinChange,
                    label = { Text("Pairing PIN (shown on PC Receiver)", fontSize = 11.sp) },
                    placeholder = { Text("6-digit PIN") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(2.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onConnectClick,
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SpiderColors.AccentRed,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1.3f)
                            .height(48.dp)
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("PAIRING...", fontWeight = FontWeight.Bold)
                        } else {
                            Text(
                                text = if (connection.phase == ConnectionPhase.CONNECTED) "RECONNECT" else "CONNECT",
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onOpenLayoutPreview,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(0.9f)
                            .height(48.dp)
                    ) {
                        Text(
                            text = "CONTROLLER",
                            color = SpiderColors.TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Text(
                    text = "Local Wi-Fi or mobile hotspot only • Zero internet required after install",
                    color = SpiderColors.TextMuted,
                    fontSize = 10.sp
                )
            }
        }
    }
}
