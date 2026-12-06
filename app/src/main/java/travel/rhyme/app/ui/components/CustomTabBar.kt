package travel.rhyme.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import travel.rhyme.app.R
import travel.rhyme.app.model.AppMainTab
import travel.rhyme.app.ui.theme.RhymeColors

@Composable
fun CustomTabBar(
    activeTab: AppMainTab,
    onSelectTab: (AppMainTab) -> Unit,
    onCenterAddClick: () -> Unit,
    darkTranslucent: Boolean = false,
    modifier: Modifier = Modifier
) {
    val containerColor = when {
        darkTranslucent -> Color(0xD9151C28)
        RhymeColors.isDark -> RhymeColors.SurfaceWhite.copy(alpha = 0.95f)
        else -> Color(0xF7FFFFFF)
    }
    val unselectedTint = if (darkTranslucent || RhymeColors.isDark) Color(0xFFCBD5E1) else Color(0xFF48484A)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 22.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp)
                .shadow(
                    elevation = 18.dp,
                    shape = RoundedCornerShape(32.dp),
                    ambientColor = Color(0x28000000),
                    spotColor = Color(0x28000000)
                )
                .clip(RoundedCornerShape(32.dp))
                .background(containerColor)
                .border(1.dp, RhymeColors.BorderSubtle.copy(alpha = 0.7f), RoundedCornerShape(32.dp))
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TabBarItem(
                selected = activeTab == AppMainTab.TRIPS,
                iconRes = if (activeTab == AppMainTab.TRIPS) R.drawable.ic_tab_trip_selected else R.drawable.ic_tab_trip,
                contentDesc = "Trips",
                unselectedTint = unselectedTint,
                onClick = { onSelectTab(AppMainTab.TRIPS) }
            )

            TabBarItem(
                selected = activeTab == AppMainTab.SPOTS,
                iconRes = if (activeTab == AppMainTab.SPOTS) R.drawable.ic_tab_spot_selected else R.drawable.ic_tab_spot,
                contentDesc = "Spots",
                unselectedTint = unselectedTint,
                onClick = { onSelectTab(AppMainTab.SPOTS) }
            )

            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(RhymeColors.RhymeBlue)
                    .bouncyClickable(pressedScale = 0.9f, haptic = true, onClick = onCenterAddClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_plus),
                    contentDescription = "Add or Import",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }

            TabBarItem(
                selected = activeTab == AppMainTab.EXPLORE,
                iconRes = if (activeTab == AppMainTab.EXPLORE) R.drawable.ic_tab_reels_selected else R.drawable.ic_tab_reels,
                contentDesc = "Saved Vault",
                unselectedTint = unselectedTint,
                onClick = { onSelectTab(AppMainTab.EXPLORE) }
            )

            TabBarItem(
                selected = activeTab == AppMainTab.PASSPORT,
                iconRes = R.drawable.ic_tab_compass,
                contentDesc = "Passport & Profile",
                unselectedTint = unselectedTint,
                onClick = { onSelectTab(AppMainTab.PASSPORT) }
            )
        }
    }
}

@Composable
private fun TabBarItem(
    selected: Boolean,
    iconRes: Int,
    contentDesc: String,
    unselectedTint: Color,
    onClick: () -> Unit
) {
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.12f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "tabScale"
    )
    val tint by animateColorAsState(
        targetValue = if (selected) RhymeColors.RhymeBlue else unselectedTint,
        label = "tabTint"
    )

    Column(
        modifier = Modifier
            .size(48.dp)
            .scale(scale)
            .bouncyClickable(pressedScale = 0.88f, haptic = true, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDesc,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        if (selected) {
            Spacer(modifier = Modifier.height(3.dp))
            Box(
                modifier = Modifier
                    .size(4.dp)
                    .clip(CircleShape)
                    .background(RhymeColors.RhymeBlue)
            )
        }
    }
}
