package com.maxrave.simpmusic.ui.component

import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.compose.currentBackStackEntryAsState
import org.jetbrains.compose.resources.stringResource
import kotlin.reflect.KClass

private val musicTabs = listOf(BottomNavScreen.Home, BottomNavScreen.Search, BottomNavScreen.Library)

@Composable
internal fun MusicBottomNavigation(
    navController: NavController,
    onReselect: (KClass<*>) -> Unit,
) {
    val entry by navController.currentBackStackEntryAsState()
    val destination = entry?.destination
    val currentTab = musicTabs.firstOrNull { tab ->
        destination?.hierarchy?.any { it.hasRoute(tab.destination::class) } == true
    }
    val inLibraryShortcut =
        destination?.hasRoute(BottomNavScreen.MixForYou.destination::class) == true ||
            destination?.hasRoute(BottomNavScreen.Analytics.destination::class) == true
    var lastTab by rememberSaveable { mutableIntStateOf(BottomNavScreen.Home.ordinal) }
    val topLevelTab = if (inLibraryShortcut) BottomNavScreen.Library else currentTab
    LaunchedEffect(topLevelTab) {
        topLevelTab?.let { lastTab = it.ordinal }
    }
    val selectedTab = topLevelTab?.ordinal ?: lastTab
    val colors = MaterialTheme.colorScheme

    HorizontalDivider(color = colors.outlineVariant)
    NavigationBar(
        containerColor = colors.surfaceContainer,
        tonalElevation = 0.dp,
    ) {
        musicTabs.forEach { tab ->
            val selected = tab.ordinal == selectedTab
            NavigationBarItem(
                selected = selected,
                onClick = {
                    when {
                        currentTab == tab -> onReselect(tab.destination::class)
                        selected -> navController.navigate(tab.destination) { launchSingleTop = true }
                        else -> {
                            lastTab = tab.ordinal
                            navController.navigate(tab.destination) {
                                popUpTo(navController.graph.startDestinationId) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    }
                },
                icon = tab.icon,
                label = {
                    Text(
                        text = stringResource(tab.title),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    indicatorColor = colors.secondaryContainer,
                    selectedIconColor = colors.onSecondaryContainer,
                    selectedTextColor = colors.onSurface,
                    unselectedIconColor = colors.onSurfaceVariant,
                    unselectedTextColor = colors.onSurfaceVariant,
                ),
            )
        }
    }
}
