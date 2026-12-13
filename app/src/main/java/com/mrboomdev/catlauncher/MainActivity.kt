package com.mrboomdev.catlauncher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.mrboomdev.catlauncher.data.AppLocale
import com.mrboomdev.catlauncher.data.MathExpression
import com.mrboomdev.catlauncher.data.currentLauncherPreferences
import com.mrboomdev.catlauncher.data.entity.start
import com.mrboomdev.catlauncher.ui.components.GoogleSearchCard
import com.mrboomdev.catlauncher.ui.components.MathResultCard
import com.mrboomdev.catlauncher.ui.components.Snowfall
import com.mrboomdev.catlauncher.ui.components.VerticalSearchBar
import com.mrboomdev.catlauncher.ui.components.openGoogleSearch
import com.mrboomdev.catlauncher.ui.screens.CategoriesOrderScreen
import com.mrboomdev.catlauncher.ui.screens.CatsScreen
import com.mrboomdev.catlauncher.ui.screens.HiddenAppsScreen
import com.mrboomdev.catlauncher.ui.screens.HomeScreen
import com.mrboomdev.catlauncher.ui.screens.SettingsScreen
import com.mrboomdev.catlauncher.ui.screens.WeatherPage
import com.mrboomdev.catlauncher.ui.screens.WidgetsScreen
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

/**
 * Freezer of the Tecno HiOS launcher. It has no public activity: a broadcast
 * to [FREEZER_RECEIVER] makes that launcher open its frozen-apps screen.
 */
private const val HILAUNCHER_PACKAGE = "com.transsion.hilauncher"
private const val FREEZER_ACTION = "XOSLauncher.ACTION_SHOW_FREEZER"
private const val FREEZER_RECEIVER = "com.android.launcher3.ShowFreezerReceiver"

/** The broadcast that opens the freezer, or null when this device has none. */
private fun freezerBroadcast(context: Context): Intent? {
    // Explicit component: an implicit broadcast to a background manifest
    // receiver is dropped by the system, and this receiver never had to be
    // addressed by package alone.
    val intent = Intent(FREEZER_ACTION).setComponent(
        ComponentName(HILAUNCHER_PACKAGE, FREEZER_RECEIVER)
    )

    val available = runCatching {
        context.packageManager.queryBroadcastReceivers(intent, 0).isNotEmpty()
    }.getOrDefault(false)

    return intent.takeIf { available }
}

class MainActivity : ComponentActivity() {
    // Applies the language picked for the launcher on Android 12 and older,
    // where the system has no per-app locale API.
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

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
            Box(modifier = Modifier.fillMaxSize()) {
                // Snow falls behind the launcher, not over its content, so
                // every screen shows it through its own background
                val appearance by currentLauncherPreferences()
                    .appearance
                    .collectAsState()

                if(appearance.snowEnabled) {
                    Snowfall(modifier = Modifier.fillMaxSize())
                }

                App(homeRequests)
            }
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
    // The activity is recreated when the launcher language changes, while the
    // process and its database stay alive: refresh the built-in category names
    // for the new locale here as well as in CatApplication.init().
    LaunchedEffect(Unit) { catApp.localizeSystemCats() }
    val isLoading by catApp.isLoading.collectAsState()
    val catsWithApps by catApp.catsWithApps.collectAsState()
    val appearance by currentLauncherPreferences().appearance.collectAsState()
    // On very short screens (landscape, split screen) the dock turns into a
    // rail and the search bar moves to the right side as well.
    val compact = LocalConfiguration.current.screenHeightDp < 420
    var searchQuery by rememberSaveable { mutableStateOf("") }
    // 0 = launcher, 1 = settings, 2 = hidden apps, 3 = categories order
    var screen by rememberSaveable { mutableIntStateOf(0) }
    val pagerState = rememberPagerState { 2 }
    // Weather on the left, clock in the middle, widgets on the right
    val homePagerState = rememberPagerState(initialPage = 1) { 3 }
    // The drawer search field may only take focus after it was tapped, which
    // keeps the keyboard from popping up when a dialog restores the focus
    var searchFocusAllowed by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()
    val catsListState = rememberLazyListState()
    // Kept here, outside the screen switch: opening the hidden apps, the
    // category order or the weather must not lose the settings scroll.
    val settingsListState = rememberLazyListState()
    val searchFocusRequester = remember { FocusRequester() }
    val searchInteractionSource = remember { MutableInteractionSource() }
    val imeVisible = WindowInsets.isImeVisible
    // Set while the keyboard is being dismissed on the way to the clock screen
    var imeSuppressed by remember { mutableStateOf(false) }
    val drawerOpen = pagerState.currentPage != 0
    // On short screens the bar only appears while the drawer is open; the
    // rest of the time the search is a rail on the right edge. The weather
    // and widgets pages have no apps to search through, so they hide it too.
    val showBottomBar = (!compact || drawerOpen) && homePagerState.currentPage == 1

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

