package com.djmasterstudio.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.Modifier
import com.djmasterstudio.ui.screens.DjMasterApp
import com.djmasterstudio.ui.theme.DjBlack
import com.djmasterstudio.ui.theme.DjMasterStudioTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            DjMasterStudioTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(DjBlack)
                        .safeDrawingPadding()
                ) {
                    DjMasterApp()
                }
            }
        }
    }
}