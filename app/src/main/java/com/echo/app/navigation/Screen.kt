package com.echo.app.navigation

sealed class Screen(val route: String) {
    object Splash : Screen("splash")
    object Onboarding : Screen("onboarding")
    object Main : Screen("main")
    
    // Auth Screens
    object Login : Screen("login")
    object SignUp : Screen("signup")
    
    // Bottom Nav Screens
    object Map : Screen("map")
    object Discover : Screen("discover")
    object Activity : Screen("activity")
    object Create : Screen("create")
    object Profile : Screen("profile")
    
    // Sub-screens
    object Settings : Screen("settings")
    object EditProfile : Screen("edit_profile")
    object Search : Screen("search")
    object ChatList : Screen("chat_list")
    object BlockedUsers : Screen("blocked_users")
    object NotificationPrefs : Screen("notification_prefs")
    object FollowRequests : Screen("follow_requests")
    object ChatDetail : Screen("chat_detail/{roomId}/{otherUserId}/{otherUserName}") {
        fun createRoute(roomId: String, otherUserId: String, otherUserName: String): String {
            val encodedName = java.net.URLEncoder.encode(otherUserName, "UTF-8")
            return "chat_detail/$roomId/$otherUserId/$encodedName"
        }
    }
    object UserProfile : Screen("user_profile/{userId}") {
        fun createRoute(userId: String) = "user_profile/$userId"
    }
    object EchoDetail : Screen("echo_detail/{echoId}") {
        fun createRoute(echoId: String) = "echo_detail/$echoId"
    }
    object Followers : Screen("followers/{userId}") {
        fun createRoute(userId: String) = "followers/$userId"
    }
    object Following : Screen("following/{userId}") {
        fun createRoute(userId: String) = "following/$userId"
    }
}
