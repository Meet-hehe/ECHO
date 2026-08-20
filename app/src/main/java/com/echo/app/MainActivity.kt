package com.echo.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.echo.app.data.SupabaseClientProvider
import com.echo.app.navigation.NavGraph
import com.echo.app.navigation.Screen
import com.echo.app.notifications.PushNotificationManager
import com.echo.app.ui.theme.ECHOTheme
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var navController: NavHostController? = null
    private var pendingNotificationIntent by mutableStateOf<Intent?>(null)

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            Log.d("MainActivity", "Notification permission granted")
            lifecycleScope.launch {
                PushNotificationManager.registerCurrentToken()
            }
        } else {
            Log.w("MainActivity", "Notification permission denied")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        pendingNotificationIntent = intent
        askNotificationPermission()

        // Initialize Supabase Client and observe session status
        try {
            val client = SupabaseClientProvider.getClient()
            
            lifecycleScope.launch {
                client.auth.sessionStatus.collectLatest { status ->
                    Log.d("MainActivity", "Supabase Session Status: $status")
                    if (status is SessionStatus.Authenticated) {
                        PushNotificationManager.registerCurrentToken()
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        enableEdgeToEdge()
        setContent {
            ECHOTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val currentNavController = rememberNavController()
                    navController = currentNavController
                    
                    val navBackStackEntry by currentNavController.currentBackStackEntryAsState()
                    val currentRoute = navBackStackEntry?.destination?.route

                    NavGraph(navController = currentNavController)

                    // Process pending notification when the app is in a stable state
                    LaunchedEffect(currentRoute, pendingNotificationIntent) {
                        val intent = pendingNotificationIntent
                        if (intent != null && currentRoute != null &&
                            currentRoute != Screen.Splash.route &&
                            currentRoute != Screen.Onboarding.route &&
                            currentRoute != Screen.Login.route &&
                            currentRoute != Screen.SignUp.route) {
                            
                            handleNotificationIntent(intent)
                            pendingNotificationIntent = null
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingNotificationIntent = intent
    }

    private fun handleNotificationIntent(intent: Intent?) {
        if (intent == null) return
        
        val isNotification = intent.getBooleanExtra("is_notification", false)
        if (!isNotification) return

        Log.d("NotificationDeepLink", "Notification tap received")
        
        val type = intent.getStringExtra("type")
        val echoId = intent.getStringExtra("echo_id")
        
        Log.d("NotificationDeepLink", "Received Echo ID: $echoId")
        Log.d("NotificationDeepLink", "Notification type: $type")

        // Prepare navigation based on type
        val targetRoute = when (type) {
            "new_echo" -> {
                if (!echoId.isNullOrEmpty()) {
                    Log.d("NotificationDeepLink", "Deep link target: EchoDetail")
                    Screen.EchoDetail.createRoute(echoId)
                } else {
                    Log.w("NotificationDeepLink", "echo_id missing for new_echo type")
                    null
                }
            }
            else -> {
                Log.d("NotificationDeepLink", "Unknown notification type or no deep link required")
                null
            }
        }

        if (targetRoute != null) {
            Log.d("NotificationDeepLink", "Navigating to Echo: $echoId via route: $targetRoute")
            navController?.navigate(targetRoute)
        } else {
            Log.d("NotificationDeepLink", "Safely opening main screen (default behavior)")
        }
    }

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            ) {
                // FCM SDK (and your app) can post notifications.
            } else if (shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) {
                // TODO: display an educational UI explaining why the features require this permission
            } else {
                // Directly ask for the permission
                requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
