package com.nabd.app.ui

import android.media.MediaPlayer
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PersonSearch
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.nabd.app.data.AudioExtractor
import com.nabd.app.data.AuthorProfile
import com.nabd.app.data.NabdFirebaseRepository
import com.nabd.app.data.NabdRepository
import com.nabd.app.data.SoundItem
import com.nabd.app.data.SourceType
import com.nabd.app.data.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private enum class SearchFilter(val label: String) {
    ALL("الكل"),
    ACCOUNTS("حسابات"),
    VIDEOS("فيديوهات"),
    PHOTOS("الصور"),
    HASHTAGS("هاشتاكات"),
    SOUNDS("الموسيقى"),
}

private data class ExploreCategory(
    val id: String,
    val label: String,
    val keywords: List<String> = emptyList(),
)

private val EXPLORE_CATEGORIES = listOf(
    ExploreCategory("all", "الكل"),
    ExploreCategory("videos", "فيديوهات"),
    ExploreCategory("photos", "الصور"),
    ExploreCategory("sounds", "الموسيقى"),
    ExploreCategory("variety", "منوعات", listOf("منوعات", "يوميات", "لايف", "ستوري", "ترند", "trend", "vlog")),
    ExploreCategory("comedy", "كوميديا", listOf("كوميديا", "ضحك", "مضحك", "تحشيش", "ميمز", "comedy", "funny")),
    ExploreCategory("sports", "رياضة", listOf("رياضة", "كرة", "قدم", "كورة", "تمارين", "sport", "football", "gym")),
    ExploreCategory("edu", "تعليم", listOf("تعليم", "معلومة", "درس", "نصيحة", "شرح", "edu", "learn")),
    ExploreCategory("tech", "تقنية", listOf("تقنية", "برمجة", "تطبيق", "هاتف", "تكنولوجيا", "tech", "ai", "app")),
    ExploreCategory("food", "طبخ", listOf("طبخ", "اكل", "أكل", "وصفة", "مطبخ", "food", "cook")),
)

private data class HashtagHit(val tag: String, val count: Int)

/**
 * Ranks related videos/photos directly after [selected] so swiping in Explore feels continuous and relevant.
 */
