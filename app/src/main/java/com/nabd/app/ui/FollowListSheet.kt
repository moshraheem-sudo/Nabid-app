package com.nabd.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PeopleOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nabd.app.data.AuthorProfile
import com.nabd.app.data.NabdRepository

enum class FollowListTab { FOLLOWERS, FOLLOWING }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FollowListSheet(
    profileDisplayName: String,
    initialTab: FollowListTab,
    isOwnProfile: Boolean,
    currentUserId: String?,
    followers: List<AuthorProfile>,
    following: List<AuthorProfile>,
    myFollowingIds: Set<String>,
    myFollowerIds: Set<String>,
    onDismiss: () -> Unit,
    onOpenProfile: (String) -> Unit,
    onToggleFollow: (AuthorProfile) -> Unit,
    onRemoveFollower: (AuthorProfile) -> Unit,
) {
    val s = LocalNabdStrings.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTabIndex by rememberSaveable(initialTab) {
        mutableIntStateOf(if (initialTab == FollowListTab.FOLLOWING) 1 else 0)
    }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var pendingRemove by remember { mutableStateOf<AuthorProfile?>(null) }

    val cleanQuery = searchQuery.trim().removePrefix("@").lowercase()
    val rawList = if (selectedTabIndex == 1) following else followers
    val visibleList = remember(rawList, cleanQuery) {
        if (cleanQuery.isBlank()) rawList
        else rawList.filter { p ->
            p.displayName.contains(cleanQuery, ignoreCase = true) ||
                p.username.contains(cleanQuery, ignoreCase = true)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = NabdSurface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 6.dp)
                    .width(42.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(NabdOutline),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.78f)
                .padding(horizontal = 16.dp),
        ) {
            // Title header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = profileDisplayName,
                    color = NabdText,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("follow_sheet_close_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = s.close,
                        tint = NabdMuted,
                    )
                }
            }

            // Segmented Tabs: Followers | Following
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(NabdBackground)
                    .border(1.dp, NabdOutline, RoundedCornerShape(16.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                FollowSheetTabButton(
                    label = s.followersSheetTitle,
                    count = followers.size,
                    selected = selectedTabIndex == 0,
                    tag = "follow_sheet_tab_followers",
                    modifier = Modifier.weight(1f),
                    onClick = { selectedTabIndex = 0 },
                )
                FollowSheetTabButton(
                    label = s.followingSheetTitle,
                    count = following.size,
                    selected = selectedTabIndex == 1,
                    tag = "follow_sheet_tab_following",
                    modifier = Modifier.weight(1f),
                    onClick = { selectedTabIndex = 1 },
                )
            }

            Spacer(Modifier.height(10.dp))

            // Compact live search
            if (rawList.isNotEmpty() || searchQuery.isNotEmpty()) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it.take(40) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .testTag("follow_sheet_search_input"),
                    placeholder = {
                        Text(
                            text = s.searchConnectionsHint,
                            color = NabdMuted,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = NabdMuted,
                            modifier = Modifier.size(19.dp),
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = s.close,
                                    tint = NabdMuted,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NabdCoral,
                        unfocusedBorderColor = NabdOutline,
                        focusedTextColor = NabdText,
                        unfocusedTextColor = NabdText,
                        cursorColor = NabdCoral,
                        focusedContainerColor = NabdBackground,
                        unfocusedContainerColor = NabdBackground,
                    ),
                )
            }

            if (visibleList.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(NabdBackground)
                            .border(1.dp, NabdOutline, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PeopleOutline,
                            contentDescription = null,
                            tint = NabdMuted,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = when {
                            cleanQuery.isNotBlank() -> s.chatsDirectEmptySearch
                            selectedTabIndex == 1 -> s.noFollowingEmpty
                            else -> s.noFollowersEmpty
                        },
                        color = NabdMuted,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(visibleList, key = { "${selectedTabIndex}_${it.id}" }) { person ->
                        val isMe = currentUserId != null && person.id == currentUserId
                        val isOfficial = person.isOfficial || person.id == NabdRepository.OFFICIAL_ID
                        val isFollowingPerson = person.id in myFollowingIds
                        val followsMeBack = (isOwnProfile && selectedTabIndex == 0) || person.id in myFollowerIds

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(NabdBackground)
                                .border(1.dp, NabdOutline, RoundedCornerShape(16.dp))
                                .clickable {
                                    onDismiss()
                                    onOpenProfile(person.id)
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("follow_sheet_row_${person.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            NabdAvatar(
                                displayName = person.displayName,
                                photoUrl = person.photoUrl,
                                size = 46.dp,
                                isOfficial = isOfficial,
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = person.displayName,
                                        color = NabdText,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (isOfficial) {
                                        Spacer(Modifier.width(4.dp))
                                        Icon(
                                            imageVector = Icons.Rounded.Verified,
                                            contentDescription = s.officialAccount,
                                            tint = NabdCoral,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                }
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = lri("@${person.username}"),
                                    color = NabdMuted,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            if (!isMe) {
                                Spacer(Modifier.width(6.dp))
                                if (isFollowingPerson) {
                                    OutlinedButton(
                                        onClick = { onToggleFollow(person) },
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, NabdOutline),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("follow_sheet_action_${person.id}"),
                                    ) {
                                        Text(
                                            text = s.unfollowAction,
                                            color = NabdText,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                        )
                                    }
                                } else {
                                    Button(
                                        onClick = { onToggleFollow(person) },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = NabdCoral,
                                            contentColor = Color.White,
                                        ),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("follow_sheet_action_${person.id}"),
                                    ) {
                                        Text(
                                            text = if (followsMeBack) s.followBackAction else s.followAction,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                        )
                                    }
                                }

                                if (isOwnProfile && selectedTabIndex == 0) {
                                    IconButton(
                                        onClick = { pendingRemove = person },
                                        modifier = Modifier.testTag("follow_sheet_remove_${person.id}"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = s.removeFollowerAction,
                                            tint = NabdMuted,
                                            modifier = Modifier.size(18.dp),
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

    pendingRemove?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingRemove = null },
            containerColor = NabdSurface,
            titleContentColor = NabdText,
            title = { Text(s.removeFollowerTitle, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = s.removeFollowerConfirm(target.username),
                    color = NabdMuted,
                    fontSize = 13.5.sp,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingRemove = null
                        onRemoveFollower(target)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NabdCoral,
                        contentColor = Color.White,
                    ),
                    modifier = Modifier.testTag("confirm_remove_follower_button"),
                ) {
                    Text(s.removeFollowerAction, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRemove = null }) {
                    Text(s.cancel, color = NabdText)
                }
            },
        )
    }
}

@Composable
private fun FollowSheetTabButton(
    label: String,
    count: Int,
    selected: Boolean,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Row(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) NabdSurfaceHigh else Color.Transparent)
            .clickable(onClick = onClick)
            .testTag(tag),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = if (selected) NabdText else NabdMuted,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = formatCount(count),
            color = if (selected) Color.White else NabdMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .clip(CircleShape)
                .background(if (selected) NabdCoral else NabdOutline)
                .padding(horizontal = 7.dp, vertical = 2.dp),
        )
    }
}
