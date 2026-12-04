// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop.ui

import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.kilodrop.R
import app.kilodrop.domain.DayTag
import app.kilodrop.domain.Tag

/**
 * One of the app's own icons: rounded lines over a soft fill, drawn in a single colour.
 * Without a [description] it is decoration next to a text that says the same.
 */
@Composable
fun KiloIcon(@DrawableRes icon: Int, tint: Color, modifier: Modifier = Modifier, size: Dp = 20.dp, description: String? = null) =
    Icon(painterResource(icon), description, modifier.size(size), tint)

/** An icon on a round wash of its own colour, to start a card or a row. */
@Composable
fun IconBadge(@DrawableRes icon: Int, tint: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(38.dp).clip(CircleShape).background(tint.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
        KiloIcon(icon, tint, size = 22.dp)
    }
}

/** An icon and a short line of text that belong together. */
@Composable
fun IconText(@DrawableRes icon: Int, tint: Color, modifier: Modifier = Modifier, size: Dp = 16.dp, text: @Composable RowScope.() -> Unit) {
    Row(modifier, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        KiloIcon(icon, tint, size = size)
        text()
    }
}

val Tag.label: Int
    get() = when (this) {
        Tag.PIZZA -> R.string.tag_pizza
        Tag.SWEETS -> R.string.tag_sweets
        Tag.PARTY -> R.string.tag_party
        Tag.GYM -> R.string.tag_gym
        Tag.WALK -> R.string.tag_walk
        Tag.ALCOHOL -> R.string.tag_alcohol
        Tag.LOW_SLEEP -> R.string.tag_low_sleep
        Tag.SALTY -> R.string.tag_salty
    }

val Tag.icon: Int
    @DrawableRes get() = when (this) {
        Tag.PIZZA -> R.drawable.ic_tag_pizza
        Tag.SWEETS -> R.drawable.ic_tag_sweets
        Tag.PARTY -> R.drawable.ic_tag_party
        Tag.GYM -> R.drawable.ic_tag_gym
        Tag.WALK -> R.drawable.ic_tag_walk
        Tag.ALCOHOL -> R.drawable.ic_tag_alcohol
        Tag.LOW_SLEEP -> R.drawable.ic_tag_sleep
        Tag.SALTY -> R.drawable.ic_tag_salt
    }

val Tag.colorRes: Int
    @ColorRes get() = when (this) {
        Tag.PIZZA -> R.color.kd_tag_pizza
        Tag.SWEETS -> R.color.kd_tag_sweets
        Tag.PARTY -> R.color.kd_tag_party
        Tag.GYM -> R.color.kd_tag_gym
        Tag.WALK -> R.color.kd_tag_walk
        Tag.ALCOHOL -> R.color.kd_tag_alcohol
        Tag.LOW_SLEEP -> R.color.kd_tag_sleep
        Tag.SALTY -> R.color.kd_tag_salt
    }

val DayTag.icon: Int
    @DrawableRes get() = when (this) {
        is DayTag.BuiltIn -> tag.icon
        is DayTag.Own -> R.drawable.ic_tag_own
    }

val DayTag.tint: Color
    @Composable get() = colorResource(
        when (this) {
            is DayTag.BuiltIn -> tag.colorRes
            is DayTag.Own -> R.color.kd_tag_own
        },
    )

@Composable
fun DayTag.title(): String = when (this) {
    is DayTag.BuiltIn -> stringResource(tag.label)
    is DayTag.Own -> name
}
