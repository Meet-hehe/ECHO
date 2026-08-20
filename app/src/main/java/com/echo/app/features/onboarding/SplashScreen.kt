package com.echo.app.features.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.remember
import com.echo.app.data.AuthRepository
import com.echo.app.ui.theme.AccentPrimary
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(onAuthCheckFinished: (Boolean) -> Unit) {
    val authRepository = remember { AuthRepository() }

    LaunchedEffect(Unit) {
        delay(2000)
        onAuthCheckFinished(authRepository.isSessionValid())
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "ECHO",
            style = MaterialTheme.typography.displayLarge.copy(
                color = AccentPrimary,
                fontWeight = FontWeight.Light,
                letterSpacing = 8.sp
            )
        )
    }
}
