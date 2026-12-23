package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ui.navigation.Routes
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CategoriesScreen
import com.example.ui.screens.ChatThreadScreen
import com.example.ui.screens.ChatsListScreen
import com.example.ui.screens.EditProfileScreen
import com.example.ui.screens.FavouritesScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ListingDetailScreen
import com.example.ui.screens.MyListingsScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SellScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.LocalMartTheme
import com.example.ui.viewmodel.MainViewModel
import java.net.URLDecoder

private data class BottomNavTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val bottomTabs = listOf(
    BottomNavTab(Routes.HOME, R.string.nav_home, Icons.Rounded.Home, Icons.Outlined.Home, "nav_home"),
    BottomNavTab(Routes.CATEGORIES, R.string.nav_categories, Icons.Rounded.GridView, Icons.Outlined.GridView, "nav_categories"),
    BottomNavTab(Routes.SELL, R.string.nav_sell, Icons.Rounded.AddCircle, Icons.Outlined.AddCircleOutline, "nav_sell"),
    BottomNavTab(Routes.CHATS, R.string.nav_chats, Icons.Rounded.ChatBubble, Icons.Outlined.ChatBubbleOutline, "nav_chats"),
    BottomNavTab(Routes.PROFILE, R.string.nav_profile, Icons.Rounded.Person, Icons.Outlined.Person, "nav_profile"),
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: MainViewModel = viewModel()
            val darkMode by viewModel.darkMode.collectAsStateWithLifecycle()
            LocalMartTheme(darkTheme = darkMode) {
                LocalMartAppScaffold(viewModel)
            }
        }
    }
}

