package top.shotaro.keel.feature.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import top.shotaro.keel.data.preferences.AccountLogo

internal fun AccountLogo.imageVector(): ImageVector = when (this) {
    AccountLogo.MAIL -> Icons.Filled.Mail
    AccountLogo.WORK -> Icons.Filled.Work
    AccountLogo.PERSON -> Icons.Filled.Person
    AccountLogo.HOME -> Icons.Filled.Home
    AccountLogo.SCHOOL -> Icons.Filled.School
    AccountLogo.STAR -> Icons.Filled.Star
    AccountLogo.FAVORITE -> Icons.Filled.Favorite
    AccountLogo.FLIGHT -> Icons.Filled.Flight
    AccountLogo.PETS -> Icons.Filled.Pets
    AccountLogo.SHOPPING -> Icons.Filled.ShoppingCart
    AccountLogo.BUSINESS -> Icons.Filled.Business
    AccountLogo.MUSIC -> Icons.Filled.MusicNote
}

@Composable
internal fun AccountLogoIcon(
    logo: AccountLogo?,
    modifier: Modifier = Modifier,
    tint: Color? = null,
) {
    if (logo != null) {
        if (tint == null) {
            Icon(imageVector = logo.imageVector(), contentDescription = null, modifier = modifier)
        } else {
            Icon(
                imageVector = logo.imageVector(),
                contentDescription = null,
                modifier = modifier,
                tint = tint,
            )
        }
    }
}
