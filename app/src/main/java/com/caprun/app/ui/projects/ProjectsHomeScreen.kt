package com.caprun.app.ui.projects

import android.graphics.BitmapFactory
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.caprun.app.CapRunApp
import com.caprun.app.domain.model.CapRunProject
import com.caprun.app.domain.model.ExportState
import com.caprun.app.domain.telemetry.UnitFormatter
import com.caprun.app.ui.components.CapRunWordmark
import com.caprun.app.ui.theme.CapRunColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun ProjectsHomeScreen(
    app: CapRunApp,
    onCreateProject: () -> Unit,
    onOpenProject: (String) -> Unit,
) {
    val projects by app.projectRepository.observeProjects().collectAsState(initial = null)
    val exportState by app.exportManager.state.collectAsState()
    val scope = rememberCoroutineScope()

    var pendingDelete by remember { mutableStateOf<CapRunProject?>(null) }
    var pendingRename by remember { mutableStateOf<CapRunProject?>(null) }
    var renameText by remember { mutableStateOf("") }

    Scaffold(
        containerColor = CapRunColors.BgBase,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                CapRunWordmark()
                Button(
                    onClick = onCreateProject,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CapRunColors.Accent,
                        contentColor = CapRunColors.OnAccent,
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("New Project")
                }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (exportState is ExportState.Running) {
                val running = exportState as ExportState.Running
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                    color = CapRunColors.SurfaceElevated,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, CapRunColors.Accent),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Exporting ${running.projectName} (${running.progressPercent}%)",
                                style = MaterialTheme.typography.titleSmall,
                                color = CapRunColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { app.exportManager.cancelExport() }) {
                                Text("Cancel", color = CapRunColors.Error)
                            }
                        }
                        LinearProgressIndicator(
                            progress = { running.progressPercent / 100f },
                            modifier = Modifier.fillMaxWidth(),
                            color = CapRunColors.Accent,
                            trackColor = CapRunColors.SurfaceHighest,
                        )
                    }
                }
            }

            when (val list = projects) {
                null -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Loading saved projects...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = CapRunColors.TextSecondary,
                        )
                    }
                }
                emptyList<CapRunProject>() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MovieCreation,
                            contentDescription = null,
                            tint = CapRunColors.TextMuted,
                            modifier = Modifier.size(48.dp),
                        )
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = "No projects yet",
                            style = MaterialTheme.typography.titleLarge,
                            color = CapRunColors.TextPrimary,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Import running clips with a GPX or FIT file to sync telemetry overlays and export in HD without a watermark.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = CapRunColors.TextSecondary,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(20.dp))
                        Button(
                            onClick = onCreateProject,
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CapRunColors.Accent,
                                contentColor = CapRunColors.OnAccent,
                            ),
                        ) {
                            Text("Create First Project")
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item {
                            Text(
                                text = "Saved Drafts (${list.size})",
                                style = MaterialTheme.typography.labelMedium,
                                color = CapRunColors.TextSecondary,
                                modifier = Modifier.padding(bottom = 2.dp),
                            )
                        }
                        items(list, key = { it.id }) { project ->
                            ProjectCard(
                                project = project,
                                onClick = { onOpenProject(project.id) },
                                onRename = {
                                    renameText = project.name
                                    pendingRename = project
                                },
                                onDelete = { pendingDelete = project },
                            )
                        }
                    }
                }
            }
        }
    }

    pendingRename?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingRename = null },
            containerColor = CapRunColors.SurfaceCard,
            title = { Text("Rename Project", color = CapRunColors.TextPrimary) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text("Project name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val next = renameText.trim()
                        if (next.isNotEmpty()) {
                            scope.launch { app.projectRepository.saveProject(target.copy(name = next)) }
                        }
                        pendingRename = null
                    },
                ) {
                    Text("Save", color = CapRunColors.Accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRename = null }) {
                    Text("Cancel", color = CapRunColors.TextSecondary)
                }
            },
        )
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = CapRunColors.SurfaceCard,
            title = { Text("Delete Project?", color = CapRunColors.TextPrimary) },
            text = {
                Text(
                    "Remove \"${target.name}\" and its copied telemetry file from CapRun? Original videos in your Gallery will not be deleted.",
                    color = CapRunColors.TextSecondary,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch { app.projectRepository.deleteProject(target.id) }
                        pendingDelete = null
                    },
                ) {
                    Text("Delete", color = CapRunColors.Error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancel", color = CapRunColors.TextSecondary)
                }
            },
        )
    }
}

@Composable
private fun ProjectCard(
    project: CapRunProject,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    val thumb by produceState<android.graphics.Bitmap?>(initialValue = null, project.thumbnailPath) {
        value = withContext(Dispatchers.IO) {
            val path = project.thumbnailPath ?: return@withContext null
            val f = File(path)
            if (f.exists()) BitmapFactory.decodeFile(path) else null
        }
    }
    var menuExpanded by remember { mutableStateOf(false) }
    val missingMetaCount = project.clips.count { it.resolvedStartEpochMs == null }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = CapRunColors.SurfaceCard,
        border = BorderStroke(1.dp, CapRunColors.DividerSubtle),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(width = 88.dp, height = 64.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(CapRunColors.SurfaceElevated),
                contentAlignment = Alignment.Center,
            ) {
                if (thumb != null) {
                    Image(
                        bitmap = thumb!!.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text(
                        text = project.telemetryFormat.name,
                        style = MaterialTheme.typography.labelMedium,
                        color = CapRunColors.TextMuted,
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = project.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = CapRunColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${project.clips.size} clip${if (project.clips.size == 1) "" else "s"}  •  ${UnitFormatter.formatDuration(project.totalDurationMs)}  •  ${project.aspectRatio.label}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = CapRunColors.TextSecondary,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = project.telemetryFileName,
                        style = MaterialTheme.typography.labelSmall,
                        color = CapRunColors.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (missingMetaCount > 0) {
                        Text(
                            text = "$missingMetaCount needs metadata",
                            style = MaterialTheme.typography.labelSmall,
                            color = CapRunColors.Error,
                        )
                    }
                }
            }

            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Project options",
                        tint = CapRunColors.TextSecondary,
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    containerColor = CapRunColors.SurfaceElevated,
                ) {
                    DropdownMenuItem(
                        text = { Text("Rename", color = CapRunColors.TextPrimary) },
                        leadingIcon = { Icon(Icons.Rounded.Edit, null, tint = CapRunColors.TextPrimary) },
                        onClick = { menuExpanded = false; onRename() },
                    )
                    DropdownMenuItem(
                        text = { Text("Delete", color = CapRunColors.Error) },
                        leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = CapRunColors.Error) },
                        onClick = { menuExpanded = false; onDelete() },
                    )
                }
            }
        }
    }
}
