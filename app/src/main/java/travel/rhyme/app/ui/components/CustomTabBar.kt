package travel.rhyme.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
    val containerColor = if (darkTranslucent) {
        Color(0xEBFFFFFF)
    } else {
        Color(0xF7FFFFFF)
    }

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
                    ambientColor = Color(0x26000000),
                    spotColor = Color(0x26000000)
                )
                .clip(RoundedCornerShape(32.dp))
                .background(containerColor)
                .border(1.dp, Color(0x14000000), RoundedCornerShape(32.dp))
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 1. Trips Tab (Suitcase icon)
            TabBarItem(
                selected = activeTab == AppMainTab.TRIPS,
                iconRes = if (activeTab == AppMainTab.TRIPS) R.drawable.ic_tab_trip_selected else R.drawable.ic_tab_trip,
                contentDesc = "Trips",
                useOriginalTintWhenSelected = true,
                onClick = { onSelectTab(AppMainTab.TRIPS) }
            )

            // 2. Spots Tab (Bookmark icon)
            TabBarItem(
                selected = activeTab == AppMainTab.SPOTS,
                iconRes = if (activeTab == AppMainTab.SPOTS) R.drawable.ic_tab_spot_selected else R.drawable.ic_tab_spot,
                contentDesc = "Spots",
                useOriginalTintWhenSelected = true,
                onClick = { onSelectTab(AppMainTab.SPOTS) }
            )

            // 3. Center "+" Universal Add & Import Button
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(RhymeColors.SurfaceMuted)
                    .clickable(onClick = onCenterAddClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_plus),
                    contentDescription = "Add or Import",
                    tint = RhymeColors.InkPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }

            // 4. Explore Reels Tab
            TabBarItem(
                selected = activeTab == AppMainTab.EXPLORE,
                iconRes = if (activeTab == AppMainTab.EXPLORE) R.drawable.ic_tab_reels_selected else R.drawable.ic_tab_reels,
                contentDesc = "Explore Reels",
                useOriginalTintWhenSelected = true,
                onClick = { onSelectTab(AppMainTab.EXPLORE) }
            )

            // 5. Passport / Globe / Profile Tab (Compass icon)
            TabBarItem(
                selected = activeTab == AppMainTab.PASSPORT,
                iconRes = R.drawable.ic_tab_compass,
                contentDesc = "Passport & Profile",
                useOriginalTintWhenSelected = false,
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
    useOriginalTintWhenSelected: Boolean,
    onClick: () -> Unit
) {
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.08f else 1.0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "tabScale"
    )
    val tint by animateColorAsState(
        targetValue = if (selected) RhymeColors.RhymeBlue else Color(0xFF48484A),
        label = "tabTint"
    )

    Box(
        modifier = Modifier
            .size(48.dp)
            .scale(scale)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDesc,
            tint = if (selected && useOriginalTintWhenSelected) Color.Unspecified else tint,
            modifier = Modifier.size(23.dp)
        )
    }
}
