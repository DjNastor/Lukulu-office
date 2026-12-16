package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.LabelReferenceData
import com.example.data.WorkspaceProfileEntity
import com.example.ui.components.LukuluGlassCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.BorderLine
import com.example.ui.theme.BorderStrong
import com.example.ui.theme.CardSurfaceHigh
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.LabelGold
import com.example.ui.theme.NeonLime
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SuccessGreen

@Composable
fun EcosystemHubScreen(
    profile: WorkspaceProfileEntity,
    trackCount: Int,
    openTaskCount: Int,
    onToggleAutoCreate: (Boolean) -> Unit,
    onExportBackup: () -> Unit,
    onImportBackupClick: () -> Unit
) {
    var selectedNodeId by remember { mutableStateOf("lukulu-office") }
    val selectedNode = LabelReferenceData.ecosystemNodes.firstOrNull { it.id == selectedNodeId }
        ?: LabelReferenceData.ecosystemNodes.first()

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
            // AUTOMATION CENTER & BACKUP CONTROLS
            item {
                LukuluGlassCard {
                    Text("AUTOMATION CENTER & BACKUP", style = MaterialTheme.typography.headlineMedium, color = InkPrimary)
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-create missing metadata tasks", style = MaterialTheme.typography.bodyLarge, color = InkPrimary)
                            Text("Automatically generate review tasks when new tracks lack ISRC, UPC, or genre.", style = MaterialTheme.typography.labelSmall, color = InkMuted)
                        }
                        Switch(
                            checked = profile.autoCreate,
                            onCheckedChange = onToggleAutoCreate,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.Black,
                                checkedTrackColor = NeonLime
                            ),
                            modifier = Modifier.testTag("auto_create_switch")
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Active store: $trackCount tracks • $openTaskCount open tasks",
                        style = MaterialTheme.typography.labelSmall,
                        color = NeonLime
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onExportBackup,
                            colors = ButtonDefaults.buttonColors(containerColor = NeonLime, contentColor = Color.Black),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("ecosystem_export_backup_button")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Export JSON")
                        }
                        OutlinedButton(
                            onClick = onImportBackupClick,
                            border = BorderStroke(1.dp, BorderStrong),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = InkPrimary),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("ecosystem_import_backup_button")
                        ) {
                            Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Restore JSON")
                        }
                    }
                }
            }

            // CONTACTS, CONTRACTS & BOOKINGS DIRECTORY
            item {
                LukuluGlassCard {
                    Text("CONTACTS, CONTRACTS & BOOKINGS", style = MaterialTheme.typography.headlineMedium, color = InkPrimary)
                    Spacer(Modifier.height(10.dp))
                    LabelReferenceData.contacts.forEach { contact ->
                        Surface(
                            color = CardSurfaceHigh,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, BorderLine),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(contact.name, style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                                    StatusPill(contact.category, accentColor = LabelGold)
                                }
                                Text(contact.role, style = MaterialTheme.typography.labelSmall, color = NeonLime)
                                Spacer(Modifier.height(2.dp))
                                Text(contact.detail, style = MaterialTheme.typography.bodyMedium, color = InkMuted)
                            }
                        }
                    }
                }
            }

            // ECOSYSTEM TOPOLOGY & OSINT EXPLORER
            item {
                LukuluGlassCard {
                    Text("LUKULU ECOSYSTEM & OSINT STACK", style = MaterialTheme.typography.headlineMedium, color = InkPrimary)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Tap any node to inspect verified identifiers, workflows, and cross-domain anchors.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = InkMuted
                    )
                    Spacer(Modifier.height(12.dp))

                    LabelReferenceData.ecosystemNodes.forEach { node ->
                        val selected = node.id == selectedNodeId
                        Surface(
                            color = if (selected) NeonLime.copy(alpha = 0.12f) else CardSurfaceHigh,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, if (selected) NeonLime else BorderLine),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .clickable { selectedNodeId = node.id }
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(node.tier, style = MaterialTheme.typography.labelSmall, color = SuccessGreen)
                                Text(node.title, style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                                Text(node.subtitle, style = MaterialTheme.typography.labelSmall, color = InkMuted)
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Surface(
                        color = CardSurfaceHigh,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, BorderStrong),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("SELECTED DOSSIER", style = MaterialTheme.typography.labelSmall, color = NeonLime)
                            Text(selectedNode.title, style = MaterialTheme.typography.titleLarge, color = InkPrimary)
                            Text(selectedNode.role, style = MaterialTheme.typography.bodyMedium, color = InkPrimary)
                            selectedNode.signals.forEach { sig ->
                                Text("• $sig", style = MaterialTheme.typography.bodyMedium, color = InkMuted)
                            }
                            Text("Anchors: ${selectedNode.anchors}", style = MaterialTheme.typography.labelSmall, color = LabelGold)
                        }
                    }
                }
            }
        }
    }
}
