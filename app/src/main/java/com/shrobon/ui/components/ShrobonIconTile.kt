package com.shrobon.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.shrobon.ui.theme.LocalShrobonColors
import com.shrobon.ui.theme.ShrobonIconTileShape

@Composable
fun ShrobonIconTile(@DrawableRes icon: Int, warm: Boolean = false) {
    val colors = LocalShrobonColors.current
    Surface(
        shape = ShrobonIconTileShape,
        color = if (warm) colors.coralSoft else colors.accentSoft,
    ) {
        Icon(
            painterResource(icon), contentDescription = null,
            modifier = Modifier.size(44.dp).padding(10.dp),
            tint = if (warm) colors.onCoralSoft else colors.onAccentSoft,
        )
    }
}
