package com.mrboomdev.catlauncher

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.mrboomdev.catlauncher.data.MathExpression
import com.mrboomdev.catlauncher.data.currentLauncherPreferences
import com.mrboomdev.catlauncher.data.entity.start
import com.mrboomdev.catlauncher.ui.components.GoogleSearchCard
import com.mrboomdev.catlauncher.ui.components.MathResultCard
import com.mrboomdev.catlauncher.ui.components.Snowfall
import com.mrboomdev.catlauncher.ui.components.openGoogleSearch
import com.mrboomdev.catlauncher.ui.screens.CategoriesOrderScreen
import com.mrboomdev.catlauncher.ui.screens.CatsScreen
import com.mrboomdev.catlauncher.ui.screens.HiddenAppsScreen
import com.mrboomdev.catlauncher.ui.screens.HomeScreen
import com.mrboomdev.catlauncher.ui.screens.SettingsScreen
import com.mrboomdev.catlauncher.ui.theme.CatLauncherTheme
import com.mrboomdev.catlauncher.ui.theme.GoogleSansFlex
import com.mrboomdev.catlauncher.ui.theme.LocalLauncherAppearance
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

class MainActivity : ComponentActivity() {
    /**
     * Emits whenever the system asks the launcher to show its home screen,
     * e.g. when the home button is pressed while the drawer or the settings
     * are open.
     */
    private val homeRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            App(homeRequests)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)

        // The home button is the only launch that has to reset the UI
        if(intent.categories?.contains(Intent.CATEGORY_HOME) == true) {
            homeRequests.tryEmit(Unit)
        }
    }
}

