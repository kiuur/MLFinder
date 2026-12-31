package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.remote.MatchCampScore
import com.example.data.remote.MatchDetailItem
import com.example.data.remote.MatchHistoryInfo
import com.example.data.remote.MatchPlayerBrief
import com.example.data.remote.MatchPlayerDetail
import com.example.data.remote.MatchRankChange
import com.example.data.remote.MatchSummaryItem
import com.example.ui.theme.MonoLabelStyle
import java.util.Locale

private const val INITIAL_VISIBLE_MATCHES = 5

private data class ResolvedRankChange(
    val before: Int?,
    val after: Int?,
    val diff: Int,
)

/**
 * Normalizes rank point changes against the match outcome.
 * The upstream API returns newest-first pairs with `old` and `new` swapped
 * (causing wins to report negative diff and losses to report positive diff).
 * When the sign contradicts the outcome we invert it and swap before/after;
 * if the API ever returns properly signed values we preserve them as-is.
 */
private fun resolveRankChange(rankChange: MatchRankChange?, isWin: Boolean): ResolvedRankChange? {
    if (rankChange == null) return null
    val rawDiff = rankChange.diff ?: if (rankChange.old != null && rankChange.new != null) {
        rankChange.new - rankChange.old
    } else {
        return null
    }
    if (rawDiff == 0) {
        return ResolvedRankChange(before = rankChange.old, after = rankChange.new, diff = 0)
    }
    val isInverted = (isWin && rawDiff < 0) || (!isWin && rawDiff > 0)
    return if (isInverted) {
        ResolvedRankChange(before = rankChange.new, after = rankChange.old, diff = -rawDiff)
    } else {
        ResolvedRankChange(before = rankChange.old, after = rankChange.new, diff = rawDiff)
    }
}

