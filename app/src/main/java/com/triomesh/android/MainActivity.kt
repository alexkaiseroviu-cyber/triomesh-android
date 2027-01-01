package com.triomesh.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.triomesh.android.ui.Background
import com.triomesh.android.ui.StudioScreen
import com.triomesh.android.ui.StudioState
import com.triomesh.android.ui.TriomeshTheme

class MainActivity : ComponentActivity() {

    private lateinit var studio: StudioState

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        studio = StudioState.create(applicationContext)
        setContent {
            TriomeshTheme {
                Surface(Modifier.fillMaxSize(), color = Background) {
                    StudioScreen(studio)
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        studio.saveForLifecycle()
    }

    override fun onDestroy() {
        super.onDestroy()
        studio.close()
    }
}