@OptIn(ExperimentalTextApi::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
private fun App(homeRequests: Flow<Unit>) {
    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val catApp = currentCatLauncher()
    val isLoading by catApp.isLoading.collectAsState()
    val catsWithApps by catApp.catsWithApps.collectAsState()
    val appearance by currentLauncherPreferences().appearance.collectAsState()
    var searchQuery by rememberSaveable { mutableStateOf("") }
    // 0 = launcher, 1 = settings, 2 = hidden apps, 3 = categories order
    var screen by rememberSaveable { mutableIntStateOf(0) }
    val pagerState = rememberPagerState { 2 }
    val coroutineScope = rememberCoroutineScope()
    val catsListState = rememberLazyListState()
    val searchFocusRequester = remember { FocusRequester() }
    val searchInteractionSource = remember { MutableInteractionSource() }
    val imeVisible = WindowInsets.isImeVisible
    // Set while the keyboard is being dismissed on the way to the clock screen
    var imeSuppressed by remember { mutableStateOf(false) }

    fun navigateToPage(page: Int) {
        if(pagerState.currentPage == page && abs(pagerState.currentPageOffsetFraction) < 0.001f) {
            return
        }

        coroutineScope.launch {
            try {
                pagerState.animateScrollToPage(page)
            } catch(c: CancellationException) {
                // A drag or another scroll animation took over. If the scope
                // itself was cancelled, the cancellation must be propagated.
                if(!coroutineScope.isActive) {
                    throw c
                }
            }
        }
    }

    val filteredCats = remember(searchQuery, catsWithApps) {
        val query = searchQuery.trim()

        if(query.isEmpty()) {
            catsWithApps
        } else catsWithApps.map { (cat, apps) ->
            cat to apps.filter { app ->
                app.title.contains(
                    other = query,
                    ignoreCase = true
                )
            }
        }.filter { (_, apps) ->
            // Hide categories without search results. Custom categories stay
            // visible when not searching so that new ones can be filled in.
            apps.isNotEmpty()
        }
    }

    val trimmedQuery = searchQuery.trim()
    val mathResult = remember(trimmedQuery) { MathExpression.evaluate(trimmedQuery) }

    // Nothing installed matches the query: offer the same search on Google
    val showGoogleCard = mathResult == null &&
        trimmedQuery.isNotEmpty() &&
        filteredCats.isEmpty()
    
    LaunchedEffect(pagerState.currentPage) {
        if(pagerState.currentPage == 0) {
            searchQuery = ""
            catsListState.animateScrollToItem(0)

            // The clock screen never keeps the keyboard, it belongs to the drawer
            searchFocusRequester.freeFocus()

            if(imeVisible) {
                imeSuppressed = true
            }

            keyboardController?.hide()
        }
    }

    LaunchedEffect(imeVisible) {
        if(!imeVisible) {
            imeSuppressed = false
        }
    }

    // While the keyboard is visible the drawer has to be the visible screen,
    // except while it is still closing after a return to the clock screen
    LaunchedEffect(imeVisible, pagerState.currentPage, screen) {
        if(!imeVisible || screen != 0) {
            return@LaunchedEffect
        }

        if(imeSuppressed) {
            keyboardController?.hide()
        } else if(pagerState.currentPage == 0) {
            navigateToPage(1)
        }
    }

    // The home button always lands on the clock screen, even when the
    // drawer, the search or the settings were open
    LaunchedEffect(homeRequests) {
        homeRequests.collect {
            keyboardController?.hide()
            searchFocusRequester.freeFocus()

            screen = 0
            searchQuery = ""
            pagerState.scrollToPage(0)
            catsListState.scrollToItem(0)
        }
    }
    
    LaunchedEffect(searchInteractionSource) { 
        searchInteractionSource.interactions.collect { interaction ->
            if(interaction is PressInteraction.Release && pagerState.currentPage == 0) {
                navigateToPage(1)
            }
        }
    }

    BackHandler(enabled = screen == 0 && pagerState.currentPage != 0) { 
        navigateToPage(0)
    }

    // Safety net: never leave the pager stuck between pages (both visible).
    // This can happen when an animated scroll is cancelled mid-flight.
    LaunchedEffect(screen, pagerState.isScrollInProgress) {
        if(screen != 0 || pagerState.isScrollInProgress) {
            return@LaunchedEffect
        }

        // Let a just-started settle win before interfering
        delay(150)

        if(!pagerState.isScrollInProgress && abs(pagerState.currentPageOffsetFraction) > 0.001f) {
            pagerState.scrollToPage(pagerState.settledPage)
        }
    }

    // The pager is removed from composition while settings are open. An
    // animation cancelled at that point leaves a fractional offset behind.
    LaunchedEffect(screen) {
        if(screen != 0) {
            return@LaunchedEffect
        }

        delay(150)

        if(abs(pagerState.currentPageOffsetFraction) > 0.001f) {
            pagerState.scrollToPage(pagerState.settledPage)
        }
    }

    BackHandler(enabled = screen != 0) {
        screen = when(screen) {
            2, 3 -> 1
            else -> 0
        }
    }
    
    CatLauncherTheme {
        when(screen) {
            2 -> {
                HiddenAppsScreen(onBack = { screen = 1 })
                return@CatLauncherTheme
            }

            3 -> {
                CategoriesOrderScreen(onBack = { screen = 1 })
                return@CatLauncherTheme
            }

            1 -> {
                SettingsScreen(
                    onBack = { screen = 0 },
                    onOpenHiddenApps = { screen = 2 },
                    onOpenCategoriesOrder = { screen = 3 }
                )

                return@CatLauncherTheme
            }
        }

        if(isLoading) {
            Dialog({}) {
                LoadingIndicator()
            }
            
            return@CatLauncherTheme
        }

        Box {
            Scaffold(
                containerColor = Color.Transparent,
                bottomBar = {
                    val backgroundColor by animateColorAsState(
                        if(pagerState.currentPage == 0) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = .25f)
                        } else Color(0xCC000000)
                    )
                    
                    Column(
                        modifier = Modifier.windowInsetsPadding(
                            WindowInsets.safeDrawing.only(
                                WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
                            )
                        )
                    ) {
                        val cardModifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)

                        if(mathResult != null) {
                            MathResultCard(
                                modifier = cardModifier,
                                expression = trimmedQuery,
                                result = mathResult
                            )
                        } else if(showGoogleCard) {
                            GoogleSearchCard(
                                modifier = cardModifier,
                                query = trimmedQuery,

                                onClick = {
                                    keyboardController?.hide()
                                    openGoogleSearch(context, trimmedQuery)
                                }
                            )
                        }

                        Surface(
                            modifier = Modifier
                                .padding(16.dp),
                            
                            shape = RoundedCornerShape(32.dp),
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            color = backgroundColor,
                            
                            onClick = {
                                searchFocusRequester.requestFocus()
                                keyboardController?.show()
    
                                navigateToPage(1)
                            }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    modifier = Modifier.size(24.dp),
                                    painter = painterResource(R.drawable.ic_search),
                                    contentDescription = null
                                )
    
                                BasicTextField(
                                    modifier = Modifier
                                        .weight(1f)
                                        .focusRequester(searchFocusRequester),
                                    
                                    interactionSource = searchInteractionSource,
                                    value = searchQuery,
                                    onValueChange = { text -> searchQuery = text },
                                    
                                    textStyle = LocalTextStyle.current.copy(
                                        fontFamily = GoogleSansFlex.regular,
                                        color = LocalContentColor.current
                                    ),
                                    
                                    keyboardOptions = KeyboardOptions(
                                        imeAction = ImeAction.Search
                                    ),
                                    
                                    keyboardActions = KeyboardActions { 
                                        val firstApp = filteredCats.firstOrNull()?.second?.firstOrNull()
    
                                        if(firstApp != null) {
                                            firstApp.start(context)
                                        } else if(trimmedQuery.isNotEmpty()) {
                                            keyboardController?.hide()
                                            openGoogleSearch(context, trimmedQuery)
                                        }
                                    },
                                    
                                    decorationBox = {
                                        it()
                                        
                                        if(searchQuery.isNotEmpty()) {
                                            return@BasicTextField
                                        }
                                        
                                        Text(
                                            text = "Search",
                                            fontFamily = GoogleSansFlex.regular
                                        )
                                    }
                                )
                                
                                Box {
                                    var showOptions by remember { mutableStateOf(false) }
                                    
                                    IconButton({ showOptions = true }) {
                                        Icon(
                                            modifier = Modifier.size(24.dp),
                                            painter = painterResource(R.drawable.ic_more_vert),
                                            contentDescription = null
                                        )
                                    }
                                    
                                    DropdownMenu(
                                        expanded = showOptions,
                                        onDismissRequest = { showOptions = false },
                                        shape = RoundedCornerShape(32.dp)
                                    ) {
                                        DropdownMenuItem(
                                            contentPadding = PaddingValues(
                                                start = 16.dp,
                                                end = 32.dp
                                            ),
    
                                            leadingIcon = {
                                                Icon(
                                                    modifier = Modifier.size(24.dp),
                                                    painter = painterResource(R.drawable.ic_image_outlined),
                                                    contentDescription = null
                                                )
                                            },
                                            
                                            text = {
                                                Text(
                                                    fontFamily = GoogleSansFlex.regular,
                                                    text = "Wallpaper"
                                                )
                                            },
    
                                            onClick = {
                                                context.startActivity(Intent(Intent.ACTION_SET_WALLPAPER))
                                                showOptions = false
                                            }
                                        )
                                        
                                        DropdownMenuItem(
                                            contentPadding = PaddingValues(
                                                start = 16.dp,
                                                end = 32.dp
                                            ),
    
                                            leadingIcon = {
                                                Icon(
                                                    modifier = Modifier.size(24.dp),
                                                    painter = painterResource(R.drawable.ic_settings_outlined),
                                                    contentDescription = null
                                                )
                                            },
    
                                            text = {
                                                Text(
                                                    fontFamily = GoogleSansFlex.regular,
                                                    text = "Settings"
                                                )
                                            },
    
                                            onClick = {
                                                showOptions = false
                                                keyboardController?.hide()
                                                screen = 1
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            ) { contentPadding ->
                VerticalPager(
                    modifier = Modifier.fillMaxSize(),
                    state = pagerState,

                    // Both pages stay composed, so returning to the clock
                    // screen from the drawer does not rebuild it from scratch
                    beyondViewportPageCount = 1,

                    // Even a 1% drag flips the drawer open/closed. The
                    // threshold is a fraction of the page size.
                    flingBehavior = PagerDefaults.flingBehavior(
                        state = pagerState,
                        snapPositionalThreshold = 0.01f
                    )
                ) { index ->
                    when(index) {
                        0 -> {
                            Box(modifier = Modifier.fillMaxSize()) {
                                // Only the home screen gets snow, and only while it
                                // is the visible page
                                if(appearance.snowEnabled && pagerState.currentPage == 0) {
                                    Snowfall(modifier = Modifier.fillMaxSize())
                                }

                                HomeScreen(contentPadding)
                            }
                        }

                        1 -> {
                            if(filteredCats.isEmpty()) {
                                Column(
                                    modifier = Modifier
                                        .background(Color(0x99000000))
                                        .padding(vertical = 4.dp)
                                        .fillMaxSize()
                                        .wrapContentSize(Alignment.Center),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    Text(
                                        style = MaterialTheme.typography.displayLarge,
                                        color = Color.White,
                                        text = "._.",
                                        
                                        fontFamily = remember { 
                                            FontFamily(
                                                Font(
                                                    resId = R.font.google_sans_flex,
                                                    variationSettings = FontVariation.Settings(
                                                        FontVariation.weight(800),
                                                        FontVariation.opticalSizing(57.sp)
                                                    )
                                                )
                                            )
                                        }
                                    )
                                    
                                    Text(
                                        fontFamily = GoogleSansFlex.regular,
                                        color = Color.White,
                                        text = "Nothing was found"
                                    )
                                }
                                
                                return@VerticalPager
                            }
                            
                            CompositionLocalProvider(
                                LocalLauncherAppearance provides appearance,
                                LocalOverscrollFactory provides null
                            ) {
                                CatsScreen(
                                    listState = catsListState,
                                    catsWithApps = filteredCats,
                                    contentPadding = WindowInsets(
                                        left = contentPadding.calculateLeftPadding(LocalLayoutDirection.current),
                                        top = contentPadding.calculateTopPadding(),
                                        right = contentPadding.calculateRightPadding(LocalLayoutDirection.current),
                                        bottom = contentPadding.calculateBottomPadding()
                                    ).add(WindowInsets(4.dp, 4.dp, 4.dp, 4.dp)).asPaddingValues()
                                )
                            }
                        }

                        else -> throw IllegalStateException("Illegal page $index!")
                    }
                }
            }
        }
    }
}

@Preview
@Composable
private fun AppPreview() {
    Box {
        Image(
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
            painter = painterResource(R.drawable.wallpaper),
            contentDescription = null
        )
        
        App(homeRequests = remember { MutableSharedFlow() })
    }
}