@Composable
fun MatchHistorySection(
    matchHistory: MatchHistoryInfo,
    playerNickname: String,
    onShowToast: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    var selectedDetail by remember { mutableStateOf<MatchDetailItem?>(null) }
    var showAllMatches by remember(matchHistory.summary) { mutableStateOf(false) }

    val detailsById = remember(matchHistory.details) {
        matchHistory.details
            .filter { !it.battleId.isNullOrBlank() }
            .associateBy { it.battleId.orEmpty() }
    }

    val wins = remember(matchHistory.summary) { matchHistory.summary.count { it.isWin } }
    val total = matchHistory.summary.size
    val losses = (total - wins).coerceAtLeast(0)
    val winRate = if (total > 0) (wins * 100f / total) else 0f

    val visibleMatches = remember(matchHistory.summary, showAllMatches) {
        if (showAllMatches || matchHistory.summary.size <= INITIAL_VISIBLE_MATCHES) {
            matchHistory.summary
        } else {
            matchHistory.summary.take(INITIAL_VISIBLE_MATCHES)
        }
    }

    selectedDetail?.let { detail ->
        MatchDetailBottomSheet(
            detail = detail,
            playerNickname = playerNickname,
            onDismiss = { selectedDetail = null },
            onShowToast = onShowToast,
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("match_history_section"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Section Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                PixelIconBadge(
                    icon = Icons.Rounded.SportsEsports,
                    containerColor = cs.primaryContainer,
                    contentColor = cs.onPrimaryContainer,
                )
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = "Riwayat Match",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = cs.onSurface,
                        maxLines = 1,
                    )
                    Text(
                        text = if (total > 0) "$total pertandingan terakhir" else "Data pertandingan akun",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }

            val privacyText = matchHistory.privacyStatus?.takeIf { it.isNotBlank() }
                ?: if (matchHistory.isHidden) "Disembunyikan" else "Publik"
            Surface(
                shape = CircleShape,
                color = if (matchHistory.isHidden) cs.errorContainer else cs.secondaryContainer,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Icon(
                        imageVector = if (matchHistory.isHidden) Icons.Rounded.Lock else Icons.Rounded.Public,
                        contentDescription = null,
                        tint = if (matchHistory.isHidden) cs.onErrorContainer else cs.onSecondaryContainer,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = privacyText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (matchHistory.isHidden) cs.onErrorContainer else cs.onSecondaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        if (matchHistory.isHidden || matchHistory.summary.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = cs.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .testTag("match_history_empty"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = if (matchHistory.isHidden) Icons.Rounded.Lock else Icons.Rounded.History,
                        contentDescription = null,
                        tint = cs.onSurfaceVariant,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = matchHistory.resultNote?.takeIf { it.isNotBlank() }
                            ?: if (matchHistory.isHidden) {
                                "Riwayat pertandingan disembunyikan oleh pemain."
                            } else {
                                "Belum ada data riwayat match terbaru."
                            },
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                }
            }
            return@Column
        }

        // Clean Winrate Bar Summary Card
        MatchWinrateSummaryCard(
            total = total,
            wins = wins,
            losses = losses,
            winRate = winRate,
            modifier = Modifier.padding(horizontal = 16.dp),
        )

        // Match Summary Cards
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            visibleMatches.forEachIndexed { idx, item ->
                val detail = item.battleId?.let { detailsById[it] }
                    ?: matchHistory.details.getOrNull(idx)?.takeIf {
                        it.battleId.isNullOrBlank() || it.battleId == item.battleId
                    }
                MatchSummaryCard(
                    item = item,
                    hasDetail = detail != null,
                    onClick = {
                        if (detail != null) {
                            selectedDetail = detail
                        } else {
                            onShowToast("Detail match tidak tersedia untuk pertandingan ini")
                        }
                    },
                )
            }

            if (matchHistory.summary.size > INITIAL_VISIBLE_MATCHES) {
                FilledTonalButton(
                    onClick = { showAllMatches = !showAllMatches },
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("match_history_toggle_all"),
                ) {
                    Text(
                        text = if (showAllMatches) {
                            "Tampilkan lebih sedikit"
                        } else {
                            "Lihat semua (${matchHistory.summary.size} match)"
                        },
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun MatchWinrateSummaryCard(
    total: Int,
    wins: Int,
    losses: Int,
    winRate: Float,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val winFraction = if (total > 0) (wins.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = cs.surfaceContainerLow,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, cs.outlineVariant.copy(alpha = 0.35f), RoundedCornerShape(22.dp)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "${String.format(Locale.US, "%.0f", winRate)}% Win Rate",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = cs.onSurface,
                    )
                    Text(
                        text = "Dari $total match terakhir",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant,
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(shape = CircleShape, color = cs.primaryContainer) {
                        Text(
                            text = "${wins}W",
                            style = MonoLabelStyle.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = cs.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                    Surface(shape = CircleShape, color = cs.errorContainer) {
                        Text(
                            text = "${losses}L",
                            style = MonoLabelStyle.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = cs.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            // Segmented Win vs Loss proportion track
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(cs.surfaceContainerHighest),
            ) {
                if (wins > 0) {
                    Box(
                        modifier = Modifier
                            .weight(winFraction.coerceAtLeast(0.04f))
                            .fillMaxHeight()
                            .background(cs.primary),
                    )
                }
                if (wins > 0 && losses > 0) {
                    Spacer(modifier = Modifier.width(3.dp))
                }
                if (losses > 0) {
                    Box(
                        modifier = Modifier
                            .weight((1f - winFraction).coerceAtLeast(0.04f))
                            .fillMaxHeight()
                            .background(cs.error),
                    )
                }
            }
        }
    }
}

@Composable
private fun MatchSummaryCard(
    item: MatchSummaryItem,
    hasDetail: Boolean,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val accentBg = if (item.isWin) cs.primaryContainer else cs.errorContainer
    val accentFg = if (item.isWin) cs.onPrimaryContainer else cs.onErrorContainer
    val accentColor = if (item.isWin) cs.primary else cs.error
    val outcomeLabel = item.result?.takeIf { it.isNotBlank() } ?: if (item.isWin) "MENANG" else "KALAH"
    val resolvedRank = remember(item.rankChange, item.isWin) {
        resolveRankChange(item.rankChange, item.isWin)
    }
    val heroName = item.hero?.takeIf { it.isNotBlank() } ?: "Hero"
    val shortDate = item.matchTime?.takeIf { it.length >= 16 }?.substring(5, 16)
    val shape = RoundedCornerShape(20.dp)

    Surface(
        shape = shape,
        color = cs.surfaceContainerLow,
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, cs.outlineVariant.copy(alpha = 0.35f), shape)
            .clip(shape)
            .clickable(onClick = onClick)
            .testTag("match_card_${item.battleId ?: item.number}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 76.dp)
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Left Win/Lose Icon Badge (trophy for win, gamepad for loss)
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(accentBg)
                    .border(1.dp, accentColor.copy(alpha = 0.35f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (item.isWin) Icons.Rounded.EmojiEvents else Icons.Rounded.SportsEsports,
                    contentDescription = outcomeLabel,
                    tint = accentFg,
                    modifier = Modifier.size(22.dp),
                )
            }

            // Center: Hero + Medal, Metadata line
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = heroName,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    item.medal?.takeIf { it.isNotBlank() }?.let { medal ->
                        MedalPill(medal = medal)
                    }
                }

                val metaParts = buildList {
                    add(outcomeLabel)
                    item.mode?.takeIf { it.isNotBlank() }?.let { add(it) }
                    item.duration?.takeIf { it.isNotBlank() }?.let { add(it) }
                }
                Text(
                    text = metaParts.joinToString(" • "),
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                if (!shortDate.isNullOrBlank()) {
                    Text(
                        text = shortDate,
                        style = MonoLabelStyle.copy(
                            fontSize = 10.sp,
                            fontFeatureSettings = "tnum",
                        ),
                        color = cs.onSurfaceVariant.copy(alpha = 0.78f),
                        maxLines = 1,
                    )
                }
            }

            // Right: Crisp KDA + Corrected Rank Delta
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = item.kda?.ifBlank { "-/-/-" } ?: "-/-/-",
                    style = MonoLabelStyle.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = cs.onSurface,
                    maxLines = 1,
                )
                resolvedRank?.takeIf { it.diff != 0 }?.let { rc ->
                    RankDiffPill(diff = rc.diff)
                }
            }

            if (hasDetail) {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = "Lihat detail match",
                    tint = cs.onSurfaceVariant.copy(alpha = 0.75f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun MedalPill(medal: String) {
    val cs = MaterialTheme.colorScheme
    val upper = medal.uppercase(Locale.US)
    val (bg, fg) = when {
        upper.contains("MVP") -> cs.tertiaryContainer to cs.onTertiaryContainer
        upper.contains("GOLD") -> cs.primaryContainer to cs.onPrimaryContainer
        upper.contains("SILVER") -> cs.secondaryContainer to cs.onSecondaryContainer
        else -> cs.surfaceContainerHighest to cs.onSurfaceVariant
    }
    Surface(
        shape = CircleShape,
        color = bg,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        ) {
            if (upper.contains("MVP")) {
                Icon(
                    imageVector = Icons.Rounded.EmojiEvents,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(10.dp),
                )
            }
            Text(
                text = medal,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp,
                ),
                color = fg,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun RankDiffPill(diff: Int) {
    val cs = MaterialTheme.colorScheme
    val positive = diff > 0
    val bg = if (positive) cs.primaryContainer else cs.errorContainer
    val fg = if (positive) cs.onPrimaryContainer else cs.onErrorContainer
    Surface(
        shape = CircleShape,
        color = bg,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
        ) {
            Icon(
                imageVector = if (positive) Icons.Rounded.TrendingUp else Icons.Rounded.TrendingDown,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(11.dp),
            )
            Text(
                text = if (positive) "+$diff" else "$diff",
                style = MonoLabelStyle.copy(
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFeatureSettings = "tnum",
                ),
                color = fg,
                maxLines = 1,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MatchDetailBottomSheet(
    detail: MatchDetailItem,
    playerNickname: String,
    onDismiss: () -> Unit,
    onShowToast: (String) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val result = detail.result
    val isWin = result?.isWin ?: detail.self?.isWin ?: false
    val yourCamp = result?.yourCamp ?: 1
    val yourScore = if (yourCamp == 2) result?.teamScore?.camp2 else result?.teamScore?.camp1
    val enemyScore = if (yourCamp == 2) result?.teamScore?.camp1 else result?.teamScore?.camp2
    val yourTeam = if (yourCamp == 2) detail.team2 else detail.team1
    val enemyTeam = if (yourCamp == 2) detail.team1 else detail.team2
    val resolvedRank = remember(detail.rankChange, isWin) {
        resolveRankChange(detail.rankChange, isWin)
    }

    var selectedTeamIndex by remember(detail.battleId) { mutableIntStateOf(0) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = cs.surfaceContainerLow,
        modifier = Modifier.testTag("match_detail_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Outcome Banner with normalized rating change
            OutcomeBannerCard(
                outcome = result?.outcome ?: if (isWin) "MENANG" else "KALAH",
                isWin = isWin,
                mode = detail.mode,
                duration = detail.duration,
                matchTime = detail.matchTime,
                resolvedRank = resolvedRank,
            )

            // Team Score Comparison with aligned tabular values
            if (yourScore != null && enemyScore != null) {
                TeamComparisonCard(
                    yourScore = yourScore,
                    enemyScore = enemyScore,
                )
            }

            // MVP Spotlight
            result?.mvp?.let { mvp ->
                MvpSpotlightCard(mvp = mvp)
            }

            // Highlighted Self Stats
            detail.self?.let { selfPlayer ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PixelSectionLabel("Statistik $playerNickname")
                    PlayerDetailRowCard(
                        player = selfPlayer,
                        emphasizeSelf = true,
                    )
                }
            }

            // Team Roster Switcher
            if (yourTeam.isNotEmpty() || enemyTeam.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PixelSectionLabel("Susunan Pemain")
                    QsConnectedButtonGroup(
                        options = listOf(
                            QsGroupOption(0, "Tim Kamu (${yourTeam.size})", testTag = "match_tab_your_team"),
                            QsGroupOption(1, "Tim Lawan (${enemyTeam.size})", testTag = "match_tab_enemy_team"),
                        ),
                        selected = selectedTeamIndex,
                        onSelect = { selectedTeamIndex = it },
                    )
                    val shownPlayers = if (selectedTeamIndex == 0) yourTeam else enemyTeam
                    if (shownPlayers.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = cs.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "Data tim tidak tersedia.",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                                modifier = Modifier.padding(14.dp),
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            shownPlayers.forEach { player ->
                                PlayerDetailRowCard(
                                    player = player,
                                    emphasizeSelf = player.isSelf,
                                )
                            }
                        }
                    }
                }
            }

            // Battle ID Copy Footer
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                detail.battleId?.takeIf { it.isNotBlank() }?.let { bid ->
                    Surface(
                        onClick = {
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cb?.setPrimaryClip(ClipData.newPlainText("Battle ID", bid))
                            onShowToast("Battle ID disalin")
                        },
                        shape = CircleShape,
                        color = cs.surfaceContainerHigh,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("match_copy_battle_id"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 14.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = "Salin Battle ID",
                                tint = cs.primary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "ID: ${bid.takeLast(8)}",
                                style = MonoLabelStyle.copy(fontFeatureSettings = "tnum"),
                                color = cs.onSurface,
                            )
                        }
                    }
                } ?: Spacer(modifier = Modifier.width(8.dp))

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("match_detail_close_btn"),
                ) {
                    Text("Tutup")
                }
            }
        }
    }
}

@Composable
private fun OutcomeBannerCard(
    outcome: String,
    isWin: Boolean,
    mode: String?,
    duration: String?,
    matchTime: String?,
    resolvedRank: ResolvedRankChange?,
) {
    val cs = MaterialTheme.colorScheme
    val container = if (isWin) cs.primaryContainer else cs.errorContainer
    val onContainer = if (isWin) cs.onPrimaryContainer else cs.onErrorContainer

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = container,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(expressiveCookieShape())
                            .background(onContainer.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (isWin) Icons.Rounded.EmojiEvents else Icons.Rounded.SportsEsports,
                            contentDescription = null,
                            tint = onContainer,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Column {
                        Text(
                            text = outcome,
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = onContainer,
                        )
                        Text(
                            text = mode?.ifBlank { "Match" } ?: "Match",
                            style = MaterialTheme.typography.labelMedium,
                            color = onContainer.copy(alpha = 0.85f),
                        )
                    }
                }

                resolvedRank?.takeIf { it.diff != 0 }?.let { rc ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = onContainer.copy(alpha = 0.14f),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.End,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = if (rc.diff > 0) "+${rc.diff} Poin" else "${rc.diff} Poin",
                                style = MonoLabelStyle.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = onContainer,
                            )
                            if (rc.before != null && rc.after != null) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Text(
                                        text = formatCount(rc.before),
                                        style = MonoLabelStyle.copy(
                                            fontSize = 10.sp,
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = onContainer.copy(alpha = 0.8f),
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                        contentDescription = null,
                                        tint = onContainer.copy(alpha = 0.75f),
                                        modifier = Modifier.size(10.dp),
                                    )
                                    Text(
                                        text = formatCount(rc.after),
                                        style = MonoLabelStyle.copy(
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = onContainer,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!duration.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Rounded.Timer, contentDescription = null, tint = onContainer.copy(0.85f), modifier = Modifier.size(14.dp))
                        Text(duration, style = MaterialTheme.typography.labelSmall, color = onContainer.copy(0.92f))
                    }
                }
                if (!matchTime.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Rounded.Schedule, contentDescription = null, tint = onContainer.copy(0.85f), modifier = Modifier.size(14.dp))
                        Text(
                            text = matchTime,
                            style = MonoLabelStyle.copy(fontSize = 11.sp, fontFeatureSettings = "tnum"),
                            color = onContainer.copy(0.92f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TeamComparisonCard(
    yourScore: MatchCampScore,
    enemyScore: MatchCampScore,
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = cs.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, cs.outlineVariant.copy(alpha = 0.35f), RoundedCornerShape(22.dp)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header Kill Scoreboard
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "TIM KAMU",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = cs.primary,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Start,
                )
                Surface(
                    shape = CircleShape,
                    color = cs.surfaceContainerHigh,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = yourScore.kills.toString(),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = cs.primary,
                        )
                        Text(
                            text = "VS",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = cs.onSurfaceVariant,
                        )
                        Text(
                            text = enemyScore.kills.toString(),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = cs.error,
                        )
                    }
                }
                Text(
                    text = "TIM LAWAN",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = cs.error,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.End,
                )
            }

            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.25f))

            ComparisonBarRow(
                label = "Gold",
                leftText = yourScore.goldFormatted ?: formatCount(yourScore.gold.toInt()),
                rightText = enemyScore.goldFormatted ?: formatCount(enemyScore.gold.toInt()),
                leftValue = yourScore.gold.toFloat(),
                rightValue = enemyScore.gold.toFloat(),
            )
            ComparisonBarRow(
                label = "Damage",
                leftText = yourScore.damageFormatted ?: formatCount(yourScore.damage.toInt()),
                rightText = enemyScore.damageFormatted ?: formatCount(enemyScore.damage.toInt()),
                leftValue = yourScore.damage.toFloat(),
                rightValue = enemyScore.damage.toFloat(),
            )
            ComparisonBarRow(
                label = "Diterima",
                leftText = yourScore.damageTakenFormatted ?: formatCount(yourScore.damageTaken.toInt()),
                rightText = enemyScore.damageTakenFormatted ?: formatCount(enemyScore.damageTaken.toInt()),
                leftValue = yourScore.damageTaken.toFloat(),
                rightValue = enemyScore.damageTaken.toFloat(),
            )
            ComparisonBarRow(
                label = "Turret",
                leftText = formatCount(yourScore.towerDamage.toInt()),
                rightText = formatCount(enemyScore.towerDamage.toInt()),
                leftValue = yourScore.towerDamage.toFloat(),
                rightValue = enemyScore.towerDamage.toFloat(),
            )
        }
    }
}

@Composable
private fun ComparisonBarRow(
    label: String,
    leftText: String,
    rightText: String,
    leftValue: Float,
    rightValue: Float,
) {
    val cs = MaterialTheme.colorScheme
    val total = (leftValue + rightValue).coerceAtLeast(1f)
    val leftRatio = (leftValue / total).coerceIn(0.05f, 0.95f)

    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = leftText,
                style = MonoLabelStyle.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                ),
                color = cs.primary,
                textAlign = TextAlign.Start,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = cs.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.width(72.dp),
            )
            Text(
                text = rightText,
                style = MonoLabelStyle.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                ),
                color = cs.error,
                textAlign = TextAlign.End,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape)
                .background(cs.surfaceContainerHighest),
        ) {
            Box(
                modifier = Modifier
                    .weight(leftRatio)
                    .fillMaxHeight()
                    .background(cs.primary),
            )
            Spacer(modifier = Modifier.width(2.dp))
            Box(
                modifier = Modifier
                    .weight(1f - leftRatio)
                    .fillMaxHeight()
                    .background(cs.error),
            )
        }
    }
}

