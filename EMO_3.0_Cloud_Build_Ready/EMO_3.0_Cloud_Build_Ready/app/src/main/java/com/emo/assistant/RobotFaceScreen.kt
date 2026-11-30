package com.emo.assistant

import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Cyan = Color(0xFF45E8FF)
private val Muted = Color(0xFF8BA6B0)

@Composable
fun RobotFaceScreen(
    viewModel: RobotViewModel,
    onRequestMic: () -> Unit,
    onRequestWake: () -> Unit,
    onPickModel: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    var input by rememberSaveable { mutableStateOf("") }
    var showMemories by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val urduUi = state.language == AppLanguage.URDU
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) viewModel.onAppBackgrounded()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    MaterialTheme(colorScheme = androidx.compose.material3.darkColorScheme(
        background = Color.Black, surface = Color(0xFF071116), primary = Cyan,
        onBackground = Color.White, onSurface = Color.White, secondary = Color(0xFF7ACDDE)
    )) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            Column(Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 8.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("EMO 3.0", color = Cyan, fontSize = 15.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                        Text(state.status, color = Muted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(if (state.aiReady) "GEMMA ON-DEVICE" else "BASIC OFFLINE", color = if (state.aiReady) Cyan else Muted, fontSize = 9.sp, letterSpacing = 1.sp)
                    Spacer(Modifier.width(12.dp))
                    TextButton(onClick = viewModel::toggleLanguage, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 0.dp)) {
                        Text(state.language.label, color = Cyan, fontWeight = FontWeight.Bold)
                    }
                }

                RobotFace(
                    expression = state.expression,
                    isListening = state.isListening,
                    isSpeaking = state.isSpeaking,
                    modifier = Modifier.weight(1f).fillMaxWidth().clickable {
                        if (state.isListening) viewModel.stopListening() else if (urduUi) viewModel.notifyVoiceInputUnavailable() else onRequestMic()
                    }
                )

                Text(
                    text = state.latestReply,
                    color = Color(0xFFE4F8FB),
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 5.dp)
                )

                Row(
                    Modifier.fillMaxWidth().height(46.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    SmallControl(if (state.isListening) if (urduUi) "روکیں" else "STOP" else if (urduUi) "مائیک" else "MIC", state.isListening, Modifier.weight(0.75f)) {
                        if (state.isListening) viewModel.stopListening() else if (urduUi) viewModel.notifyVoiceInputUnavailable() else onRequestMic()
                    }
                    SmallControl(if (state.isWakeMode) if (urduUi) "فعال" else "WAKE ON" else if (urduUi) "ویک" else "WAKE", state.isWakeMode, Modifier.weight(0.85f)) {
                        if (state.isWakeMode) viewModel.stopListening() else if (urduUi) viewModel.notifyVoiceInputUnavailable() else onRequestWake()
                    }
                    SmallControl(if (urduUi) "ماڈل" else "MODEL", state.aiReady, Modifier.weight(0.8f), onClick = onPickModel)
                    SmallControl(if (urduUi) "یادداشت" else "MEMORY", false, Modifier.weight(0.85f)) { showMemories = true }
                    Row(
                        Modifier.weight(2.2f).height(42.dp).clip(RoundedCornerShape(22.dp))
                            .background(Color(0xFF09151A)).border(1.dp, Color(0xFF17343D), RoundedCornerShape(22.dp)).padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BasicTextField(
                            value = input,
                            onValueChange = { input = it },
                            singleLine = true,
                            textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 12.sp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { if (input.isNotBlank()) { viewModel.sendMessage(input); input = "" } }),
                            modifier = Modifier.weight(1f).focusRequester(focusRequester),
                            decorationBox = { inner ->
                                Box {
                                    if (input.isEmpty()) Text(if (urduUi) "EMO سے بات کریں…" else "Talk to EMO…", color = Muted, fontSize = 12.sp)
                                    inner()
                                }
                            }
                        )
                        Text(if (urduUi) "بھیجیں" else "SEND", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable { if (input.isNotBlank()) { viewModel.sendMessage(input); input = "" } }.padding(start = 10.dp, vertical = 8.dp))
                    }
                }
                Text(
                    text = if (state.speechReady) "ENGLISH ASR: ON-DEVICE  •  ${state.aiStatus}" else "Preparing local English speech model…",
                    color = Color(0xFF45616A), fontSize = 8.sp, maxLines = 1,
                    modifier = Modifier.fillMaxWidth().padding(top = 3.dp), textAlign = TextAlign.Center
                )
            }
        }
    }

    if (showMemories) {
        AlertDialog(
            onDismissRequest = { showMemories = false },
            containerColor = Color(0xFF071116),
            title = { Text(if (urduUi) "EMO کی یادداشت" else "EMO's memory", color = Cyan) },
            text = {
                if (state.memories.isEmpty()) Text(if (urduUi) "ابھی کچھ محفوظ نہیں۔ EMO کو سکھانے کے لیے ‘یاد رکھیں:’ کہیں۔" else "Nothing saved yet. Say ‘Remember that…’ to teach EMO.", color = Color.White)
                else LazyColumn(Modifier.height(220.dp)) {
                    items(state.memories, key = { it.id }) { item ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(item.content, color = Color.White, fontSize = 12.sp)
                                Text("${item.category} · ${SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(item.createdAt))}", color = Muted, fontSize = 9.sp)
                            }
                            TextButton(onClick = { viewModel.deleteMemory(item.id) }) { Text(if (urduUi) "حذف" else "DELETE", color = Color(0xFFFF8D8D), fontSize = 9.sp) }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showMemories = false }) { Text(if (urduUi) "بند کریں" else "CLOSE", color = Cyan) } },
            dismissButton = { if (state.memories.isNotEmpty()) TextButton(onClick = viewModel::clearAllMemories) { Text(if (urduUi) "سب مٹائیں" else "CLEAR ALL", color = Color(0xFFFF8D8D)) } }
        )
    }
}

