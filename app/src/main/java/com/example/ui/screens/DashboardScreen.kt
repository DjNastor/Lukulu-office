package com.example.ui.screens

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Paid
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.LabelReferenceData
import com.example.data.TaskEntity
import com.example.data.WorkspaceProfileEntity
import com.example.ui.components.LukuluGlassCard
import com.example.ui.components.SelectablePill
import com.example.ui.components.StatusPill
import com.example.ui.components.lukuluTextFieldColors
import com.example.ui.theme.BorderLine
import com.example.ui.theme.BorderStrong
import com.example.ui.theme.CardSurfaceHigh
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.HeroOliveSurface
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.LabelGold
import com.example.ui.theme.NeonLime
import com.example.ui.theme.ObsidianBg
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.ceil

@Composable
fun DashboardScreen(
    trackCount: Int,
    openTaskCount: Int,
    openTasksPreview: List<TaskEntity>,
    profile: WorkspaceProfileEntity,
    onAddReleaseClick: () -> Unit,
    onGenerateSchedule: (orgs: List<String>, freq: String, start: String, end: String) -> Unit,
    onToggleTask: (TaskEntity) -> Unit,
    onExportIcs: () -> Unit,
    onOpenForms: () -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenReleasePlanner: () -> Unit,
    onOpenSocialDesk: () -> Unit,
    onOpenInviteFollowUp: () -> Unit,
    onOpenRoyaltiesDeals: () -> Unit,
    onOpenEcosystemHub: () -> Unit,
    onExportBackup: () -> Unit
) {
    var selectedOrgs by remember(profile.selectedOrgsCsv) {
        mutableStateOf(
            profile.selectedOrgsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
                .ifEmpty { setOf("SAMRO Work", "CAPASSO") }
        )
    }
    var frequency by remember(profile.frequency) {
        mutableStateOf(profile.frequency.ifBlank { "Daily" })
    }
    var startDate by remember(profile.sprintStartDate) {
        mutableStateOf(profile.sprintStartDate.ifBlank { "2026-11-29" })
    }
    var endDate by remember(profile.sprintEndDate) {
        mutableStateOf(profile.sprintEndDate.ifBlank { "2026-12-12" })
    }

    val plannedDays = remember(startDate, endDate, frequency) {
        val s = runCatching { LocalDate.parse(startDate) }.getOrNull()
        val e = runCatching { LocalDate.parse(endDate) }.getOrNull()
        if (s != null && e != null && !e.isBefore(s)) {
            var count = 0
            var d: LocalDate = s
            while (!d.isAfter(e) && count < 3650) {
                val wknd = d.dayOfWeek == DayOfWeek.SATURDAY || d.dayOfWeek == DayOfWeek.SUNDAY
                if (frequency != "Weekdays" || !wknd) count++
                d = d.plusDays(1)
            }
            count
        } else 0
    }
    val reviewsPerOrg = trackCount
    val activeOrgCount = selectedOrgs.size.coerceAtLeast(1)
    val plannedReviewTotal = if (openTaskCount > 0) openTaskCount else reviewsPerOrg * activeOrgCount
    val computedRate = if (plannedDays > 0) ceil(plannedReviewTotal.toDouble() / plannedDays).toInt() else profile.plannedRatePerDay

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 900.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // HERO CARD
            item {
                LukuluGlassCard(
                    containerColor = HeroOliveSurface,
                    borderColor = BorderLine
                ) {
                    Text(
                        text = "LUKULU LABEL · PHUSHI PLAN MUSIC",
                        style = MaterialTheme.typography.labelSmall,
                        color = InkMuted
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = buildAnnotatedString {
                            append("FULL AUTOMATION\n")
                            withStyle(SpanStyle(color = NeonLime)) {
                                append("HQ")
                            }
                            append(" — $trackCount TRACKS\nTO MANAGE")
                        },
                        style = MaterialTheme.typography.displayLarge,
                        color = Color.White
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        StatusPill("SHARED WORKSPACE", accentColor = Color.Black, backgroundColor = NeonLime)
                        StatusPill("Rights review", accentColor = InkMuted, backgroundColor = CardSurfaceHigh)
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onAddReleaseClick,
                            colors = ButtonDefaults.buttonColors(containerColor = NeonLime, contentColor = Color.Black),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("dashboard_add_release_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Add release", style = MaterialTheme.typography.labelLarge)
                        }
                        OutlinedButton(
                            onClick = onOpenInviteFollowUp,
                            border = BorderStroke(1.dp, BorderStrong),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = InkPrimary),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("dashboard_invites_quick_button")
                        ) {
                            Text("Invites CRM ↗", style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    HorizontalDivider(
                        color = BorderLine,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        HeroMetricCell(
                            label = "REVIEW TASKS",
                            value = openTaskCount.toString(),
                            sub = "Saved open actions",
                            valueColor = InkPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        HeroMetricCell(
                            label = "PLANNED RATE",
                            value = if (computedRate > 0) "$computedRate/d" else "—",
                            sub = "Tasks per day",
                            valueColor = NeonLime,
                            modifier = Modifier.weight(1f)
                        )
                        HeroMetricCell(
                            label = "DEADLINE",
                            value = if (endDate.isNotBlank()) endDate.takeLast(5) else "SET",
                            sub = if (plannedDays > 0) "$plannedDays days" else "Choose range",
                            valueColor = InkPrimary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // PORTRAIT MOSAIC (2x2 real bundled photography)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PortraitTile(
                            drawableRes = R.drawable.img_studio_durban,
                            caption = "STUDIO · DURBAN",
                            badgeBg = Color(0xCC111111),
                            badgeText = Color.White,
                            contentDescription = "DJ Nastor in the Durban studio",
                            modifier = Modifier.weight(1f)
                        )
                        PortraitTile(
                            drawableRes = R.drawable.img_phushi_plan,
                            caption = "PHUSHI PLAN",
                            badgeBg = NeonLime,
                            badgeText = Color.Black,
                            contentDescription = "Lukulu artist portrait",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PortraitTile(
                            drawableRes = R.drawable.img_lukulu_recordings,
                            caption = "LUKULU RECORDINGS",
                            badgeBg = Color.White,
                            badgeText = Color.Black,
                            contentDescription = "DJ Nastor portrait",
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(155.dp)
                                .clip(RoundedCornerShape(18.dp))
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_phushi_music),
                                contentDescription = "Phushi Plan Music workspace",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.45f))
                            )
                            Surface(
                                color = GlassSurface.copy(alpha = 0.85f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, BorderLine),
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(10.dp)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text("LABEL WORKSPACE", style = MaterialTheme.typography.labelSmall, color = InkMuted)
                                    Text(
                                        "Phushi Plan Music",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White
                                    )
                                    Text("RIGHTS & RELEASES", style = MaterialTheme.typography.labelSmall, color = NeonLime)
                                }
                            }
                        }
                    }
                }
            }

            // BACKLOG AUTOMATION SCHEDULER
            item {
                LukuluGlassCard {
                    Text(
                        text = "BACKLOG AUTOMATION SCHEDULER",
                        style = MaterialTheme.typography.headlineMedium,
                        color = InkPrimary
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SelectablePill(
                            label = "14-day sprint",
                            selected = plannedDays in 12..15,
                            onClick = {
                                val s = runCatching { LocalDate.parse(startDate) }.getOrElse { LocalDate.now() }
                                startDate = s.toString()
                                endDate = s.plusDays(13).toString()
                            },
                            modifier = Modifier.weight(1f)
                        )
                        SelectablePill(
                            label = "30-day plan",
                            selected = plannedDays in 28..31,
                            onClick = {
                                val s = runCatching { LocalDate.parse(startDate) }.getOrElse { LocalDate.now() }
                                startDate = s.toString()
                                endDate = s.plusDays(29).toString()
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = buildAnnotatedString {
                            append("CURRENT PLAN: ")
                            withStyle(SpanStyle(color = NeonLime, fontWeight = FontWeight.Bold)) {
                                append("$plannedReviewTotal REVIEWS")
                            }
                            append(" · $computedRate / DAY · $plannedDays DAYS")
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = InkPrimary
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "ORGANIZATIONS · CHECKBOXES",
                        style = MaterialTheme.typography.labelSmall,
                        color = InkMuted
                    )
                    Spacer(Modifier.height(8.dp))
                    LabelReferenceData.organizations.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            pair.forEach { org ->
                                val checked = org in selectedOrgs
                                Surface(
                                    color = CardSurfaceHigh,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, if (checked) NeonLime.copy(alpha = 0.6f) else BorderLine),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("org_checkbox_${org.lowercase().replace(" ", "_")}")
                                        .clickable {
                                            selectedOrgs = if (checked) selectedOrgs - org else selectedOrgs + org
                                        }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 12.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (checked) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                                            contentDescription = org,
                                            tint = if (checked) NeonLime else InkMuted,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(Modifier.size(8.dp))
                                        Text(
                                            text = org,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = InkPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    Text("FREQUENCY", style = MaterialTheme.typography.labelSmall, color = InkMuted)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Daily", "Weekdays").forEach { freq ->
                            SelectablePill(
                                label = freq,
                                selected = frequency == freq,
                                onClick = { frequency = freq },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = startDate,
                            onValueChange = { startDate = it },
                            label = { Text("Start (YYYY-MM-DD)") },
                            singleLine = true,
                            colors = lukuluTextFieldColors(),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = endDate,
                            onValueChange = { endDate = it },
                            label = { Text("End (YYYY-MM-DD)") },
                            singleLine = true,
                            colors = lukuluTextFieldColors(),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = {
                            onGenerateSchedule(selectedOrgs.toList(), frequency, startDate, endDate)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonLime, contentColor = Color.Black),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("generate_review_schedule_button")
                    ) {
                        Text(
                            text = "GENERATE REVIEW SCHEDULE →",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }

            // RIGHTS & FORM DESK
            item {
                LukuluGlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "RIGHTS & FORM DESK",
                            style = MaterialTheme.typography.headlineMedium,
                            color = InkPrimary
                        )
                        StatusPill("REVIEW REQUIRED", accentColor = LabelGold, backgroundColor = LabelGold.copy(alpha = 0.16f))
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Confirm writer shares, master ownership and registration evidence before preparing submissions.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = InkMuted
                    )
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        color = CardSurfaceHigh,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, BorderStrong),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text("PUBLISHING SPLITS", style = MaterialTheme.typography.labelSmall, color = InkMuted)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Saved splits must total 100%. Assign shares from your agreements.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = InkPrimary
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onOpenForms,
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("open_publishing_forms_button")
                        ) {
                            Text("Publishing forms →", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = onOpenForms,
                            border = BorderStroke(1.dp, NeonLime.copy(alpha = 0.5f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonLime),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Text("PRO Evidence →", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            // QUEUE PREVIEW
            item {
                LukuluGlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "QUEUE · $openTaskCount OPEN",
                            style = MaterialTheme.typography.headlineMedium,
                            color = InkPrimary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = onExportIcs,
                                border = BorderStroke(1.dp, BorderStrong),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = InkPrimary),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("dashboard_export_ics_button")
                            ) {
                                Text("Export ICS", style = MaterialTheme.typography.labelMedium)
                            }
                            Button(
                                onClick = onOpenCalendar,
                                colors = ButtonDefaults.buttonColors(containerColor = NeonLime, contentColor = Color.Black),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("open_task_queue_button")
                            ) {
                                Text("Queue →", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    openTasksPreview.take(6).forEach { task ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onToggleTask(task) }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (task.status == "Done") Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                                contentDescription = "Toggle ${task.title}",
                                tint = if (task.status == "Done") NeonLime else InkMuted,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = task.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = InkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${task.date} • ${task.owner}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = InkMuted
                                )
                            }
                            StatusPill(
                                text = task.status,
                                accentColor = if (task.status == "Open") NeonLime else LabelGold
                            )
                        }
                        HorizontalDivider(color = BorderLine)
                    }
                }
            }

            // ONE HQ. EVERY LABEL WORKFLOW.
            item {
                Text(
                    text = "ONE HQ. EVERY LABEL WORKFLOW.",
                    style = MaterialTheme.typography.headlineMedium,
                    color = InkPrimary,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            item {
                val shortcuts = listOf(
                    Triple("Release Planner", "Digital Retro • Score 62", Icons.Default.LibraryMusic) to onOpenReleasePlanner,
                    Triple("Social Desk", "IG/FB Copy Blueprints", Icons.Default.Campaign) to onOpenSocialDesk,
                    Triple("Invite Follow-Up", "Human CRM • 4d Nudge", Icons.Default.GroupAdd) to onOpenInviteFollowUp,
                    Triple("Royalties & Deals", "Content Connect • Expand", Icons.Default.Paid) to onOpenRoyaltiesDeals,
                    Triple("Contacts & OSINT", "Directory • Ecosystem", Icons.Default.Contacts) to onOpenEcosystemHub,
                    Triple("Export Backup", "JSON Snapshot (${trackCount})", Icons.Default.Settings) to onExportBackup
                )
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    shortcuts.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            pair.forEach { (meta, action) ->
                                Surface(
                                    color = GlassSurface,
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, BorderLine),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("workflow_${meta.first.lowercase().replace(" ", "_")}")
                                        .clickable(onClick = action)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Surface(
                                            color = CardSurfaceHigh,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.size(38.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = meta.third,
                                                    contentDescription = meta.first,
                                                    tint = NeonLime,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = meta.first,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = InkPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = meta.second,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = InkMuted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                            contentDescription = null,
                                            tint = InkMuted,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "LUKULU FULL AUTOMATION HQ",
                        style = MaterialTheme.typography.labelSmall,
                        color = InkMuted
                    )
                    Text(
                        text = "Dark 0a0a0a · Neon C6FF00",
                        style = MaterialTheme.typography.labelSmall,
                        color = NeonLime
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroMetricCell(
    label: String,
    value: String,
    sub: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = InkMuted, maxLines = 1)
        Spacer(Modifier.height(4.dp))
        Text(text = value, style = MaterialTheme.typography.headlineLarge, color = valueColor, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(text = sub, style = MaterialTheme.typography.labelSmall, color = InkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun PortraitTile(
    @DrawableRes drawableRes: Int,
    caption: String,
    badgeBg: Color,
    badgeText: Color,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(155.dp)
            .clip(RoundedCornerShape(18.dp))
    ) {
        Image(
            painter = painterResource(id = drawableRes),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f))
                    )
                )
        )
        Surface(
            color = badgeBg,
            shape = RoundedCornerShape(4.dp),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(10.dp)
        ) {
            Text(
                text = caption,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = badgeText,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}