@Composable
private fun MvpSpotlightCard(mvp: MatchPlayerBrief) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = cs.tertiaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(cs.onTertiaryContainer.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Star,
                    contentDescription = "MVP",
                    tint = cs.onTertiaryContainer,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "MVP • ${mvp.nickname ?: "Pemain"}",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = cs.onTertiaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = buildString {
                        append(mvp.hero ?: "Hero")
                        mvp.damageFormatted?.takeIf { it.isNotBlank() }?.let { append(" • DMG $it") }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onTertiaryContainer.copy(alpha = 0.85f),
                    maxLines = 1,
                )
            }
            mvp.kda?.takeIf { it.isNotBlank() }?.let { kda ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = cs.onTertiaryContainer.copy(alpha = 0.14f),
                ) {
                    Text(
                        text = kda,
                        style = MonoLabelStyle.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = cs.onTertiaryContainer,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlayerDetailRowCard(
    player: MatchPlayerDetail,
    emphasizeSelf: Boolean,
) {
    val cs = MaterialTheme.colorScheme
    val cardColor = when {
        emphasizeSelf -> cs.primaryContainer.copy(alpha = 0.34f)
        player.isMvp -> cs.tertiaryContainer.copy(alpha = 0.32f)
        else -> cs.surfaceContainer
    }
    val borderColor = when {
        emphasizeSelf -> cs.primary.copy(alpha = 0.55f)
        player.isMvp -> cs.tertiary.copy(alpha = 0.45f)
        else -> cs.outlineVariant.copy(alpha = 0.28f)
    }
    val heroName = player.hero?.takeIf { it.isNotBlank() } ?: "Hero"
    val kdaText = player.kda?.text ?: player.kda?.let { "${it.kills}/${it.deaths}/${it.assists}" } ?: "-"
    val kdaRatioText = player.kda?.ratio?.let { String.format(Locale.US, "%.1f", it) }
    var expanded by remember(player.nickname, player.hero, player.level) { mutableStateOf(false) }
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        label = "player_expand_chevron",
    )
    val shape = RoundedCornerShape(18.dp)

    Surface(
        shape = shape,
        color = cardColor,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, borderColor, shape)
            .clip(shape)
            .clickable { expanded = !expanded }
            .testTag("player_detail_card_${player.nickname ?: heroName}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            // Compact Header (always visible): Avatar + Nickname + Hero + Level + Expand Chevron
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                emphasizeSelf -> cs.primary
                                player.isMvp -> cs.tertiary
                                else -> cs.surfaceContainerHigh
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = when {
                            player.isMvp -> Icons.Rounded.Star
                            emphasizeSelf -> Icons.Rounded.SportsEsports
                            else -> Icons.Rounded.Person
                        },
                        contentDescription = null,
                        tint = when {
                            emphasizeSelf -> cs.onPrimary
                            player.isMvp -> cs.onTertiary
                            else -> cs.onSurfaceVariant
                        },
                        modifier = Modifier.size(18.dp),
                    )
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = player.nickname?.ifBlank { "Pemain" } ?: "Pemain",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (emphasizeSelf) {
                            Surface(shape = CircleShape, color = cs.primary) {
                                Text(
                                    text = "KAMU",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                    ),
                                    color = cs.onPrimary,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                )
                            }
                        }
                    }
                    Text(
                        text = buildString {
                            append(heroName)
                            if (player.level > 0) append(" • Lv.${player.level}")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = if (expanded) "Tutup statistik" else "Lihat statistik",
                    tint = cs.onSurfaceVariant,
                    modifier = Modifier
                        .size(20.dp)
                        .rotate(chevronRotation),
                )
            }

            // Expandable Statistics Content
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.25f))

                    // KDA, Ratio, Medal & Spell summary
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = kdaText,
                                style = MonoLabelStyle.copy(
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = cs.onSurface,
                                maxLines = 1,
                            )
                            val subInfo = buildList {
                                kdaRatioText?.let { add("KDA $it") }
                                player.battleSpell?.takeIf { it.isNotBlank() }?.let { add(it) }
                            }
                            if (subInfo.isNotEmpty()) {
                                Text(
                                    text = subInfo.joinToString(" • "),
                                    style = MonoLabelStyle.copy(
                                        fontSize = 10.sp,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = cs.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                        player.medal?.takeIf { it.isNotBlank() }?.let { medal ->
                            MedalPill(medal = medal)
                        }
                    }

                    // Compact Vertical Metrics List (Gold, Damage, Diterima, Turret)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = cs.surfaceContainerLow.copy(alpha = 0.78f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(0.5.dp, cs.outlineVariant.copy(alpha = 0.3f), RoundedCornerShape(12.dp)),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            CompactStatRow(
                                icon = Icons.Rounded.MonetizationOn,
                                label = "Gold",
                                value = player.goldFormatted ?: formatCount(player.gold.toInt()),
                                iconTint = cs.tertiary,
                            )
                            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.22f))
                            CompactStatRow(
                                icon = Icons.Rounded.Whatshot,
                                label = "Damage",
                                value = player.damageFormatted ?: formatCount(player.damage.toInt()),
                                iconTint = cs.error,
                            )
                            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.22f))
                            CompactStatRow(
                                icon = Icons.Rounded.Shield,
                                label = "Diterima",
                                value = player.damageTakenFormatted ?: formatCount(player.damageTaken.toInt()),
                                iconTint = cs.secondary,
                            )
                            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.22f))
                            CompactStatRow(
                                icon = Icons.Rounded.Security,
                                label = "Turret",
                                value = formatCount(player.towerDamage.toInt()),
                                iconTint = cs.primary,
                            )
                        }
                    }

                    // Team Contribution Mini Progress Bars
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ShareBarMetric(
                            label = "DMG",
                            percent = player.damageShare,
                            barColor = cs.error,
                            modifier = Modifier.weight(1f),
                        )
                        ShareBarMetric(
                            label = "Gold",
                            percent = player.goldShare,
                            barColor = cs.tertiary,
                            modifier = Modifier.weight(1f),
                        )
                        ShareBarMetric(
                            label = "KP",
                            percent = player.killParticipation,
                            barColor = cs.primary,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    // Item build chips
                    if (player.items.isNotEmpty()) {
                        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.25f))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            player.items.forEach { itemName ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = cs.surfaceContainerHigh,
                                    modifier = Modifier.border(
                                        0.5.dp,
                                        cs.outlineVariant.copy(alpha = 0.35f),
                                        RoundedCornerShape(8.dp),
                                    ),
                                ) {
                                    Text(
                                        text = itemName,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = cs.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactStatRow(
    icon: ImageVector,
    label: String,
    value: String,
    iconTint: Color,
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant,
                maxLines = 1,
            )
        }
        Text(
            text = value,
            style = MonoLabelStyle.copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
            ),
            color = cs.onSurface,
            textAlign = TextAlign.End,
            maxLines = 1,
        )
    }
}

@Composable
private fun ShareBarMetric(
    label: String,
    percent: Double,
    barColor: Color,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val clampedFraction = (percent / 100.0).toFloat().coerceIn(0f, 1f)

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = cs.onSurfaceVariant,
                maxLines = 1,
            )
            Text(
                text = formatPct(percent),
                style = MonoLabelStyle.copy(
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                ),
                color = cs.onSurface,
                maxLines = 1,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(CircleShape)
                .background(cs.surfaceContainerHighest),
        ) {
            if (clampedFraction > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(clampedFraction)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(barColor),
                )
            }
        }
    }
}

private fun formatPct(value: Double): String {
    return if (value % 1.0 == 0.0) "${value.toInt()}%" else "${String.format(Locale.US, "%.1f", value)}%"
}
