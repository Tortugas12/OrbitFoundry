package com.orbitfoundry.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.orbitfoundry.app.audio.HapticsController
import com.orbitfoundry.app.audio.ProceduralSoundEngine
import com.orbitfoundry.app.ui.OrbitAppRoot
import com.orbitfoundry.app.viewmodel.OrbitViewModel
import com.orbitfoundry.app.viewmodel.SystemClockProvider
import com.orbitfoundry.platform.gpgs.GamesAdapterFactory
import com.orbitfoundry.platform.persistence.FileAtomicSaveStore

class MainActivity : ComponentActivity() {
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
        orbitViewModel = createOrbitViewModel()
        lifecycle.addObserver(lifecycleObserver)
        setContent {
            OrbitAppRoot(viewModel = orbitViewModel)
        }
    }

    override fun onDestroy() {
        lifecycle.removeObserver(lifecycleObserver)
        super.onDestroy()
    }

    private fun createOrbitViewModel(): OrbitViewModel {
        val appContext = applicationContext
        val saveStore = FileAtomicSaveStore(appContext.filesDir)
        val gpgsAppId = getString(R.string.orbit_gpgs_app_id)
        val gamesAdapter =
            GamesAdapterFactory.create(
                context = appContext,
                configuredAppId = gpgsAppId,
                activityProvider = { if (isFinishing || isDestroyed) null else this }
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
}
