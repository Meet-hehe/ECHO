package com.echo.app.features.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.echo.app.data.NotificationPrefs
import com.echo.app.data.UserProfileRepository
import com.echo.app.ui.theme.Background
import com.echo.app.ui.theme.SurfaceSecondary
import com.echo.app.ui.theme.TextMuted
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationPreferencesScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val userProfileRepository = remember { UserProfileRepository.getInstance() }
    val userProfile by userProfileRepository.userProfile.collectAsState()
    
    var prefs by remember { mutableStateOf(userProfile?.notificationPrefs ?: NotificationPrefs()) }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(userProfile) {
        userProfile?.let {
            prefs = it.notificationPrefs
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("NOTIFICATIONS", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Background, titleContentColor = Color.White)
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Background)
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            Text(
                "Control which push notifications you receive.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextMuted
            )

            SettingsSection("ACTIVITY") {
                PreferenceToggleRow(
                    title = "Likes",
                    description = "When someone likes your echo",
                    checked = prefs.likes,
                    onCheckedChange = { 
                        prefs = prefs.copy(likes = it)
                        updatePrefs(userProfileRepository, scope, prefs)
                    }
                )
                PreferenceToggleRow(
                    title = "Comments",
                    description = "When someone comments on your echo",
                    checked = prefs.comments,
                    onCheckedChange = { 
                        prefs = prefs.copy(comments = it)
                        updatePrefs(userProfileRepository, scope, prefs)
                    }
                )
                PreferenceToggleRow(
                    title = "Follows",
                    description = "When someone starts following you",
                    checked = prefs.follows,
                    onCheckedChange = { 
                        prefs = prefs.copy(follows = it)
                        updatePrefs(userProfileRepository, scope, prefs)
                    }
                )
            }

            SettingsSection("MESSAGES") {
                PreferenceToggleRow(
                    title = "Direct Messages",
                    description = "When you receive a new message",
                    checked = prefs.messages,
                    onCheckedChange = { 
                        prefs = prefs.copy(messages = it)
                        updatePrefs(userProfileRepository, scope, prefs)
                    }
                )
            }
        }
    }
}

private fun updatePrefs(repository: UserProfileRepository, scope: kotlinx.coroutines.CoroutineScope, prefs: NotificationPrefs) {
    scope.launch {
        repository.updateNotificationPrefs(prefs)
    }
}

@Composable
fun PreferenceToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = Color.White)
            Text(description, style = MaterialTheme.typography.bodySmall, color = TextMuted)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = MaterialTheme.colorScheme.primary
            )
        )
    }
}
