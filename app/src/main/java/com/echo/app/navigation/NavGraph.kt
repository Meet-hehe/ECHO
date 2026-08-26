package com.echo.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.echo.app.features.auth.LoginScreen
import com.echo.app.features.auth.SignUpScreen
import com.echo.app.features.chat.ChatDetailScreen
import com.echo.app.features.chat.ChatListScreen
import com.echo.app.features.discover.EchoDetailScreen
import com.echo.app.features.onboarding.OnboardingScreen
import com.echo.app.features.onboarding.SplashScreen
import com.echo.app.features.profile.BlockedUsersScreen
import com.echo.app.features.profile.EditProfileScreen
import com.echo.app.features.profile.FollowListScreen
import com.echo.app.features.profile.FollowListType
import com.echo.app.features.profile.FollowRequestsScreen
import com.echo.app.features.profile.NotificationPreferencesScreen
import com.echo.app.features.profile.ProfileScreen
import com.echo.app.features.profile.SettingsScreen
import com.echo.app.features.search.SearchScreen
import com.echo.app.ui.MainScreen

@Composable
fun NavGraph(navController: NavHostController) {
    NavHost(
        navController = navController,
        startDestination = Screen.Splash.route
    ) {
        composable(Screen.Splash.route) {
            SplashScreen(onAuthCheckFinished = { isAuthenticated ->
                if (isAuthenticated) {
                    navController.navigate(Screen.Main.route) {
                        popUpTo(Screen.Splash.route) { inclusive = true }
                    }
                } else {
                    navController.navigate(Screen.Onboarding.route) {
                        popUpTo(Screen.Splash.route) { inclusive = true }
                    }
                }
            })
        }
        composable(Screen.Onboarding.route) {
            OnboardingScreen(onFinish = {
                navController.navigate(Screen.Login.route) {
                    popUpTo(Screen.Onboarding.route) { inclusive = true }
                }
            })
        }
        composable(Screen.Login.route) {
            LoginScreen(
                onLoginSuccess = {
                    navController.navigate(Screen.Main.route) {
                        popUpTo(Screen.Login.route) { inclusive = true }
                    }
                },
                onNavigateToSignUp = {
                    navController.navigate(Screen.SignUp.route)
                }
            )
        }
        composable(Screen.SignUp.route) {
            SignUpScreen(
                onSignUpSuccess = {
                    navController.navigate(Screen.Main.route) {
                        popUpTo(Screen.SignUp.route) { inclusive = true }
                    }
                },
                onNavigateToLogin = {
                    navController.popBackStack()
                }
            )
        }
        composable(Screen.Main.route) {
            MainScreen(rootNavController = navController)
        }
        composable(Screen.Settings.route) {
            SettingsScreen(
                onBack = { navController.popBackStack() },
                onLogout = {
                    navController.navigate(Screen.Login.route) {
                        popUpTo(navController.graph.id) { inclusive = true }
                    }
                },
                onEditProfileClick = {
                    navController.navigate(Screen.EditProfile.route)
                },
                onBlockedUsersClick = {
                    navController.navigate(Screen.BlockedUsers.route)
                },
                onNotificationPrefsClick = {
                    navController.navigate(Screen.NotificationPrefs.route)
                },
                onFollowRequestsClick = {
                    navController.navigate(Screen.FollowRequests.route)
                }
            )
        }
        composable(Screen.EditProfile.route) {
            EditProfileScreen(onBack = { navController.popBackStack() })
        }
        composable(Screen.BlockedUsers.route) {
            BlockedUsersScreen(onBack = { navController.popBackStack() })
        }
        composable(Screen.NotificationPrefs.route) {
            NotificationPreferencesScreen(onBack = { navController.popBackStack() })
        }
        composable(Screen.FollowRequests.route) {
            FollowRequestsScreen(onBack = { navController.popBackStack() })
        }
        composable(Screen.Search.route) {
            SearchScreen(
                onBack = { navController.popBackStack() },
                onUserClick = { userId ->
                    navController.navigate(Screen.UserProfile.createRoute(userId))
                },
                onEchoClick = { echoId ->
                    navController.navigate(Screen.EchoDetail.createRoute(echoId))
                }
            )
        }
        composable(Screen.ChatList.route) {
            ChatListScreen(
                onBack = { navController.popBackStack() },
                onChatClick = { roomId: String, otherId: String, otherName: String ->
                    navController.navigate(Screen.ChatDetail.createRoute(roomId, otherId, otherName))
                }
            )
        }
        composable(
            route = Screen.ChatDetail.route,
            arguments = listOf(
                navArgument("roomId") { type = NavType.StringType },
                navArgument("otherUserId") { type = NavType.StringType },
                navArgument("otherUserName") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val roomId = backStackEntry.arguments?.getString("roomId") ?: ""
            val otherUserId = backStackEntry.arguments?.getString("otherUserId") ?: ""
            val otherUserName = backStackEntry.arguments?.getString("otherUserName") ?: "User"
            ChatDetailScreen(
                roomId = roomId,
                otherUserId = otherUserId,
                otherUserName = otherUserName,
                onBack = { navController.popBackStack() }
            )
        }
        composable(
            route = Screen.UserProfile.route,
            arguments = listOf(navArgument("userId") { type = NavType.StringType })
        ) { backStackEntry ->
            val userId = backStackEntry.arguments?.getString("userId")
            ProfileScreen(
                userId = userId,
                onSettingsClick = {
                    navController.navigate(Screen.Settings.route)
                },
                onEchoClick = { echoId ->
                    navController.navigate(Screen.EchoDetail.createRoute(echoId))
                },
                onFollowersClick = { targetId ->
                    navController.navigate(Screen.Followers.createRoute(targetId))
                },
                onFollowingClick = { targetId ->
                    navController.navigate(Screen.Following.createRoute(targetId))
                },
                onMessageClick = { roomId: String, otherId: String, name: String ->
                    navController.navigate(Screen.ChatDetail.createRoute(roomId, otherId, name))
                },
                onBack = { navController.popBackStack() }
            )
        }
        composable(
            route = Screen.EchoDetail.route,
            arguments = listOf(navArgument("echoId") { type = NavType.StringType })
        ) { backStackEntry ->
            val echoId = backStackEntry.arguments?.getString("echoId")
            EchoDetailScreen(
                echoId = echoId,
                onBack = { navController.popBackStack() },
                onUserClick = { userId ->
                    navController.navigate(Screen.UserProfile.createRoute(userId))
                }
            )
        }
        composable(
            route = Screen.Followers.route,
            arguments = listOf(navArgument("userId") { type = NavType.StringType })
        ) { backStackEntry ->
            val userId = backStackEntry.arguments?.getString("userId") ?: ""
            FollowListScreen(
                userId = userId,
                type = FollowListType.FOLLOWERS,
                onUserClick = { targetId ->
                    navController.navigate(Screen.UserProfile.createRoute(targetId))
                },
                onBack = { navController.popBackStack() }
            )
        }
        composable(
            route = Screen.Following.route,
            arguments = listOf(navArgument("userId") { type = NavType.StringType })
        ) { backStackEntry ->
            val userId = backStackEntry.arguments?.getString("userId") ?: ""
            FollowListScreen(
                userId = userId,
                type = FollowListType.FOLLOWING,
                onUserClick = { targetId ->
                    navController.navigate(Screen.UserProfile.createRoute(targetId))
                },
                onBack = { navController.popBackStack() }
            )
        }
    }
}
