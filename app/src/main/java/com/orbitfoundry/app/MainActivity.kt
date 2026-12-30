package com.orbitfoundry.app

import android.app.Activity
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.orbitfoundry.app.audio.HapticsController
import com.orbitfoundry.app.audio.ProceduralSoundEngine
import com.orbitfoundry.app.ui.OrbitAppRoot
import com.orbitfoundry.app.ui.handleGameShortcut
import com.orbitfoundry.app.viewmodel.OrbitViewModel
import com.orbitfoundry.app.viewmodel.SystemClockProvider
import com.orbitfoundry.platform.gpgs.GamesAdapterFactory
import com.orbitfoundry.platform.persistence.FileAtomicSaveStore
import java.lang.ref.WeakReference

/** Survives activity recreation, so the retained games adapter always sees the current activity and never leaks one. */
class ActivityHolder : ViewModel() {
    var current: WeakReference<Activity>? = null
}

class MainActivity : ComponentActivity() {
    private val activityHolder: ActivityHolder by viewModels()
    private lateinit var orbitViewModel: OrbitViewModel

    private val lifecycleObserver =
        LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> orbitViewModel.onLifecycleResumed()
                Lifecycle.Event.ON_PAUSE -> orbitViewModel.onLifecyclePaused()
                else -> Unit
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        activityHolder.current = WeakReference(this)
        orbitViewModel = createOrbitViewModel()
        lifecycle.addObserver(lifecycleObserver)
        setContent {
            OrbitAppRoot(viewModel = orbitViewModel, onDarkThemeChanged = ::applySystemBarIcons)
        }
    }

    /** Edge-to-edge bars are transparent, so their icons must contrast with the in-game theme, not the system one. */
    private fun applySystemBarIcons(darkTheme: Boolean) {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !darkTheme
            isAppearanceLightNavigationBars = !darkTheme
        }
    }

    /** Reached when no Compose element has focus, which is the normal state until the player presses Tab. */
    override fun onKeyDown(
        keyCode: Int,
        event: KeyEvent
    ): Boolean = handleGameShortcut(event, orbitViewModel) || super.onKeyDown(keyCode, event)

    override fun onDestroy() {
        lifecycle.removeObserver(lifecycleObserver)
        super.onDestroy()
    }

    private fun createOrbitViewModel(): OrbitViewModel {
        val appContext = applicationContext
        val holder = activityHolder
        val saveStore = FileAtomicSaveStore(appContext.filesDir)
        val gpgsAppId = getString(R.string.orbit_gpgs_app_id)
        val gamesAdapter =
            GamesAdapterFactory.create(
                context = appContext,
                configuredAppId = gpgsAppId,
                activityProvider = { holder.current?.get()?.takeUnless { it.isFinishing || it.isDestroyed } },
                achievementIds = achievementResources.mapValues { (_, res) -> getString(res) }
            )
        val soundEngine = ProceduralSoundEngine()
        val haptics = HapticsController(appContext)
        val clock = SystemClockProvider()

        val factory =
            viewModelFactory {
                initializer {
                    val handle = createSavedStateHandle()
                    OrbitViewModel(
                        savedStateHandle = handle,
                        saveStore = saveStore,
                        gamesAdapter = gamesAdapter,
                        soundPlayer = soundEngine,
                        hapticsPlayer = haptics,
                        clockProvider = clock
                    )
                }
            }
        return ViewModelProvider(this, factory)[OrbitViewModel::class.java]
    }

    companion object {
        private val achievementResources =
            mapOf(
                "first_module" to R.string.orbit_ach_first_module,
                "earth_foundry" to R.string.orbit_ach_earth_foundry,
                "moon_outpost" to R.string.orbit_ach_moon_outpost,
                "solar_network" to R.string.orbit_ach_solar_network,
                "dyson_architect" to R.string.orbit_ach_dyson_architect,
                "ftl_pioneer" to R.string.orbit_ach_ftl_pioneer
            )
    }
}
