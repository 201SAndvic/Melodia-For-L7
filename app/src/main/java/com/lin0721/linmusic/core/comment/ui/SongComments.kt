package com.lin0721.linmusic.core.comment.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lin0721.linmusic.core.auth.UserPreferences
import com.lin0721.linmusic.core.comment.data.CommentRepository
import com.lin0721.linmusic.core.comment.domain.CommentFloorState
import com.lin0721.linmusic.core.comment.domain.CommentsSectionController
import com.lin0721.linmusic.core.model.CommentUser
import com.lin0721.linmusic.core.network.ResourceProvider
import com.lin0721.linmusic.core.ui.components.ToastManager
import org.koin.compose.koinInject

internal val LocalCommentProfile = staticCompositionLocalOf<(Long) -> Unit> { {} }

@Composable
internal fun SongComments(songId: Long, onDismiss: () -> Unit, onRequireLogin: () -> Unit) {
    val scope = rememberCoroutineScope()
    val repository: CommentRepository = koinInject()
    val resources: ResourceProvider = koinInject()
    val preferences: UserPreferences = koinInject()
    val profile by preferences.userProfile.collectAsState(initial = null)
    val user = profile?.let { CommentUser(it.uid, it.nickname, it.avatarUrl) }
    val controller = remember {
        CommentsSectionController(scope, repository, { ToastManager.showToast(it) }, resources)
    }
    LaunchedEffect(songId) { controller.load("R_SO_4_$songId") }
    val comments by controller.commentsState.collectAsState()
    val floor by controller.floorState.collectAsState()
    val composer by controller.composerState.collectAsState()
    val like: (com.lin0721.linmusic.core.model.CommentItem) -> Unit = {
        if (user == null) onRequireLogin() else controller.like(it)
    }
    val navigate = LocalCommentProfile.current
    val openUser: (Long) -> Unit = { id ->
        onDismiss()
        navigate(id)
    }
    Dialog(
        onDismissRequest = { if (floor is CommentFloorState.Idle) onDismiss() else controller.closeFloor() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(Modifier.fillMaxSize()) {
            CommentFullScreen(
                commentsState = comments, currentUserId = user?.userId, composerState = composer,
                onBack = onDismiss, onSortChange = controller::changeSort, onLikeComment = like,
                onUserClick = openUser, onExpandFloor = controller::openFloor,
                onDeleteClick = controller::deleteComment,
                onSubmitComment = { content, target ->
                    if (user != null) {
                        if (target == null) controller.submitComment(content, user)
                        else controller.submitReply(target.commentId, content, user)
                    }
                },
                onRequireLogin = onRequireLogin, onLoadMore = controller::loadMore, onRetry = controller::retry
            )
            if (floor !is CommentFloorState.Idle) CommentFloorScreen(
                floorState = floor, currentUserId = user?.userId, composerState = composer,
                onBack = controller::closeFloor, onLoadMore = controller::loadMoreFloor,
                onSubmitReply = { id, content -> if (user != null) controller.submitReply(id, content, user) },
                onRequireLogin = onRequireLogin, onDeleteClick = controller::deleteComment,
                onLikeClick = like, onRetry = controller::retryFloor, onUserClick = openUser
            )
        }
    }
}
