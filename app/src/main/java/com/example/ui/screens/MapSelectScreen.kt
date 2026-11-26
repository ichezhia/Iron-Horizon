package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.game.map.CombatCatalog
import com.example.game.model.CombatSector
import com.example.ui.theme.EmeraldIntegrity
import com.example.ui.theme.GunmetalBorder
import com.example.ui.theme.GunmetalCard
import com.example.ui.theme.GunmetalDeep
import com.example.ui.theme.GunmetalSurface
import com.example.ui.theme.MutedSteelText
import com.example.ui.theme.SandText
import com.example.ui.theme.TacticalAmber
import com.example.ui.theme.TacticalAmberBright

@Composable
fun MapSelectScreen(
    selectedSectorId: String,
    onSelectSector: (String) -> Unit,
    onDeploy: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var previewedSector by remember(selectedSectorId) {
        mutableStateOf(
            CombatCatalog.sectors.firstOrNull { it.id == selectedSectorId }
                ?: CombatCatalog.sectors.first()
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF131916), GunmetalDeep)
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 24.dp, vertical = 14.dp)
        ) {
            // Top Header Bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = GunmetalCard,
                        border = BorderStroke(1.dp, GunmetalBorder)
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back_button),
                                tint = SandText
                            )
                        }
                    }

                    Column {
                        Text(
                            text = stringResource(R.string.label_map_select_title),
                            style = MaterialTheme.typography.headlineMedium,
                            color = SandText
                        )
                        Text(
                            text = stringResource(R.string.label_map_select_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = TacticalAmber
                        )
                    }
                }

                // Active Deploy Button
                Button(
                    onClick = {
                        if (previewedSector.unlocked) {
                            onSelectSector(previewedSector.id)
                            onDeploy()
                        }
                    },
                    enabled = previewedSector.unlocked,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TacticalAmber,
                        contentColor = GunmetalDeep,
                        disabledContainerColor = GunmetalCard,
                        disabledContentColor = MutedSteelText
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("deploy_sector_button")
                ) {
                    Icon(
                        imageVector = if (previewedSector.unlocked) Icons.Filled.PlayArrow else Icons.Filled.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (previewedSector.unlocked) {
                            stringResource(R.string.btn_deploy_sector)
                        } else {
                            stringResource(R.string.label_locked)
                        },
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // 4-Sector Horizontal Landscape Grid
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                CombatCatalog.sectors.forEach { sector ->
                    val isSelected = previewedSector.id == sector.id
                    SectorCard(
                        sector = sector,
                        isSelected = isSelected,
                        onClick = {
                            previewedSector = sector
                            if (sector.unlocked) {
                                onSelectSector(sector.id)
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // Bottom Tactical Sector Intel Strip
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = GunmetalSurface,
                border = BorderStroke(
                    1.dp,
                    if (previewedSector.unlocked) TacticalAmber.copy(alpha = 0.55f) else GunmetalBorder
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(previewedSector.nameRes).uppercase(),
                            style = MaterialTheme.typography.titleMedium,
                            color = if (previewedSector.unlocked) TacticalAmberBright else SandText
                        )
                        Text(
                            text = if (previewedSector.unlocked) {
                                stringResource(previewedSector.descRes)
                            } else {
                                "${stringResource(previewedSector.descRes)} (${stringResource(R.string.locked_sector_notice, stringResource(previewedSector.nameRes))})"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MutedSteelText,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "THREAT: ${previewedSector.threatRating}",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (previewedSector.unlocked) EmeraldIntegrity else TacticalAmber
                        )
                        Text(
                            text = "GRID ${previewedSector.arenaSizeLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedSteelText
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectorCard(
    sector: CombatSector,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = when {
        isSelected && sector.unlocked -> TacticalAmber
        isSelected -> SandText.copy(alpha = 0.65f)
        else -> GunmetalBorder
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = GunmetalCard,
        border = BorderStroke(if (isSelected) 2.dp else 1.dp, borderColor),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("map_card_${sector.id}")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Image(
                painter = painterResource(id = sector.previewRes),
                contentDescription = stringResource(R.string.cd_map_preview),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(if (sector.unlocked) 1f else 0.42f)
            )

            // Gradient bottom overlay for crisp title legibility
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color(0x440D1210),
                            0.45f to Color(0x220D1210),
                            1.0f to Color(0xEE0D1210)
                        )
                    )
            )

            // Top status badge (Active vs Locked Coming Soon)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        if (sector.unlocked) EmeraldIntegrity.copy(alpha = 0.90f)
                        else GunmetalDeep.copy(alpha = 0.86f)
                    )
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Icon(
                    imageVector = if (sector.unlocked) Icons.Filled.CheckCircle else Icons.Filled.Lock,
                    contentDescription = null,
                    tint = if (sector.unlocked) GunmetalDeep else TacticalAmber,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = if (sector.unlocked) "ACTIVE" else stringResource(R.string.label_locked),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (sector.unlocked) GunmetalDeep else SandText
                )
            }

            // Bottom Sector Name & Terrain Tag
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp)
            ) {
                Text(
                    text = sector.terrainTag,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (sector.unlocked) TacticalAmberBright else MutedSteelText
                )
                Text(
                    text = stringResource(sector.nameRes),
                    style = MaterialTheme.typography.titleMedium,
                    color = SandText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
