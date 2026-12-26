package com.cookieaistudio.app.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cookieaistudio.app.core.Presets
import com.cookieaistudio.app.core.SiteSession

/**
 * Simple warm-dark Providers hub matching the screenshot's dashboard aesthetic.
 * Groups cookie accounts under each provider (Veo AI Free, Custom sites, OpenAI/Local API),
 * ordered by Priority for automatic failover.
 */
@Composable
fun ProvidersScreen(
    uiState: AppUiState,
    onOpenAddModal: (template: SiteSession, editExisting: SiteSession?) -> Unit,
    onSelectAndOpenTools: (SiteSession) -> Unit,
    onSelectAndOpenCreate: (SiteSession) -> Unit,
    onCheckAccount: (String) -> Unit,
    onToggleEnabled: (String) -> Unit,
    onDeleteAccount: (String) -> Unit,
    onWipeAll: () -> Unit
) {
    val grouped = uiState.sessions.groupBy { it.providerKey }.entries.toList()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(Modifier.height(6.dp)) }

        // Quick Add buttons
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { onOpenAddModal(Presets.veoAiFreeTemplate(), null) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentPeach,
                        contentColor = AccentPeachText
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1.25f)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Veo AI Cookie", fontWeight = FontWeight.Bold, maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        onOpenAddModal(
                            Presets.customWebTemplate(
                                title = "Custom AI Site",
                                baseUrl = "https://"
                            ),
                            null
                        )
                    },
                    border = BorderStroke(1.dp, BorderSubtle),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Any Site", color = TextPrimary, maxLines = 1)
                }
            }
        }

        // Clean hint card
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceElevated)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Shield, contentDescription = null, tint = AccentGreen, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    "Cookies stay AES-256 encrypted on this phone. Clean View filters third-party ad popups in Web Tools.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }

        // Provider cards with Priority-sorted cookie accounts
        items(grouped, key = { it.key }) { (_, accounts) ->
            val sorted = accounts.sortedWith(compareBy<SiteSession> { it.priority }.thenBy { it.name.lowercase() })
            val primary = sorted.first()
            val isActiveGroup = uiState.activeSession?.providerKey == primary.providerKey

            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                border = BorderStroke(1.dp, if (isActiveGroup) AccentPeach.copy(alpha = 0.7f) else BorderSubtle),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(AccentPeach.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                primary.effectiveProviderTitle.take(1).uppercase(),
                                color = AccentPeach,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                primary.effectiveProviderTitle,
                                color = TextPrimary,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "${primary.baseUrl}  •  ${sorted.size} account(s)",
                                color = TextSecondary,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                        }
                    }

                    // Accounts list
                    sorted.forEach { acc ->
                        AccountRow(
                            session = acc,
                            isSelected = uiState.activeSession?.id == acc.id,
                            onSelect = { onSelectAndOpenTools(acc) },
                            onCheck = { onCheckAccount(acc.id) },
                            onEdit = { onOpenAddModal(acc, acc) },
                            onToggleEnabled = { onToggleEnabled(acc.id) },
                            onDelete = { onDeleteAccount(acc.id) }
                        )
                    }

                    // Provider actions
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onOpenAddModal(primary.copy(name = "main-${sorted.size + 1}", priority = sorted.size + 1), null) },
                            border = BorderStroke(1.dp, BorderSubtle),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = AccentPeach, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add cookie", color = AccentPeach, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }
                        Button(
                            onClick = { onSelectAndOpenTools(primary) },
                            colors = ButtonDefaults.buttonColors(containerColor = SurfaceElevated, contentColor = TextPrimary),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Open Tools", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }
                        Button(
                            onClick = { onSelectAndOpenCreate(primary) },
                            colors = ButtonDefaults.buttonColors(containerColor = AccentPeach, contentColor = AccentPeachText),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(0.9f)
                        ) {
                            Text("Create", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }
                    }
                }
            }
        }

        item {
            OutlinedButton(
                onClick = onWipeAll,
                border = BorderStroke(1.dp, AccentRed.copy(alpha = 0.4f)),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
            ) {
                Icon(Icons.Default.Delete, contentDescription = null, tint = AccentRed, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Clear All Saved Cookies & Results", color = AccentRed)
            }
        }

        item { Spacer(Modifier.height(14.dp)) }
    }
}

@Composable
private fun AccountRow(
    session: SiteSession,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onCheck: () -> Unit,
    onEdit: () -> Unit,
    onToggleEnabled: () -> Unit,
    onDelete: () -> Unit
) {
    val dotColor = when (session.lastCheckOk) {
        true -> AccentGreen
        false -> AccentRed
        null -> if (session.activeCookieCount() > 0) AccentAmberSoft else TextMuted
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (isSelected) SurfaceElevated else InputBg)
            .clickable { onSelect() }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    session.name,
                    color = TextPrimary,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(SurfaceDark)
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text("P${session.priority}", color = AccentPeach, style = MaterialTheme.typography.labelSmall)
                }
            }
            val sub = buildString {
                append("${session.activeCookieCount()} cookie(s)")
                if (session.lastCheckMessage.isNotBlank()) {
                    append(" • ")
                    append(session.lastCheckMessage)
                }
            }
            Text(sub, color = TextSecondary, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
        IconButton(onClick = onCheck, modifier = Modifier.size(30.dp)) {
            Icon(
                if (session.lastCheckOk == true) Icons.Default.CheckCircle else Icons.Default.Refresh,
                contentDescription = "Check cookie",
                tint = if (session.lastCheckOk == true) AccentGreen else AccentPeach,
                modifier = Modifier.size(16.dp)
            )
        }
        IconButton(onClick = onEdit, modifier = Modifier.size(30.dp)) {
            Icon(Icons.Default.Edit, contentDescription = "Edit", tint = TextSecondary, modifier = Modifier.size(16.dp))
        }
        Switch(
            checked = session.enabled,
            onCheckedChange = { onToggleEnabled() },
            colors = SwitchDefaults.colors(
                checkedThumbColor = AccentPeach,
                checkedTrackColor = AccentPeach.copy(alpha = 0.35f)
            ),
            modifier = Modifier.padding(horizontal = 2.dp)
        )
        IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = AccentRed.copy(alpha = 0.8f), modifier = Modifier.size(15.dp))
        }
    }
}
