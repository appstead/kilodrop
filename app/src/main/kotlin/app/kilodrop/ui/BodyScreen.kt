// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kilodrop.R
import app.kilodrop.domain.Bmi
import app.kilodrop.domain.BmiCategory
import app.kilodrop.domain.Format
import app.kilodrop.domain.Setup
import app.kilodrop.domain.Sex
import java.time.LocalDate

@Composable
fun BodyScreen(
    setup: Setup,
    currentKg: Double,
    today: LocalDate,
    onBack: () -> Unit,
    onEditProfile: () -> Unit,
    onShowCategoryOnWidget: (Boolean) -> Unit,
) {
    BackHandler(onBack = onBack)
    val profile = setup.profile
    val age = profile.age(today)
    val adult = age.years >= Bmi.ADULT_AGE
    val bmi = Bmi.value(currentKg, profile.heightCm)
    val category = Bmi.category(bmi)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = onBack) { Label("‹ " + stringResource(R.string.back), 14.sp, FontWeight.Bold) }
        Heading(stringResource(R.string.body_title), Modifier.padding(start = 8.dp))
        IconText(R.drawable.ic_pencil, colors.mint, Modifier.clickable(onClick = onEditProfile).padding(8.dp)) {
            Label(
                stringResource(
                    R.string.body_profile,
                    stringResource(if (profile.sex == Sex.MALE) R.string.male else R.string.female),
                    stringResource(R.string.age_value, age.years, age.months),
                    profile.heightCm,
                ),
                12.sp, color = colors.muted,
            )
        }
        KiloCard(Modifier.fillMaxWidth()) {
            Label(stringResource(R.string.bmi_title), 10.sp, FontWeight.ExtraBold, colors.muted)
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Heading(Format.kg(bmi), size = 40.sp)
                if (adult) Pill(stringResource(category.label), colorResource(category.colorRes))
            }
            if (adult) {
                BmiScale(bmi)
                Label(
                    stringResource(
                        R.string.bmi_journey,
                        Format.kg(Bmi.value(setup.goal.startWeightKg, profile.heightCm)),
                        Format.kg(bmi),
                        Format.kg(Bmi.value(setup.goal.targetWeightKg, profile.heightCm)),
                    ),
                    11.sp, FontWeight.Bold, colors.mint, Modifier.fillMaxWidth().padding(top = 8.dp), align = TextAlign.Center,
                )
            }
        }
        if (adult) {
            CategoryList(category)
            val healthy = Bmi.healthyWeightKg(profile.heightCm)
            val toHealthy = Bmi.toHealthyKg(currentKg, profile.heightCm)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatCard(
                    stringResource(R.string.healthy_weight),
                    stringResource(R.string.value_kg, "${Format.kg(healthy.start)}–${Format.kg(healthy.endInclusive)}"),
                    Modifier.weight(1f), colors.mint,
                )
                StatCard(
                    stringResource(R.string.to_normal),
                    if (toHealthy == 0.0) stringResource(R.string.in_normal) else stringResource(R.string.value_kg, Format.signed(toHealthy)),
                    Modifier.weight(1f), if (toHealthy == 0.0) colors.mint else colors.goal,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatCard(stringResource(R.string.body_fat), "≈ ${Bmi.bodyFatPercent(currentKg, profile.heightCm, age.years, profile.sex)}%", Modifier.weight(1f))
                StatCard(stringResource(R.string.basal), stringResource(R.string.basal_value, Bmi.basalKcal(currentKg, profile.heightCm, age.years, profile.sex)), Modifier.weight(1f))
            }
            KiloCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Label(stringResource(R.string.widget_show_category), modifier = Modifier.weight(1f).padding(end = 12.dp))
                    Switch(profile.showBmiCategoryOnWidget, onShowCategoryOnWidget)
                }
            }
        }
        Label(
            stringResource(if (adult) R.string.bmi_disclaimer else R.string.bmi_minor),
            10.sp, color = colors.muted, modifier = Modifier.fillMaxWidth().padding(8.dp), align = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun CategoryList(current: BmiCategory) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(colors.card).padding(8.dp)) {
        BmiCategory.entries.forEach {
            val on = it == current
            val color = colorResource(it.colorRes)
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .background(if (on) color.copy(alpha = 0.16f) else Color.Transparent)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(color))
                Label(
                    stringResource(it.label), 12.sp, if (on) FontWeight.ExtraBold else FontWeight.SemiBold,
                    if (on) color else colors.text, Modifier.weight(1f).padding(start = 10.dp),
                )
                Label(range(it), 11.sp, FontWeight.Bold, if (on) color else colors.muted)
            }
        }
    }
}

private fun range(category: BmiCategory): String = when (category) {
    BmiCategory.UNDERWEIGHT -> "< 18.5"
    BmiCategory.OBESITY_3 -> "≥ 40"
    else -> "${Format.kg(category.from)}–${Format.kg(category.until - 0.1)}"
}
