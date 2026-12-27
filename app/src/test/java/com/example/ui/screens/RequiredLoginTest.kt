package com.example.ui.screens

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.firebase.FirebaseOptions
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class RequiredLoginTest {
    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    @Test fun firebaseConfiguredForLogin() {
        val options = checkNotNull(FirebaseOptions.fromResource(context))
        check(!options.apiKey.isNullOrBlank())
    }

    @Test fun firebaseProjectMatchesServer() {
        check(FirebaseOptions.fromResource(context)?.projectId == "mimo-240d6")
    }

    @Test fun googleWebClientConfigured() {
        val id = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
        check(id != 0 && context.getString(id).endsWith(".apps.googleusercontent.com"))
    }
}
