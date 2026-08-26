package com.echo.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.echo.app.data.AuthRepository
import com.echo.app.data.ChatRepository
import com.echo.app.data.NotificationRepository
import com.echo.app.features.activity.ActivityScreen
import com.echo.app.features.discover.DiscoverScreen
import com.echo.app.features.echo.CreateEchoScreen
import com.echo.app.features.map.MapScreen
import com.echo.app.features.profile.ProfileScreen
import com.echo.app.navigation.Screen
import com.echo.app.ui.theme.Border
import com.echo.app.ui.theme.TextMuted
import kotlinx.coroutines.delay

sealed class BottomNavItem(val screen: Screen, val icon: ImageVector, val label: String) {
    object Map : BottomNavItem(Screen.Map, Icons.Default.Map, "MAP")
    object Discover : BottomNavItem(Screen.Discover, Icons.Default.Explore, "DISCOVER")
    object Activity : BottomNavItem(Screen.Activity, Icons.Default.Notifications, "ACTIVITY")
    object Create : BottomNavItem(Screen.Create, Icons.Default.Add, "CREATE")
    object Profile : BottomNavItem(Screen.Profile, Icons.Default.Person, "PROFILE")
}

@Composable
fun MainScreen(rootNavController: NavHostController) {
    val navController = rememberNavController()
    val authRepository = remember { AuthRepository() }
    val notificationRepository = remember { NotificationRepository() }
    val chatRepository = remember { ChatRepository() }
    val currentUser = remember { authRepository.getCurrentUser() }
    
    var unreadActivityCount by remember { mutableLongStateOf(0) }
    var unreadMessageCount by remember { mutableLongStateOf(0) }

    val navItems = listOf(
        BottomNavItem.Map,
        BottomNavItem.Discover,
        BottomNavItem.Activity,
        BottomNavItem.Create,
        BottomNavItem.Profile
    )

    LaunchedEffect(currentUser) {
        while(currentUser != null) {
            unreadActivityCount = notificationRepository.getUnreadCount(currentUser.id)
            
            // For messages, we check rooms and sum unread
            val roomsResult = chatRepository.getRooms(currentUser.id)
            if (roomsResult.isSuccess) {
                unreadMessageCount = roomsResult.getOrNull()?.count { room ->
                    val lastMsg = room.lastMessages.firstOrNull()
                    lastMsg != null && lastMsg.senderId != currentUser.id && lastMsg.readAt == null
                }?.toLong() ?: 0
            }
            
            delay(10000)
        }
    }

    Scaffold(
        bottomBar = {
            Column {
                HorizontalDivider(color = Border.copy(alpha = 0.2f), thickness = 0.5.dp)
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.background,
                    tonalElevation = 0.dp,
                    modifier = Modifier.height(84.dp)
                ) {
                    val navBackStackEntry by navController.currentBackStackEntryAsState()
                    val currentDestination = navBackStackEntry?.destination

                    navItems.forEach { item ->
                        val selected = currentDestination?.hierarchy?.any { it.route == item.screen.route } == true
                        
                        val iconScale by animateFloatAsState(
                            targetValue = if (selected) 1.2f else 1f,
                            animationSpec = spring(dampingRatio = 0.5f),
                            label = "iconScale"
                        )

                        NavigationBarItem(
                            icon = { 
                                BadgedBox(
                                    badge = {
                                        val count = when (item) {
                                            is BottomNavItem.Activity -> unreadActivityCount + unreadMessageCount
                                            else -> 0
                                        }
                                        if (count > 0) {
                                            Badge(
                                                containerColor = MaterialTheme.colorScheme.primary,
                                                contentColor = Color.White
                                            ) {
                                                Text(if (count > 9) "9+" else count.toString())
                                            }
                                        }
                                    }
                                ) {
                                    Icon(
                                        item.icon, 
                                        contentDescription = item.label,
                                        modifier = Modifier
                                            .scale(iconScale)
                                            .padding(bottom = 2.dp)
                                    )
                                }
                            },
                            label = { 
                                Text(
                                    item.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (selected) MaterialTheme.colorScheme.primary else TextMuted
                                ) 
                            },
                            selected = selected,
                            onClick = {
                                if (!selected) {
                                    navController.navigate(item.screen.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                unselectedIconColor = TextMuted,
                                unselectedTextColor = TextMuted,
                                indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Screen.Map.route,
            modifier = Modifier.padding(innerPadding).background(MaterialTheme.colorScheme.background)
        ) {
            composable(Screen.Map.route) { 
                MapScreen(
                    onEchoClick = { echoId ->
                        rootNavController.navigate(Screen.EchoDetail.createRoute(echoId))
                    },
                    onNavigateToCreate = {
                        navController.navigate(Screen.Create.route)
                    },
                    onUserClick = { userId ->
                        rootNavController.navigate(Screen.UserProfile.createRoute(userId))
                    }
                ) 
            }
            composable(Screen.Discover.route) { 
                DiscoverScreen(
                    onEchoClick = { echoId ->
                        rootNavController.navigate(Screen.EchoDetail.createRoute(echoId))
                    },
                    onUserClick = { userId ->
                        rootNavController.navigate(Screen.UserProfile.createRoute(userId))
                    },
                    onSearchClick = {
                        rootNavController.navigate(Screen.Search.route)
                    }
                ) 
            }
            composable(Screen.Activity.route) {
                ActivityScreen(
                    onEchoClick = { echoId ->
                        rootNavController.navigate(Screen.EchoDetail.createRoute(echoId))
                    },
                    onUserClick = { userId ->
                        rootNavController.navigate(Screen.UserProfile.createRoute(userId))
                    },
                    onMessagesClick = {
                        rootNavController.navigate(Screen.ChatList.route)
                    },
                    onDirectMessageClick = { roomId, otherId, name ->
                        rootNavController.navigate(Screen.ChatDetail.createRoute(roomId, otherId, name))
                    }
                )
            }
            composable(Screen.Create.route) { CreateEchoScreen(onPostSuccess = {
                navController.navigate(Screen.Discover.route) {
                    popUpTo(Screen.Map.route)
                }
            }) }
            composable(Screen.Profile.route) { 
                ProfileScreen(
                    onSettingsClick = {
                        rootNavController.navigate(Screen.Settings.route)
                    },
                    onEchoClick = { echoId ->
                        rootNavController.navigate(Screen.EchoDetail.createRoute(echoId))
                    },
                    onFollowersClick = { targetId ->
                        rootNavController.navigate(Screen.Followers.createRoute(targetId))
                    },
                    onFollowingClick = { targetId ->
                        rootNavController.navigate(Screen.Following.createRoute(targetId))
                    },
                    onMessageClick = { roomId, otherId, name ->
                        rootNavController.navigate(Screen.ChatDetail.createRoute(roomId, otherId, name))
                    }
                ) 
            }
        }
    }
}