    fun openDrawer() {
        // The app drawer belongs to the clock page only, never to the weather
        // or the widgets page next to it
        if(homePagerState.currentPage != 1) {
            coroutineScope.launch {
                homePagerState.animateScrollToPage(1)
            }

            return
        }

        searchFocusAllowed = true
        navigateToPage(1)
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
            searchFocusAllowed = false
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

    // The search bar of the compact layout is hidden until the drawer opens,
    // so the focus is taken once the bar is actually composed
    LaunchedEffect(pagerState.currentPage, searchFocusAllowed) {
        if(pagerState.currentPage == 1 && searchFocusAllowed) {
            searchFocusRequester.requestFocus()
            keyboardController?.show()
        }
    }

    // While the keyboard is visible the drawer has to be the visible screen,
    // except while it is still closing after a return to the clock screen
    LaunchedEffect(imeVisible, pagerState.currentPage, screen) {
        if(!imeVisible || screen != 0 || homePagerState.currentPage != 1) {
            return@LaunchedEffect
        }

        // Only the search field of the drawer pulls the drawer open. Typing
        // in a dialog (a category name, an app title) must not move the
        // drawer behind it.
        if(!searchFocusAllowed) {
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

            // The pagers are not composed while the settings are open, so the
            // page is requested instead of scrolled right away
            homePagerState.requestScrollToPage(1)
            pagerState.requestScrollToPage(0)
            catsListState.scrollToItem(0)
        }
    }
    
    LaunchedEffect(searchInteractionSource) { 
        searchInteractionSource.interactions.collect { interaction ->
            if(interaction is PressInteraction.Release &&
                pagerState.currentPage == 0 &&
                homePagerState.currentPage == 1
            ) {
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
                    listState = settingsListState,
                    onBack = { screen = 0 },
                    onOpenHiddenApps = { screen = 2 },
                    onOpenCategoriesOrder = { screen = 3 },

                    onOpenWeather = {
                        screen = 0
                        homePagerState.requestScrollToPage(0)
                    }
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
                    
                    AnimatedVisibility(
                        visible = showBottomBar,
                        // Growing from the bottom edge, so the height the
                        // Scaffold reserves for the bar animates as well and
                        // the clock and the dock move smoothly instead of
                        // jumping when the bar appears.
                        enter = expandVertically(
                            expandFrom = Alignment.Bottom,
                            animationSpec = tween(durationMillis = 220)
                        ),
                        exit = shrinkVertically(
                            shrinkTowards = Alignment.Bottom,
                            animationSpec = tween(durationMillis = 180)
                        )
                    ) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.CenterEnd
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .windowInsetsPadding(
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
                                    openDrawer()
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

                                        cursorBrush = SolidColor(LocalContentColor.current),
                                        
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
                                                text = stringResource(R.string.search),
                                                fontFamily = GoogleSansFlex.regular
                                            )
                                        }
                                    )
                                    
                                    Box {
                                        var showOptions by remember { mutableStateOf(false) }
                                        // Only shown where the freezer can actually
                                        // open, i.e. on a HiOS launcher device.
                                        val freezerIntent = remember(context) {
                                            freezerBroadcast(context)
                                        }
                                        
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
                                                        text = stringResource(R.string.wallpaper)
                                                    )
                                                },
        
                                                onClick = {
                                                    context.startActivity(Intent(Intent.ACTION_SET_WALLPAPER))
                                                    showOptions = false
                                                }
                                            )
                                            
