package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.data.model.TaskItem
import com.example.data.model.TaskStatus
import com.example.ui.components.TaskSummaryCard
import com.example.ui.components.statusColors
import kotlin.math.roundToInt

@Composable
fun KanbanBoardScreen(
    tasks: List<TaskItem>,
    canMoveTask: (TaskItem) -> Boolean,
    onMoveTask: (TaskItem, TaskStatus) -> Unit,
    onOpenTask: (String) -> Unit
) {
    val grouped = remember(tasks) {
        TaskStatus.entries.associateWith { st -> tasks.filter { it.resolvedStatus() == st } }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .testTag("kanban_board_screen")
    ) {
        val isWide = maxWidth >= 900.dp
        val columnWidth = if (isWide) (maxWidth - 48.dp) / 4 else 296.dp

        Column(modifier = Modifier.fillMaxSize()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DragIndicator,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Long-press & drag a card left/right, or tap Move to switch lanes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                TaskStatus.entries.forEach { status ->
                    val laneTasks = grouped[status].orEmpty()
                    KanbanLane(
                        status = status,
                        tasks = laneTasks,
                        canMoveTask = canMoveTask,
                        onMoveTask = onMoveTask,
                        onOpenTask = onOpenTask,
                        modifier = Modifier
                            .width(columnWidth)
                            .fillMaxHeight()
                    )
                }
            }
        }
    }
}

@Composable
private fun KanbanLane(
    status: TaskStatus,
    tasks: List<TaskItem>,
    canMoveTask: (TaskItem) -> Boolean,
    onMoveTask: (TaskItem, TaskStatus) -> Unit,
    onOpenTask: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val (accent, badgeBg) = statusColors(status)

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.testTag("kanban_lane_${status.key}")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = status.label,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Surface(
                    color = badgeBg,
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = "${tasks.size}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = accent,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
            }

            if (tasks.isEmpty()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp)
                ) {
                    Text(
                        text = "No tasks in ${status.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 10.dp, end = 10.dp, bottom = 84.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(tasks, key = { it.id }) { task ->
                        KanbanDraggableCard(
                            task = task,
                            editable = canMoveTask(task),
                            onMoveTask = onMoveTask,
                            onOpenTask = onOpenTask
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun KanbanDraggableCard(
    task: TaskItem,
    editable: Boolean,
    onMoveTask: (TaskItem, TaskStatus) -> Unit,
    onOpenTask: (String) -> Unit
) {
    var dragOffsetX by remember(task.id) { mutableFloatStateOf(0f) }
    var isDragging by remember(task.id) { mutableStateOf(false) }
    var showMoveMenu by remember(task.id) { mutableStateOf(false) }

    val statuses = TaskStatus.entries
    val currentIndex = statuses.indexOf(task.resolvedStatus()).coerceAtLeast(0)

    Column(
        modifier = Modifier
            .zIndex(if (isDragging) 10f else 0f)
            .offset { IntOffset(dragOffsetX.roundToInt(), 0) }
            .graphicsLayer {
                scaleX = if (isDragging) 1.03f else 1f
                scaleY = if (isDragging) 1.03f else 1f
            }
            .then(
                if (editable) {
                    Modifier.pointerInput(task.id, currentIndex) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { isDragging = true },
                            onDragEnd = {
                                val step = when {
                                    dragOffsetX > 120f -> 1
                                    dragOffsetX < -120f -> -1
                                    else -> 0
                                }
                                val targetIdx = (currentIndex + step).coerceIn(0, statuses.lastIndex)
                                if (targetIdx != currentIndex) {
                                    onMoveTask(task, statuses[targetIdx])
                                }
                                dragOffsetX = 0f
                                isDragging = false
                            },
                            onDragCancel = {
                                dragOffsetX = 0f
                                isDragging = false
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                dragOffsetX = (dragOffsetX + dragAmount.x).coerceIn(-240f, 240f)
                            }
                        )
                    }
                } else Modifier
            )
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            TaskSummaryCard(
                task = task,
                onClick = { onOpenTask(task.id) },
                compact = true
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 2.dp, end = 2.dp)
            ) {
                if (editable) {
                    IconButton(
                        onClick = { showMoveMenu = true },
                        modifier = Modifier.testTag("kanban_move_${task.taskCode}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.SwapHoriz,
                            contentDescription = "Move ${task.taskCode} to another stage",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = showMoveMenu,
                        onDismissRequest = { showMoveMenu = false }
                    ) {
                        statuses.forEach { target ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (target == task.resolvedStatus()) {
                                            "✓ ${target.label}"
                                        } else {
                                            "Move to ${target.label}"
                                        }
                                    )
                                },
                                enabled = target != task.resolvedStatus(),
                                onClick = {
                                    showMoveMenu = false
                                    onMoveTask(task, target)
                                }
                            )
                        }
                    }
                } else {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = "Read-only or completed task",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(2.dp))
    }
}
