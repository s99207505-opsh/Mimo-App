package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.MimoPreferences
import com.example.core.authStateFlow
import com.example.core.configureAppCheck
import com.example.data.model.ThemeStyle
import com.example.data.repository.AiRepository
import com.example.data.repository.ChatRepository
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.theme.MimoTheme
import com.example.viewmodel.ChatViewModel
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.flowOf

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent BEFORE UI, ViewModels, or Firebase ops
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        setContent {
            AppRoot(
                onEnsureDarkSystemBars = {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
                    )
                }
            )
        }
    }
}

@Composable
private fun AppRoot(
    onEnsureDarkSystemBars: () -> Unit
) {
    val context = LocalContext.current
    val hasFirebase = remember(context) { FirebaseApp.getApps(context).isNotEmpty() }
    val authFlow = remember(hasFirebase) {
        if (hasFirebase) Firebase.auth.authStateFlow() else flowOf(null)
    }
    val initialUser: FirebaseUser? = remember(hasFirebase) {
        if (hasFirebase) Firebase.auth.currentUser else null
    }
    val currentUser by authFlow.collectAsStateWithLifecycle(initialValue = initialUser)
    val user = currentUser

    LaunchedEffect(Unit) {
        onEnsureDarkSystemBars()
    }

    if (user == null || user.isAnonymous) {
        MimoTheme(themeStyle = ThemeStyle.OBSIDIAN) {
            AuthScreen(onAuthSuccess = {})
        }
    } else {
        val activeUser = requireNotNull(user)
        key(activeUser.uid) {
            val viewModel: ChatViewModel = viewModel(
                key = activeUser.uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        ChatViewModel(
                            chatRepository = ChatRepository(db),
                            aiRepository = AiRepository(app),
                            currentUserId = activeUser.uid,
                            initialDisplayName = activeUser.displayName ?: "Usuário",
                            mimoPreferences = MimoPreferences(app),
                            appContext = app
                        )
                    }
                }
            )
            val themeStyle by viewModel.themeStyle.collectAsStateWithLifecycle()

            MimoTheme(themeStyle = themeStyle) {
                ChatScreen(
                    viewModel = viewModel,
                    authDisplayName = activeUser.displayName ?: "Usuário",
                    userEmail = activeUser.email,
                    userPhotoUrl = activeUser.photoUrl?.toString()
                )
            }
        }
    }
}
