package com.muwani.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.muwani.app.data.TxType
import com.muwani.app.ui.accounts.AccountTxnsScreen
import com.muwani.app.ui.accounts.AccountsScreen
import com.muwani.app.ui.categories.CategoriesScreen
import com.muwani.app.ui.edit.EditScreen
import com.muwani.app.ui.home.HomeScreen
import com.muwani.app.ui.settings.SettingsScreen
import com.muwani.app.ui.stats.CategoryTxnsScreen
import com.muwani.app.ui.stats.StatsScreen
import java.time.YearMonth

private enum class Tab(val route: String, val label: String, val selected: ImageVector, val unselected: ImageVector) {
    Home("home", "Home", Icons.Rounded.Home, Icons.Outlined.Home),
    Stats("stats", "Insights", Icons.Rounded.PieChart, Icons.Outlined.PieChart),
    Settings("settings", "Settings", Icons.Rounded.Settings, Icons.Outlined.Settings),
}

private object Routes {
    const val EDIT = "edit?id={id}&payTo={payTo}"
    const val CATEGORIES = "categories"
    const val ACCOUNTS = "accounts"
    const val ACCOUNT = "account?id={id}"
    const val CATEGORY = "category?id={id}&month={month}&type={type}"
    fun edit(id: Long = 0) = "edit?id=$id"
    fun pay(accountId: Long) = "edit?payTo=$accountId"
    fun account(id: Long) = "account?id=$id"
    fun category(categoryId: Long, month: YearMonth, type: TxType) =
        "category?id=$categoryId&month=$month&type=${type.name}"
}

@Composable
fun MuwaniNavHost(nav: NavHostController = rememberNavController()) {
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val showBar = route == null || Tab.entries.any { it.route == route }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        containerColor = MaterialTheme.colorScheme.surface,
        bottomBar = {
            AnimatedVisibility(
                visible = showBar,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
            ) {
                NavigationBar {
                    Tab.entries.forEach { tab ->
                        val selected = route == tab.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                nav.navigate(tab.route) {
                                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(if (selected) tab.selected else tab.unselected, contentDescription = null) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        // Only the tabs make room for the bar. Other screens would jump when it finishes sliding away.
        val tab = Modifier
            .padding(padding)
            .consumeWindowInsets(padding)
        NavHost(
            navController = nav,
            startDestination = Tab.Home.route,
            enterTransition = { fadeIn(tween(200)) },
            exitTransition = { fadeOut(tween(200)) },
        ) {
            composable(Tab.Home.route) {
                Box(tab) {
                    HomeScreen(
                        onAdd = { nav.navigate(Routes.edit()) },
                        onOpen = { nav.navigate(Routes.edit(it)) },
                        onAccount = { nav.navigate(Routes.account(it)) },
                    )
                }
            }
            composable(Tab.Stats.route) {
                Box(tab) {
                    StatsScreen(onOpenCategory = { category, month, type ->
                        nav.navigate(Routes.category(category?.id ?: 0L, month, type))
                    })
                }
            }
            composable(
                Routes.CATEGORY,
                arguments = listOf(
                    navArgument("id") { type = NavType.LongType; defaultValue = 0L },
                    navArgument("month") { type = NavType.StringType; defaultValue = YearMonth.now().toString() },
                    navArgument("type") { type = NavType.StringType; defaultValue = TxType.EXPENSE.name },
                ),
                enterTransition = { slideInVertically(tween(300)) { it / 4 } + fadeIn(tween(300)) },
                popExitTransition = { slideOutVertically(tween(250)) { it / 4 } + fadeOut(tween(250)) },
            ) {
                CategoryTxnsScreen(onBack = { nav.popBackStack() }, onOpen = { nav.navigate(Routes.edit(it)) })
            }
            composable(Tab.Settings.route) {
                Box(tab) {
                    SettingsScreen(
                        onCategories = { nav.navigate(Routes.CATEGORIES) },
                        onAccounts = { nav.navigate(Routes.ACCOUNTS) },
                    )
                }
            }
            composable(
                Routes.EDIT,
                arguments = listOf(
                    navArgument("id") { type = NavType.LongType; defaultValue = 0L },
                    navArgument("payTo") { type = NavType.LongType; defaultValue = 0L },
                ),
                enterTransition = { slideInVertically(tween(300)) { it / 4 } + fadeIn(tween(300)) },
                popExitTransition = { slideOutVertically(tween(250)) { it / 4 } + fadeOut(tween(250)) },
            ) {
                EditScreen(onClose = { nav.popBackStack() })
            }
            composable(
                Routes.ACCOUNT,
                arguments = listOf(navArgument("id") { type = NavType.LongType; defaultValue = 0L }),
                enterTransition = { slideInVertically(tween(300)) { it / 4 } + fadeIn(tween(300)) },
                popExitTransition = { slideOutVertically(tween(250)) { it / 4 } + fadeOut(tween(250)) },
            ) {
                AccountTxnsScreen(
                    onBack = { nav.popBackStack() },
                    onOpen = { nav.navigate(Routes.edit(it)) },
                    onPay = { nav.navigate(Routes.pay(it)) },
                )
            }
            composable(Routes.CATEGORIES) { CategoriesScreen(onBack = { nav.popBackStack() }) }
            composable(Routes.ACCOUNTS) { AccountsScreen(onBack = { nav.popBackStack() }) }
        }
    }
}
