package com.lilactun.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lilactun.app.BuildConfig
import com.lilactun.app.R
import com.lilactun.app.ui.components.ExpressiveCard

enum class SettingsRoute(val depth: Int) {
    HUB(0), SUBSCRIPTIONS(1), APPEARANCE(1), NETWORK(1), ABOUT(1), SPLIT(2), LICENSES(2)
}

private fun SettingsRoute.parent(): SettingsRoute = when (this) {
    SettingsRoute.SPLIT -> SettingsRoute.NETWORK
    SettingsRoute.LICENSES -> SettingsRoute.ABOUT
    else -> SettingsRoute.HUB
}

/** Хаб категорий: каждая открывает собственный подэкран (глубина влияет на направление анимации). */
@Composable
fun SettingsScreen(
    routeName: String,
    onRouteChange: (String) -> Unit,
    active: Boolean,
    snackbar: SnackbarHostState
) {
    val route = runCatching { SettingsRoute.valueOf(routeName) }.getOrDefault(SettingsRoute.HUB)
    val go = { r: SettingsRoute -> onRouteChange(r.name) }

    BackHandler(enabled = active && route != SettingsRoute.HUB) { go(route.parent()) }

    AnimatedContent(
        targetState = route,
        transitionSpec = {
            val direction = if (targetState.depth > initialState.depth) 1 else -1
            (slideInHorizontally(tween(320)) { it * direction / 4 } + fadeIn(tween(320))) togetherWith
                (slideOutHorizontally(tween(260)) { -it * direction / 4 } + fadeOut(tween(200)))
        },
        label = "settingsRoute"
    ) { current ->
        when (current) {
            SettingsRoute.HUB -> SettingsHub(onOpen = go)
            SettingsRoute.SUBSCRIPTIONS -> SubscriptionsScreen(snackbar, onBack = { go(SettingsRoute.HUB) })
            SettingsRoute.APPEARANCE -> AppearanceScreen(onBack = { go(SettingsRoute.HUB) })
            SettingsRoute.NETWORK -> NetworkScreen(
                onOpenSplit = { go(SettingsRoute.SPLIT) },
                onBack = { go(SettingsRoute.HUB) }
            )
            SettingsRoute.SPLIT -> SplitTunnelingScreen(onBack = { go(SettingsRoute.NETWORK) })
            SettingsRoute.ABOUT -> AboutScreen(
                onOpenLicenses = { go(SettingsRoute.LICENSES) },
                snackbar = snackbar,
                onBack = { go(SettingsRoute.HUB) }
            )
            SettingsRoute.LICENSES -> LicensesScreen(onBack = { go(SettingsRoute.ABOUT) })
        }
    }
}

@Composable
private fun SettingsHub(onOpen: (SettingsRoute) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = stringResource(R.string.nav_settings),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.padding(start = 8.dp, top = 8.dp, bottom = 4.dp)
            )
        }
        item { CategoryCard(Icons.Default.Refresh, R.string.cat_subs, R.string.cat_subs_sub) { onOpen(SettingsRoute.SUBSCRIPTIONS) } }
        item { CategoryCard(Icons.Default.Favorite, R.string.cat_appearance, R.string.cat_appearance_sub) { onOpen(SettingsRoute.APPEARANCE) } }
        item { CategoryCard(Icons.Default.Settings, R.string.cat_network, R.string.cat_network_sub) { onOpen(SettingsRoute.NETWORK) } }
        item { CategoryCard(Icons.Default.Info, R.string.cat_about, R.string.cat_about_sub) { onOpen(SettingsRoute.ABOUT) } }
        item {
            Text(
                text = stringResource(R.string.version_line, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp)
            )
        }
    }
}

@Composable
private fun CategoryCard(icon: ImageVector, titleRes: Int, subtitleRes: Int, onClick: () -> Unit) {
    ExpressiveCard(onClick = onClick) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier.size(48.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Column(Modifier.weight(1f)) {
                Text(stringResource(titleRes), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(subtitleRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
