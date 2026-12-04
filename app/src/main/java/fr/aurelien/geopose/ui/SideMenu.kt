package fr.aurelien.geopose.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.aurelien.geopose.data.CacheStatus
import fr.aurelien.geopose.data.CoordFormat
import fr.aurelien.geopose.data.MapStyle
import fr.aurelien.geopose.data.Settings
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SideMenu(
    settings: Settings,
    cacheCount: Int,
    importedCount: Int,
    ownedCount: Int,
    offlineMaps: List<File>,
    downloadingCount: Int,
    onList: () -> Unit,
    onImportGpx: () -> Unit,
    onExportGpx: () -> Unit,
    onEmailPdf: () -> Unit,
    onDeleteImported: () -> Unit,
    onOfflineMaps: () -> Unit,
    onBackup: () -> Unit,
    onRestore: () -> Unit,
    onLegend: () -> Unit,
    onMaintenanceList: () -> Unit,
    onLogbooks: () -> Unit,
) {
    ModalDrawerSheet(Modifier.width(320.dp)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 12.dp)) {
            Text(
                "GeoPose",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
            )
            MenuItem("Mes caches ($cacheCount)", onList)
            MenuItem("Importer un fichier GPX", onImportGpx)
            MenuItem("Exporter mes caches en GPX", onExportGpx)
            MenuItem("Envoyer mes caches en PDF (mail, WhatsApp…)", onEmailPdf)
            if (importedCount > 0) {
                NavigationDrawerItem(
                    label = { Text("Supprimer les caches importées ($importedCount)", color = MaterialTheme.colorScheme.error) },
                    selected = false, onClick = onDeleteImported,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
            }

            HorizontalDivider(Modifier.padding(vertical = 12.dp))
            SectionTitle("Maintenance")
            SwitchRow("Mode Maintenance", settings.maintenanceMode) { settings.maintenanceMode = it }
            MenuItem("Tournée de maintenance", onMaintenanceList)
            MenuItem("Imprimer des logbooks", onLogbooks)
            Text(
                "En mode Maintenance, la carte ne montre que tes caches à suivre : vert à jour, orange visite conseillée (6 mois), rouge à entretenir (problème signalé ou plus d'un an).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
            )

            HorizontalDivider(Modifier.padding(vertical = 12.dp))
            SectionTitle("Mon compte geocaching.com")
            OutlinedTextField(
                value = settings.ownerId,
                onValueChange = { settings.ownerId = it },
                label = { Text("Mon ID propriétaire (pseudo ou n°)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp),
            )
            Text(
                if (settings.ownerId.isBlank()) "Renseigne ton pseudo ou ton ID : tes caches présentes dans un GPX importé seront repérées par une étoile dorée."
                else "Caches importées à ce nom : $ownedCount — affichées avec une étoile dorée ★.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
            )

            HorizontalDivider(Modifier.padding(vertical = 12.dp))
            SectionTitle("Sauvegarde")
            MenuItem("Sauvegarder (Google Drive…)", onBackup)
            MenuItem("Restaurer une sauvegarde", onRestore)
            Text(
                "Choisis « Drive » dans le sélecteur de fichiers. La sauvegarde contient les caches et leurs photos.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
            )

            HorizontalDivider(Modifier.padding(vertical = 12.dp))
            SectionTitle("Carte hors ligne")
            MenuItem(
                when {
                    downloadingCount > 0 -> "Télécharger des cartes ($downloadingCount en cours…)"
                    offlineMaps.isEmpty() -> "Télécharger une carte de ma région"
                    else -> "Gérer les cartes (${offlineMaps.size} installée(s))"
                },
                onOfflineMaps,
            )
            Text(
                "Les zones déjà affichées en ligne restent aussi disponibles en cache.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
            )

            HorizontalDivider(Modifier.padding(vertical = 12.dp))
            SectionTitle("Réglages")

            SettingLabel("Fond de carte")
            MapStyle.entries.forEach { s ->
                val enabled = s != MapStyle.OFFLINE || offlineMaps.isNotEmpty()
                RadioRow(s.label + if (!enabled) " — aucune carte" else "", settings.mapStyle == s, enabled) { settings.mapStyle = s }
            }

            SettingLabel("Format des coordonnées")
            CoordFormat.entries.forEach { f ->
                RadioRow(f.label, settings.coordFormat == f) { settings.coordFormat = f }
            }

            SettingLabel("Statuts affichés sur la carte")
            FlowRow(
                Modifier.padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                CacheStatus.entries.forEach { s ->
                    val shown = s !in settings.hiddenStatuses
                    FilterChip(
                        selected = shown,
                        onClick = { settings.hiddenStatuses = if (shown) settings.hiddenStatuses + s else settings.hiddenStatuses - s },
                        label = { Text(s.label) },
                    )
                }
            }

            Spacer(Modifier.padding(4.dp))
            SwitchRow("Afficher les cercles de 161 m", settings.showCircles) { settings.showCircles = it }
            SwitchRow("Afficher les caches importées", settings.showImported) { settings.showImported = it }

            HorizontalDivider(Modifier.padding(vertical = 12.dp))
            MenuItem("Légende de la carte", onLegend)
            Text(
                "Couleur selon le type : vert traditionnelle, orange multi, bleu mystère…\nRouge : final · Gris : archivées · Gris clair : waypoints importés\nCercle en pointillés : cache importée\nÉpingle en pointillés : mes caches (créées ou publiées à mon ID), cercle doré si publiée\nBouton ◎ : recentrer la carte sur ma position\n" +
                        "Les parkings, débuts de sentier et points de référence ne sont pas soumis aux 161 m.\n" +
                        "Cartes © contributeurs OpenStreetMap",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp),
            )

            // Version de l'appli (AAAA.NNN, suffixe b = bêta).
            val context = androidx.compose.ui.platform.LocalContext.current
            val version = androidx.compose.runtime.remember {
                runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
            }
            HorizontalDivider(Modifier.padding(vertical = 12.dp))
            Text(
                "GeoPose version $version" + if (version.endsWith("b")) " (bêta)" else "",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp).padding(bottom = 8.dp),
            )
        }
    }
}

@Composable
private fun MenuItem(label: String, onClick: () -> Unit) = NavigationDrawerItem(
    label = { Text(label) }, selected = false, onClick = onClick,
    modifier = Modifier.padding(horizontal = 12.dp),
)

@Composable
private fun SectionTitle(text: String) = Text(
    text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
    modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
)

@Composable
private fun SettingLabel(text: String) = Text(
    text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 2.dp),
)

@Composable
private fun RadioRow(label: String, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled, modifier = Modifier.padding(12.dp))
        Text(
            label, style = MaterialTheme.typography.bodyMedium,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
        )
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 24.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null)
    }
}