fun buildRelatedExploreFeed(selected: VideoItem, allItems: List<VideoItem>): List<VideoItem> {
    val targetTags = selected.hashtags.map { it.lowercase() }.toSet()
    val targetWords = (selected.title + " " + selected.description)
        .lowercase()
        .split(Regex("[\\s#,@._!?/\\-]+"))
        .filter { it.length >= 3 }
        .toSet()

    val others = allItems.filter { it.id != selected.id }
    val ranked = others.sortedByDescending { candidate ->
        var score = 0
        if (candidate.hashtags.any { it.lowercase() in targetTags }) score += 10
        if (candidate.authorId == selected.authorId && selected.authorId.isNotBlank()) score += 6
        if (candidate.isPhoto == selected.isPhoto) score += 3
        if (selected.audioTitle.isNotBlank() && candidate.audioTitle.equals(selected.audioTitle, ignoreCase = true)) score += 8
        val candWords = (candidate.title + " " + candidate.description)
            .lowercase()
            .split(Regex("[\\s#,@._!?/\\-]+"))
            .filter { it.length >= 3 }
        score += candWords.count { it in targetWords } * 2
        if (candidate.baseLikes > 0) score += (candidate.baseLikes.coerceAtMost(20) / 5)
        score
    }
    return listOf(selected) + ranked
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchAccountsScreen(
    firebaseRepository: NabdFirebaseRepository,
    currentUserId: String,
    blockedIds: Set<String> = emptySet(),
    exploreItems: List<VideoItem> = emptyList(),
    cloudSounds: List<SoundItem> = emptyList(),
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    onBack: () -> Unit,
    onOpenProfile: (AuthorProfile) -> Unit,
    onStartChat: (AuthorProfile) -> Unit,
    onOpenHashtag: (String) -> Unit = {},
    onOpenExploreFeed: (List<VideoItem>) -> Unit = {},
    onUseSound: (SoundItem) -> Unit = {},
) {
    BackHandler(onBack = onBack)
    val s = LocalNabdStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var query by rememberSaveable { mutableStateOf("") }
    var selectedCategoryId by rememberSaveable { mutableStateOf("all") }
    var selectedFilterName by rememberSaveable { mutableStateOf(SearchFilter.ALL.name) }
    val selectedFilter = remember(selectedFilterName) {
        SearchFilter.entries.firstOrNull { it.name == selectedFilterName } ?: SearchFilter.ALL
    }

    var accountResults by remember { mutableStateOf<List<AuthorProfile>>(emptyList()) }
    var isLoadingAccounts by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var refreshTick by remember { mutableStateOf(0) }

    // Inline sound preview player
    var playingSoundId by remember { mutableStateOf<String?>(null) }
    var loadingSoundId by remember { mutableStateOf<String?>(null) }
    var previewPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    fun stopSoundPreview() {
        loadingSoundId = null
        val existing = previewPlayer
        previewPlayer = null
        playingSoundId = null
        if (existing != null) {
            runCatching {
                existing.setOnPreparedListener(null)
                existing.setOnCompletionListener(null)
                existing.setOnErrorListener(null)
                if (existing.isPlaying) existing.stop()
                existing.release()
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { stopSoundPreview() }
    }

    fun toggleSoundPreview(sound: SoundItem) {
        if (playingSoundId == sound.id || loadingSoundId == sound.id) {
            stopSoundPreview()
            return
        }
        stopSoundPreview()
        loadingSoundId = sound.id
        scope.launch {
            val file = withContext(Dispatchers.IO) { AudioExtractor.materializeSoundFile(context, sound) }
            if (loadingSoundId != sound.id) return@launch
            if (file == null) {
                loadingSoundId = null
                return@launch
            }
            var mp: MediaPlayer? = null
            try {
                mp = MediaPlayer()
                val instance = mp
                instance.setDataSource(file.absolutePath)
                instance.setOnPreparedListener { ready ->
                    if (previewPlayer === ready) {
                        loadingSoundId = null
                        playingSoundId = sound.id
                        runCatching { ready.start() }.onFailure { stopSoundPreview() }
                    } else {
                        runCatching { ready.release() }
                    }
                }
                instance.setOnCompletionListener { finished ->
                    if (previewPlayer === finished) {
                        previewPlayer = null
                        playingSoundId = null
                        loadingSoundId = null
                    }
                    runCatching { finished.release() }
                }
                instance.setOnErrorListener { failed, _, _ ->
                    if (previewPlayer === failed) {
                        previewPlayer = null
                        playingSoundId = null
                        loadingSoundId = null
                    }
                    runCatching { failed.release() }
                    true
                }
                previewPlayer = instance
                instance.prepareAsync()
            } catch (_: Exception) {
                if (previewPlayer === mp) previewPlayer = null
                loadingSoundId = null
                playingSoundId = null
                runCatching { mp?.release() }
            }
        }
    }

    LaunchedEffect(query, blockedIds, refreshTick) {
        isLoadingAccounts = true
        errorMessage = null
        if (query.isNotBlank() && refreshTick == 0) delay(200L)
        firebaseRepository.searchAccounts(query)
            .onSuccess { list ->
                accountResults = list.filterNot { it.id in blockedIds || it.id == NabdRepository.OFFICIAL_ID }
                isLoadingAccounts = false
            }
            .onFailure {
                errorMessage = "تعذر تحميل الحسابات. تحقق من الاتصال."
                isLoadingAccounts = false
            }
    }

    val visibleExplorePool = remember(exploreItems, blockedIds) {
        exploreItems.filterNot { it.authorId in blockedIds }
    }

    // Filtered posts for Explore category mode (when query is blank)
    val categoryExploreItems = remember(visibleExplorePool, selectedCategoryId) {
        when (selectedCategoryId) {
            "all" -> visibleExplorePool
            "videos" -> visibleExplorePool.filter { !it.isPhoto }
            "photos" -> visibleExplorePool.filter { it.isPhoto }
            else -> {
                val cat = EXPLORE_CATEGORIES.firstOrNull { it.id == selectedCategoryId }
                if (cat == null || cat.keywords.isEmpty()) visibleExplorePool
                else visibleExplorePool.filter { item ->
                    val haystack = (item.title + " " + item.description + " " + item.hashtags.joinToString(" ") + " " + item.seriesTitle).lowercase()
                    cat.keywords.any { haystack.contains(it.lowercase()) }
                }
            }
        }
    }

    // Smart query matching across hashtags, videos, photos, accounts & sounds
    val cleanQuery = remember(query) { query.trim().lowercase().removePrefix("#").removePrefix("@") }

    val matchingHashtags = remember(visibleExplorePool, cleanQuery) {
        val counts = linkedMapOf<String, Int>()
        visibleExplorePool.forEach { item ->
            item.hashtags.forEach { raw ->
                val tag = raw.trim().removePrefix("#")
                if (tag.isNotBlank()) {
                    if (cleanQuery.isBlank() || tag.contains(cleanQuery, ignoreCase = true)) {
                        counts[tag] = (counts[tag] ?: 0) + 1
                    }
                }
            }
        }
        counts.entries
            .sortedByDescending { it.value }
            .map { HashtagHit(it.key, it.value) }
    }

    val matchingVideos = remember(visibleExplorePool, cleanQuery) {
        if (cleanQuery.isBlank()) visibleExplorePool.filter { !it.isPhoto }
        else visibleExplorePool.filter { item ->
            !item.isPhoto && matchesPostQuery(item, cleanQuery)
        }
    }

    val matchingPhotos = remember(visibleExplorePool, cleanQuery) {
        if (cleanQuery.isBlank()) visibleExplorePool.filter { it.isPhoto }
        else visibleExplorePool.filter { item ->
            item.isPhoto && matchesPostQuery(item, cleanQuery)
        }
    }

    val matchingAllMedia = remember(visibleExplorePool, cleanQuery) {
        if (cleanQuery.isBlank()) visibleExplorePool
        else visibleExplorePool.filter { matchesPostQuery(it, cleanQuery) }
    }

    val matchingSounds = remember(cloudSounds, cleanQuery) {
        if (cleanQuery.isBlank()) cloudSounds
        else cloudSounds.filter { snd ->
            snd.title.contains(cleanQuery, ignoreCase = true) ||
                snd.creatorName.contains(cleanQuery, ignoreCase = true) ||
                snd.creatorUsername.contains(cleanQuery, ignoreCase = true) ||
                snd.sourceVideoTitle.contains(cleanQuery, ignoreCase = true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NabdBackground)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Header + Search Input (concise non-truncated placeholder)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = {
                    stopSoundPreview()
                    onBack()
                },
                modifier = Modifier
                    .clip(CircleShape)
                    .background(NabdSurfaceHigh)
                    .testTag("search_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = s.back,
                    tint = NabdText,
                )
            }
            Spacer(Modifier.width(10.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it.take(40) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("search_accounts_input"),
                placeholder = {
                    Text(
                        text = "ابحث في نبض…",
                        color = NabdMuted,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = NabdMuted,
                    )
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(
                            onClick = { query = "" },
                            modifier = Modifier.testTag("search_clear_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = s.close,
                                tint = NabdMuted,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {}),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = NabdCoral,
                    unfocusedBorderColor = NabdOutline,
                    focusedTextColor = NabdText,
                    unfocusedTextColor = NabdText,
                    cursorColor = NabdCoral,
                    focusedContainerColor = NabdSurface,
                    unfocusedContainerColor = NabdSurface,
                ),
            )
        }

        val isSearching = cleanQuery.isNotBlank()

        if (!isSearching) {
            // Explore mode: rich category chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                EXPLORE_CATEGORIES.forEach { cat ->
                    val selected = cat.id == selectedCategoryId
                    FilterPill(
                        label = cat.label,
                        selected = selected,
                        tag = "explore_cat_${cat.id}",
                        onClick = {
                            if (selectedCategoryId == "sounds" && cat.id != "sounds") stopSoundPreview()
                            selectedCategoryId = cat.id
                        },
                    )
                }
            }
        } else {
            // Search mode: smart multi-type filter chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SearchFilter.entries.forEach { filter ->
                    val selected = filter == selectedFilter
                    FilterPill(
                        label = filter.label,
                        selected = selected,
                        tag = "search_filter_${filter.name.lowercase()}",
                        onClick = {
                            if (selectedFilter == SearchFilter.SOUNDS && filter != SearchFilter.SOUNDS) {
                                stopSoundPreview()
                            }
                            selectedFilterName = filter.name
                        },
                    )
                }
            }
        }

        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = {
                refreshTick++
                onRefresh()
            },
            modifier = Modifier.fillMaxSize(),
        ) {
            if (!isSearching) {
                // EXPLORE DEFAULT VIEW
                when (selectedCategoryId) {
                    "sounds" -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            item(key = "sounds_explore_title") {
                                SectionLabel("الموسيقى (${matchingSounds.size})")
                            }
                            if (matchingSounds.isEmpty()) {
                                item(key = "sounds_explore_empty") {
                                    EmptyExploreBlock(
                                        icon = Icons.Rounded.GraphicEq,
                                        title = "لا توجد موسيقى محفوظة بعد",
                                        subtitle = "افتح أي فيديو واضغط \"خيارات العرض\" ثم \"حفظ الصوت\" لتظهر الموسيقى هنا للجميع.",
                                    )
                                }
                            } else {
                                items(matchingSounds, key = { it.id }) { sound ->
                                    SoundTrackRow(
                                        sound = sound,
                                        isPlaying = playingSoundId == sound.id,
                                        isLoading = loadingSoundId == sound.id,
                                        onTogglePlay = { toggleSoundPreview(sound) },
                                        onUseSound = {
                                            stopSoundPreview()
                                            onUseSound(sound)
                                        },
                                    )
                                }
                            }
                        }
                    }

                    else -> {
                        val officialProfile = NabdRepository.OFFICIAL_PROFILE
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 2.dp, end = 2.dp, top = 6.dp, bottom = 24.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            // Trending Hashtags Strip at top of All Explore
                            if (selectedCategoryId == "all" && matchingHashtags.isNotEmpty()) {
                                item(span = { GridItemSpan(3) }, key = "explore_hashtags_strip") {
                                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            matchingHashtags.take(10).forEach { hit ->
                                                HashtagChip(hit = hit, onClick = { onOpenHashtag(hit.tag) })
                                            }
                                        }
                                        Spacer(Modifier.height(6.dp))
                                    }
                                }
                            }

                            // Compact Accounts discovery strip on "All"
                            if (selectedCategoryId == "all" && (officialProfile.id !in blockedIds || accountResults.isNotEmpty())) {
                                item(span = { GridItemSpan(3) }, key = "explore_creators_strip") {
                                    Column(modifier = Modifier.padding(bottom = 8.dp)) {
                                        Text(
                                            text = "حسابات مقترحة",
                                            color = NabdMuted,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                                        )
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState())
                                                .padding(horizontal = 12.dp),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            if (officialProfile.id !in blockedIds) {
                                                CreatorAvatarPill(
                                                    profile = officialProfile,
                                                    onClick = { onOpenProfile(officialProfile) },
                                                )
                                            }
                                            accountResults.take(10).forEach { creator ->
                                                CreatorAvatarPill(
                                                    profile = creator,
                                                    onClick = { onOpenProfile(creator) },
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            item(span = { GridItemSpan(3) }, key = "explore_grid_header") {
                                Text(
                                    text = "استكشاف نبض (${categoryExploreItems.size})",
                                    color = NabdMuted,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                )
                            }

                            if (categoryExploreItems.isEmpty()) {
                                item(span = { GridItemSpan(3) }, key = "explore_empty") {
                                    EmptyExploreBlock(
                                        icon = Icons.Rounded.VideoLibrary,
                                        title = "لا توجد منشورات في هذا التصنيف",
                                        subtitle = "جرّب تصنيفاً آخر أو عد إلى \"الكل\" لمشاهدة كل محتوى نبض.",
                                    )
                                }
                            } else {
                                items(categoryExploreItems, key = { it.id }) { item ->
                                    ExploreGridTile(
                                        item = item,
                                        onClick = {
                                            stopSoundPreview()
                                            onOpenExploreFeed(buildRelatedExploreFeed(item, visibleExplorePool))
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // SMART MULTI-TYPE SEARCH RESULTS
                val officialProfile = NabdRepository.OFFICIAL_PROFILE
                val officialMatches = officialProfile.id !in blockedIds && (
                    officialProfile.displayName.contains(cleanQuery, ignoreCase = true) ||
                        officialProfile.username.contains(cleanQuery, ignoreCase = true)
                    )

                when (selectedFilter) {
                    SearchFilter.VIDEOS -> ExploreMediaGrid(
                        items = matchingVideos,
                        allPool = visibleExplorePool,
                        emptyTitle = "لا توجد فيديوهات مطابقة",
                        onOpen = { item ->
                            stopSoundPreview()
                            onOpenExploreFeed(buildRelatedExploreFeed(item, visibleExplorePool))
                        },
                    )

                    SearchFilter.PHOTOS -> ExploreMediaGrid(
                        items = matchingPhotos,
                        allPool = visibleExplorePool,
                        emptyTitle = "لا توجد صور مطابقة",
                        onOpen = { item ->
                            stopSoundPreview()
                            onOpenExploreFeed(buildRelatedExploreFeed(item, visibleExplorePool))
                        },
                    )

                    SearchFilter.HASHTAGS -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (matchingHashtags.isEmpty()) {
                                item { EmptyExploreBlock(Icons.Rounded.Tag, "لا توجد هاشتاكات مطابقة", "جرّب كلمة أخرى بدون مسافات.") }
                            } else {
                                items(matchingHashtags, key = { it.tag }) { hit ->
                                    HashtagSearchRow(hit = hit, onClick = { onOpenHashtag(hit.tag) })
                                }
                            }
                        }
                    }

                    SearchFilter.SOUNDS -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (matchingSounds.isEmpty()) {
                                item { EmptyExploreBlock(Icons.Rounded.GraphicEq, "لا توجد موسيقى مطابقة", "جرّب البحث باسم الموسيقى أو صاحبها.") }
                            } else {
                                items(matchingSounds, key = { it.id }) { sound ->
                                    SoundTrackRow(
                                        sound = sound,
                                        isPlaying = playingSoundId == sound.id,
                                        isLoading = loadingSoundId == sound.id,
                                        onTogglePlay = { toggleSoundPreview(sound) },
                                        onUseSound = {
                                            stopSoundPreview()
                                            onUseSound(sound)
                                        },
                                    )
                                }
                            }
                        }
                    }

                    SearchFilter.ACCOUNTS -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (officialMatches) {
                                item(key = "pinned_official_search") {
                                    AccountSearchCard(
                                        profile = officialProfile,
                                        isSelf = false,
                                        isPinned = true,
                                        onOpenProfile = { onOpenProfile(officialProfile) },
                                        onStartChat = { onStartChat(officialProfile) },
                                    )
                                }
                            }
                            when {
                                isLoadingAccounts -> item {
                                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                                        CircularProgressIndicator(color = NabdCoral, strokeWidth = 2.5.dp)
                                    }
                                }
                                errorMessage != null -> item {
                                    Text(errorMessage.orEmpty(), color = NabdCoral, modifier = Modifier.padding(24.dp), textAlign = TextAlign.Center)
                                }
                                accountResults.isEmpty() && !officialMatches -> item {
                                    EmptyExploreBlock(Icons.Rounded.PersonSearch, "لم نجد أي حساب مطابق", "جرّب اسماً آخر أو اسم المستخدم.")
                                }
                                else -> items(accountResults, key = { it.id }) { profile ->
                                    AccountSearchCard(
                                        profile = profile,
                                        isSelf = profile.id == currentUserId,
                                        onOpenProfile = { onOpenProfile(profile) },
                                        onStartChat = { onStartChat(profile) },
                                    )
                                }
                            }
                        }
                    }

                    SearchFilter.ALL -> {
                        val hasAnyResult = officialMatches ||
                            accountResults.isNotEmpty() ||
                            matchingHashtags.isNotEmpty() ||
                            matchingSounds.isNotEmpty() ||
                            matchingAllMedia.isNotEmpty()

                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 28.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            if (matchingHashtags.isNotEmpty()) {
                                item(span = { GridItemSpan(3) }, key = "all_hashtags") {
                                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                                        SectionLabel("الهاشتاكات (${matchingHashtags.size})")
                                        Spacer(Modifier.height(6.dp))
                                        Row(
                                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            matchingHashtags.take(8).forEach { hit ->
                                                HashtagChip(hit = hit, onClick = { onOpenHashtag(hit.tag) })
                                            }
                                        }
                                    }
                                }
                            }

                            if (officialMatches || accountResults.isNotEmpty()) {
                                item(span = { GridItemSpan(3) }, key = "all_accounts") {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        SectionLabel("الحسابات (${accountResults.size + if (officialMatches) 1 else 0})")
                                        if (officialMatches) {
                                            AccountSearchCard(
                                                profile = officialProfile,
                                                isSelf = false,
                                                isPinned = true,
                                                onOpenProfile = { onOpenProfile(officialProfile) },
                                                onStartChat = { onStartChat(officialProfile) },
                                            )
                                        }
                                        accountResults.take(3).forEach { profile ->
                                            AccountSearchCard(
                                                profile = profile,
                                                isSelf = profile.id == currentUserId,
                                                onOpenProfile = { onOpenProfile(profile) },
                                                onStartChat = { onStartChat(profile) },
                                            )
                                        }
                                    }
                                }
                            }

                            if (matchingSounds.isNotEmpty()) {
                                item(span = { GridItemSpan(3) }, key = "all_sounds") {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        SectionLabel("الموسيقى (${matchingSounds.size})")
                                        matchingSounds.take(3).forEach { sound ->
                                            SoundTrackRow(
                                                sound = sound,
                                                isPlaying = playingSoundId == sound.id,
                                                isLoading = loadingSoundId == sound.id,
                                                onTogglePlay = { toggleSoundPreview(sound) },
                                                onUseSound = {
                                                    stopSoundPreview()
                                                    onUseSound(sound)
                                                },
                                            )
                                        }
                                    }
                                }
                            }

                            if (matchingAllMedia.isNotEmpty()) {
                                item(span = { GridItemSpan(3) }, key = "all_media_label") {
                                    Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                                        SectionLabel("الفيديوهات والصور (${matchingAllMedia.size})")
                                    }
                                }
                                items(matchingAllMedia, key = { it.id }) { item ->
                                    ExploreGridTile(
                                        item = item,
                                        onClick = {
                                            stopSoundPreview()
                                            onOpenExploreFeed(buildRelatedExploreFeed(item, visibleExplorePool))
                                        },
                                    )
                                }
                            }

                            if (!hasAnyResult && !isLoadingAccounts) {
                                item(span = { GridItemSpan(3) }, key = "all_empty") {
                                    EmptyExploreBlock(
                                        icon = Icons.Rounded.Search,
                                        title = "لا توجد نتائج مطابقة",
                                        subtitle = "جرّب البحث باسم مختلف، هاشتاك، فيديو أو صوت.",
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

private fun matchesPostQuery(item: VideoItem, q: String): Boolean =
    item.title.contains(q, ignoreCase = true) ||
        item.description.contains(q, ignoreCase = true) ||
        item.author.contains(q, ignoreCase = true) ||
        item.authorUsername.contains(q, ignoreCase = true) ||
        item.seriesTitle.contains(q, ignoreCase = true) ||
        item.audioTitle.contains(q, ignoreCase = true) ||
        item.hashtags.any { it.contains(q, ignoreCase = true) }

@Composable
private fun ExploreMediaGrid(
    items: List<VideoItem>,
    allPool: List<VideoItem>,
    emptyTitle: String,
    onOpen: (VideoItem) -> Unit,
) {
    if (items.isEmpty()) {
        EmptyExploreBlock(
            icon = Icons.Rounded.VideoLibrary,
            title = emptyTitle,
            subtitle = "جرّب كلمة بحث أخرى أو اختر تصنيفاً مختلفاً.",
        )
    } else {
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items(items, key = { it.id }) { item ->
                ExploreGridTile(item = item, onClick = { onOpen(item) })
            }
        }
    }
}

@Composable
private fun FilterPill(
    label: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = if (selected) NabdCoral else NabdSurface,
        border = androidx.compose.foundation.BorderStroke(
            width = 1.dp,
            color = if (selected) NabdCoral else NabdOutline,
        ),
        modifier = Modifier
            .testTag(tag),
    ) {
        Box(
            modifier = Modifier
                .padding(horizontal = 18.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                color = if (selected) Color.White else NabdText.copy(alpha = 0.9f),
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        color = NabdMuted,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
    )
}

@Composable
private fun HashtagChip(hit: HashtagHit, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .background(NabdSurface)
            .border(1.dp, NabdOutline, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
            .testTag("search_hashtag_${hit.tag}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Tag, contentDescription = null, tint = NabdCoral, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(3.dp))
        Text(hit.tag, color = NabdText, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Spacer(Modifier.width(5.dp))
        Text(formatCount(hit.count), color = NabdMuted, fontSize = 11.sp)
    }
}

@Composable
private fun HashtagSearchRow(hit: HashtagHit, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(NabdSurface)
            .border(1.dp, NabdOutline, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("hashtag_row_${hit.tag}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(NabdCoral.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Tag, contentDescription = null, tint = NabdCoral, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text("#${hit.tag}", color = NabdText, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text("${hit.count} منشور", color = NabdMuted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun CreatorAvatarPill(
    profile: AuthorProfile,
    onClick: () -> Unit,
) {
    val isOfficial = profile.isOfficial || profile.id == NabdRepository.OFFICIAL_ID
    Column(
        modifier = Modifier
            .width(100.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(NabdSurface)
            .border(1.dp, NabdOutline, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 10.dp)
            .testTag("explore_creator_${profile.id}"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        NabdAvatar(
            displayName = profile.displayName,
            photoUrl = profile.photoUrl,
            size = 52.dp,
            showRing = isOfficial,
            isOfficial = isOfficial,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = profile.displayName,
            color = NabdText,
            fontSize = 11.5.sp,
            lineHeight = 14.5.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
        )
        if (!isOfficial && profile.username.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = "@${profile.username}",
                color = NabdMuted,
                fontSize = 10.sp,
                lineHeight = 12.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun EmptyExploreBlock(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 36.dp, vertical = 48.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = NabdMuted.copy(alpha = 0.55f),
            modifier = Modifier.size(48.dp),
        )
        Spacer(Modifier.height(12.dp))
        Text(title, color = NabdText, fontSize = 15.5.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(subtitle, color = NabdMuted, fontSize = 13.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun ExploreGridTile(
    item: VideoItem,
    onClick: () -> Unit,
) {
    val s = LocalNabdStrings.current
    Box(
        modifier = Modifier
            .aspectRatio(0.75f)
            .background(NabdSurfaceHigh)
            .clickable(onClick = onClick)
            .testTag("explore_tile_${item.id}"),
    ) {
        if (item.isPhoto) {
            val model = remember(item.sourceType, item.source) {
                if (item.sourceType == SourceType.FILE) File(item.source) else item.source
            }
            AsyncImage(
                model = model,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            VideoThumbnail(item = item, modifier = Modifier.fillMaxSize())
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(58.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f)))),
        )

        if (item.isPhoto) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (item.hasMusic) Icons.Rounded.MusicNote else Icons.Rounded.Image,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(13.dp),
                )
            }
        } else if (item.isInSeries) {
            Text(
                text = s.seriesTotalPartsBadge(item.totalParts),
                color = Color.White,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(5.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(NabdCoral.copy(alpha = 0.88f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 6.dp, vertical = 6.dp),
        ) {
            Text(
                text = item.title,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (item.isPhoto) Icons.Rounded.Image else NabdIcons.PlayArrow,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(12.dp),
                )
                Spacer(Modifier.width(3.dp))
                Text(
                    text = formatCount(item.baseLikes),
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 10.sp,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun AccountSearchCard(
    profile: AuthorProfile,
    isSelf: Boolean,
    isPinned: Boolean = false,
    onOpenProfile: () -> Unit,
    onStartChat: () -> Unit,
) {
    val s = LocalNabdStrings.current
    val isOfficial = profile.isOfficial || profile.id == NabdRepository.OFFICIAL_ID
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(if (isPinned) NabdSurfaceHigh else NabdSurface)
            .border(
                width = 1.dp,
                color = if (isPinned) NabdCoral.copy(alpha = 0.4f) else NabdOutline,
                shape = RoundedCornerShape(20.dp),
            )
            .clickable(onClick = onOpenProfile)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag(if (isPinned) "search_pinned_official_card" else "search_account_card_${profile.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NabdAvatar(
            displayName = profile.displayName,
            photoUrl = profile.photoUrl,
            size = 52.dp,
            showRing = isOfficial,
            isOfficial = isOfficial,
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = profile.displayName,
                    color = NabdText,
                    fontSize = 15.sp,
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
                        modifier = Modifier.size(16.dp),
                    )
                }
                if (isPinned) {
                    Spacer(Modifier.width(6.dp))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(NabdCoral.copy(alpha = 0.16f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = null,
                            tint = NabdCoral,
                            modifier = Modifier.size(11.dp),
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = s.pinnedLabel,
                            color = NabdCoral,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                if (isSelf) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "أنت",
                        color = NabdCoral,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(NabdCoral.copy(alpha = 0.14f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
            Text(
                text = lri("@${profile.username}"),
                color = NabdMuted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (profile.bio.isNotBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(
                    text = profile.bio,
                    color = NabdText.copy(alpha = 0.72f),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (!isSelf && !isOfficial) {
            Spacer(Modifier.width(8.dp))
            IconButton(
                onClick = onStartChat,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(NabdCoral.copy(alpha = 0.16f))
                    .testTag("start_chat_button_${profile.id}"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChatBubbleOutline,
                    contentDescription = LocalNabdStrings.current.messageAction,
                    tint = NabdCoral,
                    modifier = Modifier.size(21.dp),
                )
            }
        }
    }
}