                                            freezerIntent?.let { intent ->
                                                DropdownMenuItem(
                                                    contentPadding = PaddingValues(
                                                        start = 16.dp,
                                                        end = 32.dp
                                                    ),

                                                    leadingIcon = {
                                                        Icon(
                                                            modifier = Modifier.size(24.dp),
                                                            painter = painterResource(R.drawable.flake_1),
                                                            contentDescription = null
                                                        )
                                                    },

                                                    text = {
                                                        Text(
                                                            fontFamily = GoogleSansFlex.regular,
                                                            text = stringResource(R.string.freeze_apps)
                                                        )
                                                    },

                                                    onClick = {
                                                        showOptions = false
                                                        runCatching { context.sendBroadcast(intent) }
                                                    }
                                                )
                                            }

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
                                                        text = stringResource(R.string.settings)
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
                    }
                }
            ) { contentPadding ->
                VerticalPager(
                    modifier = Modifier.fillMaxSize(),
                    state = pagerState,

                    // Both pages stay composed, so returning to the clock
                    // screen from the drawer does not rebuild it from scratch
                    beyondViewportPageCount = 1,

                    // The drawer may only be pulled up from the clock page,
                    // not from the widgets page next to it
                    userScrollEnabled = homePagerState.currentPage == 1,

                    // Even a 1% drag flips the drawer open/closed. The
                    // threshold is a fraction of the page size.
                    // A short snap instead of a long fling: the drawer has
                    // to settle quickly, otherwise the same vertical gesture
                    // is still owned by the pager and the app list ignores it.
                    flingBehavior = PagerDefaults.flingBehavior(
                        state = pagerState,
                        decayAnimationSpec = exponentialDecay(
                            frictionMultiplier = 2.5f
                        ),
                        snapAnimationSpec = tween(
                            durationMillis = 120,
                            easing = LinearOutSlowInEasing
                        ),
                        snapPositionalThreshold = 0.01f
                    )
                ) { index ->
                    when(index) {
                        0 -> {
                            Box(modifier = Modifier.fillMaxSize()) {
                                HorizontalPager(
                                    modifier = Modifier.fillMaxSize(),
                                    state = homePagerState,

                                    // Same feel as the drawer pager: a 1% swipe
                                    // already flips to the weather or widgets
                                    // page, and the snap is short.
                                    flingBehavior = PagerDefaults.flingBehavior(
                                        state = homePagerState,
                                        decayAnimationSpec = exponentialDecay(
                                            frictionMultiplier = 2.5f
                                        ),
                                        snapAnimationSpec = tween(
                                            durationMillis = 120,
                                            easing = LinearOutSlowInEasing
                                        ),
                                        snapPositionalThreshold = 0.01f
                                    )
                                ) { homePage ->
                                    when(homePage) {
                                        // Weather on the left, clock in the
                                        // middle, widgets on the right
                                        0 -> WeatherPage(
                                            contentPadding = contentPadding,
                                            compact = compact,

                                            onBack = {
                                                coroutineScope.launch {
                                                    homePagerState.animateScrollToPage(1)
                                                }
                                            }
                                        )

                                        1 -> HomeScreen(
                                            contentPadding = contentPadding,
                                            compact = compact
                                        )

                                        2 -> WidgetsScreen(
                                            contentPadding = contentPadding,
                                            compact = compact
                                        )
                                    }
                                }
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
                                        text = stringResource(R.string.nothing_found)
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

            // Short screens keep the search on the right edge, stretched along
            // the height. It slides away as soon as the drawer opens and the
            // bar drops back to the bottom, full width.
            if(compact) {
                AnimatedVisibility(
                    modifier = Modifier.align(Alignment.CenterEnd),
                    // The weather and widgets pages have nothing to search
                    // in, so the rail slides away there as the bottom bar does.
                    visible = !drawerOpen && homePagerState.currentPage == 1,
                    enter = slideInHorizontally(initialOffsetX = { width -> width }),
                    exit = slideOutHorizontally(targetOffsetX = { width -> width })
                ) {
                    VerticalSearchBar(
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(
                                WindowInsets.safeDrawing.only(
                                    WindowInsetsSides.Vertical + WindowInsetsSides.End
                                )
                            )
                            // A gap between the rail and the screen edge
                            .padding(end = 8.dp, top = 8.dp, bottom = 8.dp),

                        onClick = { openDrawer() }
                    )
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
