package com.spoollabeler

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.spoollabeler.ai.AiSettingsPane
import com.spoollabeler.ai.LabelPhotoPane
import com.spoollabeler.capture.LocalViewportHeight
import com.spoollabeler.printer.PrinterPane

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { SpoolLabelerApp() }
    }
}

@Composable
private fun SpoolLabelerApp(model: AppViewModel = viewModel()) {
    val state by model.state.collectAsStateWithLifecycle()
    val scrollState = rememberScrollState()
    LaunchedEffect(state.screen) { scrollState.scrollTo(0) }
    BackHandler(enabled = state.screen != Screen.HOME) { model.goHome() }
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Color(0xFF165B46),
            secondaryContainer = Color(0xFFE8EEE9),
            background = Color(0xFFF9FAF7),
            surface = Color(0xFFF9FAF7),
        ),
    ) {
        Surface(Modifier.fillMaxSize()) {
            BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
                CompositionLocalProvider(LocalViewportHeight provides maxHeight) {
                    Column(
                        modifier = Modifier.fillMaxSize().verticalScroll(scrollState).padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        if (state.screen != Screen.HOME) Text("SPOOL LABELER", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        when (state.screen) {
                            Screen.HOME -> LabelPhotoPane(state, model)
                            Screen.AI_SETTINGS -> AiSettingsPane(state.aiSettingsEntry, model::goHome)
                            Screen.PRINTER -> PrinterPane(state, model)
                        }
                    }
                }
            }
        }
    }
}
