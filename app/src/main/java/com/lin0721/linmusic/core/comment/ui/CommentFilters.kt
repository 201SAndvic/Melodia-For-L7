package com.lin0721.linmusic.core.comment.ui

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.lin0721.linmusic.core.model.CommentItem
import com.lin0721.linmusic.core.model.CommentUser

// Shared across the activity and passenger presentation. Keep the raw pages for cursor and unblock.
internal class CommentFilters(context: Context) {
    private val prefs = context.getSharedPreferences("blocked_comment_users", Context.MODE_PRIVATE)
    var users by mutableStateOf(prefs.all.mapValues { it.value.toString() })
        private set

    fun block(user: CommentUser) {
        val id = user.userId.toString()
        val label = user.nickname.ifBlank { id }
        prefs.edit().putString(id, label).apply()
        users = users + (id to label)
    }

    fun unblock(id: String) {
        prefs.edit().remove(id).apply()
        users = users - id
    }

    companion object {
        private var instance: CommentFilters? = null

        @Composable
        fun current(): CommentFilters {
            val app = LocalContext.current.applicationContext
            return remember(app) { instance ?: CommentFilters(app).also { instance = it } }
        }
    }
}

internal fun visibleComments(items: List<CommentItem>, blocked: Set<String>): List<CommentItem> =
    items.asSequence()
        .filter { it.aiCommentLabel.isNullOrBlank() && it.user.userId.toString() !in blocked }
        .distinctBy { it.commentId }
        .map { item ->
            if (blocked.isEmpty() || item.beReplied.isNullOrEmpty()) item
            else item.copy(beReplied = item.beReplied.filterNot { it.user?.userId?.toString() in blocked })
        }.toList()

@Composable
internal fun rememberVisibleComments(state: CommentsState.Success): List<CommentItem> {
    val users = CommentFilters.current().users
    return remember(state.hotComments, state.comments, users) {
        visibleComments(state.hotComments + state.comments, users.keys)
    }
}

@Composable
internal fun CommentBlacklist() {
    val filters = CommentFilters.current()
    var open by remember { mutableStateOf(false) }
    TextButton(onClick = { open = true }) { Text("黑名单") }
    if (open) AlertDialog(
        onDismissRequest = { open = false },
        title = { Text("评论黑名单") },
        text = {
            if (filters.users.isEmpty()) Text("长按评论可屏蔽用户")
            else LazyColumn(Modifier.heightIn(max = 360.dp)) {
                filters.users.forEach { (id, name) ->
                    item(key = id) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(name, modifier = Modifier.weight(1f))
                            TextButton(onClick = { filters.unblock(id) }) { Text("解除屏蔽") }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text("完成") } }
    )
}