@Composable
private fun SmallControl(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val border = if (selected) Cyan.copy(alpha = 0.75f) else Color(0xFF18323A)
    Surface(
        modifier = modifier.height(38.dp).clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick),
        color = if (selected) Color(0xFF0B2630) else Color(0xFF071116),
        shape = RoundedCornerShape(18.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, border)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(label, color = if (selected) Cyan else Color(0xFFB4CBD1), fontSize = 9.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.4.sp)
        }
    }
}

@Composable
private fun RobotFace(
    expression: FaceExpression,
    isListening: Boolean,
    isSpeaking: Boolean,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "emo-blink")
    val blink by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(animation = keyframes {
            durationMillis = 4300
            1f at 0
            1f at 3900
            0.08f at 3980
            1f at 4080
            1f at 4300
        }),
        label = "blink"
    )
    val gazeTarget = when {
        isListening -> -0.12f
        isSpeaking -> 0.10f
        expression == FaceExpression.THINKING -> 0.13f
        else -> 0f
    }
    val gaze by animateFloatAsState(gazeTarget, tween(650), label = "gaze")
    val eyeScale = when {
        expression == FaceExpression.HAPPY -> 0.78f
        expression == FaceExpression.THINKING -> 0.88f
        else -> blink
    }
    Canvas(modifier = modifier.padding(horizontal = 60.dp, vertical = 4.dp)) {
        val w = size.width
        val h = size.height
        val eyeWidth = (w * 0.19f).coerceAtMost(145.dp.toPx())
        val eyeHeight = (h * 0.52f).coerceAtMost(175.dp.toPx())
        val gap = w * 0.13f
        val centerY = h * 0.49f
        val centerX = w / 2f
        val shift = gaze * eyeWidth
        val radius = CornerRadius(eyeWidth * 0.44f, eyeWidth * 0.44f)
        val eyeTop = centerY - eyeHeight * eyeScale / 2f
        val left = centerX - gap / 2f - eyeWidth + shift
        val right = centerX + gap / 2f + shift
        val eyeSize = Size(eyeWidth, eyeHeight * eyeScale)

        fun drawEye(x: Float) {
            drawRoundRect(
                brush = Brush.radialGradient(listOf(Cyan.copy(alpha = 0.26f), Color(0xFF087DAB).copy(alpha = 0.08f), Color.Transparent),
                    center = Offset(x + eyeWidth / 2f, centerY), radius = eyeWidth * 1.55f),
                topLeft = Offset(x - eyeWidth * 0.28f, eyeTop - eyeHeight * 0.18f),
                size = Size(eyeWidth * 1.56f, eyeHeight * eyeScale * 1.36f),
                cornerRadius = CornerRadius(eyeWidth * 0.62f, eyeWidth * 0.62f)
            )
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(Color(0xFFBDFBFF), Cyan, Color(0xFF0A9BC8))),
                topLeft = Offset(x, eyeTop), size = eyeSize, cornerRadius = radius
            )
            drawRoundRect(
                color = Color.White.copy(alpha = 0.45f),
                topLeft = Offset(x + eyeWidth * 0.16f, eyeTop + eyeHeight * 0.08f),
                size = Size(eyeWidth * 0.24f, eyeHeight * 0.11f),
                cornerRadius = CornerRadius(eyeWidth * 0.12f, eyeWidth * 0.12f)
            )
        }
        drawEye(left)
        drawEye(right)

        val mouthY = centerY + eyeHeight * 0.72f
        val mouth = Path().apply {
            moveTo(centerX - w * 0.055f, mouthY)
            if (expression == FaceExpression.HAPPY || isSpeaking) {
                cubicTo(centerX - w * 0.02f, mouthY + h * 0.055f, centerX + w * 0.02f, mouthY + h * 0.055f, centerX + w * 0.055f, mouthY)
            } else {
                moveTo(centerX - w * 0.035f, mouthY)
                lineTo(centerX + w * 0.035f, mouthY)
            }
        }
        drawPath(mouth, color = Cyan.copy(alpha = 0.7f), style = Stroke(width = 3.dp.toPx()))
    }
}
