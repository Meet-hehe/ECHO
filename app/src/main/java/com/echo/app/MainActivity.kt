package com.echo.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.echo.app.data.SupabaseClientProvider
import com.echo.app.navigation.NavGraph
import com.echo.app.navigation.Screen
import com.echo.app.notifications.PushNotificationManager
import com.echo.app.ui.theme.Background
import com.echo.app.ui.theme.ECHOTheme
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

import androidx.core.view.WindowCompat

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

    private val requestLocationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val fineGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] ?: false
        val coarseGranted = permissions[Manifest.permission.ACCESS_COARSE_LOCATION] ?: false
        
        if (fineGranted || coarseGranted) {
            Log.d("MainActivity", "Location permission granted (Fine: $fineGranted, Coarse: $coarseGranted)")
            // LocationRepository will automatically pick this up on its next fetch
        } else {
            Log.w("MainActivity", "Location permission denied")
        }
    }

    companion object {
        var currentRoute: String? = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        WindowCompat.setDecorFitsSystemWindows(window, false)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        pendingNotificationIntent = intent
        askNotificationPermission()
        askLocationPermission()

        // ... existing code ...
        setContent {
            ECHOTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val currentNavController = rememberNavController()
                    navController = currentNavController
                    
                    val navBackStackEntry by currentNavController.currentBackStackEntryAsState()
                    val route = navBackStackEntry?.destination?.route
                    
                    LaunchedEffect(route) {
                        currentRoute = route
                    }

                    NavGraph(navController = currentNavController)
                    // ... existing code ...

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
        val roomId = intent.getStringExtra("room_id")
        val actorId = intent.getStringExtra("actor_id")
        
        lifecycleScope.launch {
            // Resolve target route
            val targetRoute = when (type) {
                "new_echo", "LIKE", "COMMENT", "REACTION" -> {
                    if (!echoId.isNullOrEmpty()) Screen.EchoDetail.createRoute(echoId) else null
                }
                "FOLLOW" -> {
                    if (!actorId.isNullOrEmpty()) Screen.UserProfile.createRoute(actorId) else null
                }
                "MESSAGE" -> {
                    if (!roomId.isNullOrEmpty() && !actorId.isNullOrEmpty()) {
                        // Try to get a real name if missing
                        val name = com.echo.app.data.UserProfileRepository.getInstance()
                            .getProfile(actorId).getOrNull()?.displayName ?: "User"
                        Screen.ChatDetail.createRoute(roomId, actorId, name)
                    } else Screen.ChatList.route
                }
                else -> null
            }

            if (targetRoute != null) {
                Log.d("NotificationDeepLink", "Navigating to route: $targetRoute")
                navController?.navigate(targetRoute) {
                    popUpTo(Screen.Main.route) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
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

    private fun askLocationPermission() {
        val hasFine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

        if (!hasFine && !hasCoarse) {
            requestLocationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }
}