@Composable
private fun LocalMartAppScaffold(viewModel: MainViewModel) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val snackbarHostState = remember { SnackbarHostState() }
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeSnackbar()
        }
    }

    val topLevelRoutes = remember { bottomTabs.map { it.route }.toSet() }
    val showBottomBar = currentRoute in topLevelRoutes

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    bottomTabs.forEach { tab ->
                        val selected = currentRoute == tab.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = stringResource(tab.labelRes)
                                )
                            },
                            label = { Text(stringResource(tab.labelRes)) },
                            modifier = Modifier.testTag(tab.testTag)
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
            NavHost(navController = navController, startDestination = Routes.HOME) {
                composable(Routes.HOME) {
                    HomeScreen(
                        viewModel = viewModel,
                        onOpenListing = { navController.navigate(Routes.listingDetail(it)) },
                        onOpenCategories = { navController.navigate(Routes.CATEGORIES) },
                        onOpenNotifications = { navController.navigate(Routes.NOTIFICATIONS) },
                        onOpenSell = { navController.navigate(Routes.SELL) },
                        onOpenCategorySearch = { catId -> navController.navigate(Routes.search(catId)) }
                    )
                }

                composable(Routes.CATEGORIES) {
                    CategoriesScreen(
                        viewModel = viewModel,
                        onSelectCategory = { catId, subId ->
                            navController.navigate(Routes.search(catId, subId))
                        }
                    )
                }

                composable(Routes.SELL) {
                    SellScreen(
                        viewModel = viewModel,
                        onNavigateToAuth = { navController.navigate(Routes.AUTH) },
                        onPublished = { id ->
                            navController.navigate(Routes.listingDetail(id)) {
                                popUpTo(Routes.HOME)
                            }
                        }
                    )
                }

                composable(
                    route = Routes.SELL_EDIT,
                    arguments = listOf(navArgument("listingId") { type = NavType.StringType; defaultValue = "" })
                ) { entry ->
                    val editId = entry.arguments?.getString("listingId")?.decodeUtf8()
                    SellScreen(
                        viewModel = viewModel,
                        editingListingId = editId,
                        onNavigateToAuth = { navController.navigate(Routes.AUTH) },
                        onPublished = { id ->
                            navController.navigate(Routes.listingDetail(id)) { popUpTo(Routes.HOME) }
                        },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(Routes.CHATS) {
                    ChatsListScreen(
                        viewModel = viewModel,
                        onOpenThread = { conv ->
                            navController.navigate(
                                Routes.chatThread(conv.id, conv.otherUserName, conv.otherUserId, conv.listingTitle)
                            )
                        },
                        onNavigateToAuth = { navController.navigate(Routes.AUTH) }
                    )
                }

                composable(Routes.PROFILE) {
                    ProfileScreen(
                        viewModel = viewModel,
                        onOpenAuth = { navController.navigate(Routes.AUTH) },
                        onOpenEditProfile = { navController.navigate(Routes.EDIT_PROFILE) },
                        onOpenMyListings = { navController.navigate(Routes.MY_LISTINGS) },
                        onOpenFavourites = { navController.navigate(Routes.FAVOURITES) },
                        onOpenChats = { navController.navigate(Routes.CHATS) },
                        onOpenNotifications = { navController.navigate(Routes.NOTIFICATIONS) },
                        onOpenSettings = { navController.navigate(Routes.SETTINGS) }
                    )
                }

                composable(
                    route = Routes.SEARCH,
                    arguments = listOf(
                        navArgument("categoryId") { type = NavType.StringType; defaultValue = "" },
                        navArgument("subcategoryId") { type = NavType.StringType; defaultValue = "" }
                    )
                ) { entry ->
                    SearchScreen(
                        initialCategoryId = entry.arguments?.getString("categoryId")?.decodeUtf8(),
                        initialSubcategoryId = entry.arguments?.getString("subcategoryId")?.decodeUtf8(),
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onOpenListing = { navController.navigate(Routes.listingDetail(it)) }
                    )
                }

                composable(
                    route = Routes.LISTING_DETAIL,
                    arguments = listOf(navArgument("listingId") { type = NavType.StringType })
                ) { entry ->
                    val id = entry.arguments?.getString("listingId")?.decodeUtf8().orEmpty()
                    ListingDetailScreen(
                        listingId = id,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onOpenListing = { navController.navigate(Routes.listingDetail(it)) },
                        onOpenEdit = { navController.navigate(Routes.sellEdit(it)) },
                        onOpenChat = { convId, otherName, otherUserId, title ->
                            navController.navigate(Routes.chatThread(convId, otherName, otherUserId, title))
                        },
                        onRequireAuth = { navController.navigate(Routes.AUTH) }
                    )
                }

                composable(
                    route = Routes.CHAT_THREAD,
                    arguments = listOf(
                        navArgument("conversationId") { type = NavType.StringType },
                        navArgument("otherName") { type = NavType.StringType; defaultValue = "Neighbor" },
                        navArgument("otherUserId") { type = NavType.StringType; defaultValue = "" },
                        navArgument("listingTitle") { type = NavType.StringType; defaultValue = "" }
                    )
                ) { entry ->
                    ChatThreadScreen(
                        conversationId = entry.arguments?.getString("conversationId")?.decodeUtf8().orEmpty(),
                        otherName = entry.arguments?.getString("otherName")?.decodeUtf8() ?: "Neighbor",
                        otherUserId = entry.arguments?.getString("otherUserId")?.decodeUtf8().orEmpty(),
                        listingTitle = entry.arguments?.getString("listingTitle")?.decodeUtf8()?.takeIf { it.isNotBlank() },
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(Routes.AUTH) {
                    AuthScreen(
                        viewModel = viewModel,
                        onAuthenticated = { navController.popBackStack() },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(Routes.MY_LISTINGS) {
                    MyListingsScreen(
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onOpenListing = { navController.navigate(Routes.listingDetail(it)) },
                        onEditListing = { navController.navigate(Routes.sellEdit(it)) }
                    )
                }

                composable(Routes.FAVOURITES) {
                    FavouritesScreen(
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onOpenListing = { navController.navigate(Routes.listingDetail(it)) }
                    )
                }

                composable(Routes.NOTIFICATIONS) {
                    NotificationsScreen(
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(Routes.EDIT_PROFILE) {
                    EditProfileScreen(
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(Routes.SETTINGS) {
                    SettingsScreen(
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onAccountDeleted = {
                            navController.navigate(Routes.HOME) { popUpTo(0) }
                        }
                    )
                }
            }
        }
    }
}

private fun String.decodeUtf8(): String = try {
    URLDecoder.decode(this, "UTF-8")
} catch (_: Exception) {
    this
}
