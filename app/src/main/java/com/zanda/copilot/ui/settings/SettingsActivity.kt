package com.zanda.copilot.ui.settings

import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

@AndroidEntryPoint
class SettingsActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            SettingsScreen(onBack = { finish() })
        }
    }
}

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("copilot_prefs", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()

    var backendUrl by remember { mutableStateOf(prefs.getString("backend_url", "") ?: "") }
    var username by remember { mutableStateOf(prefs.getString("username", "") ?: "") }
    var password by remember { mutableStateOf("") }
    var loginStatus by remember {
        val displayName = prefs.getString("display_name", null)
        val savedUser = prefs.getString("username", null)
        if (displayName != null && savedUser != null) {
            mutableStateOf("Logged in as $displayName ($savedUser)")
        } else {
            mutableStateOf("")
        }
    }
    var connectionStatus by remember { mutableStateOf("") }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color(0xFFF5F5F5)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                text = "Settings",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF1B5E20)
            )

            Spacer(modifier = Modifier.height(24.dp))

            // --- Backend Connection ---
            Text("Backend Connection", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            Spacer(modifier = Modifier.height(8.dp))
            Text("Leave URL empty to use default", fontSize = 12.sp, color = Color.Gray)
            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = backendUrl,
                onValueChange = { backendUrl = it },
                label = { Text("Backend URL") },
                placeholder = { Text("http://192.168.1.100:3900/api/v1/") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedButton(
                onClick = {
                    connectionStatus = "Testing..."
                    scope.launch {
                        connectionStatus = testConnection(backendUrl)
                    }
                },
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Test Connection")
            }

            if (connectionStatus.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    connectionStatus,
                    fontSize = 13.sp,
                    color = if (connectionStatus.startsWith("OK")) Color(0xFF2E7D32) else Color(0xFFD32F2F)
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            // --- Login ---
            Text("Account", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("Username") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Password") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                visualTransformation = PasswordVisualTransformation()
            )

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = {
                    if (username.isBlank() || password.isBlank()) {
                        loginStatus = "Please enter username and password"
                        return@Button
                    }
                    loginStatus = "Logging in..."
                    scope.launch {
                        val result = doLogin(backendUrl, username, password)
                        if (result.success) {
                            prefs.edit()
                                .putString("auth_token", result.token)
                                .putString("username", username)
                                .putString("display_name", result.displayName)
                                .putString("user_role", result.role)
                                .putString("backend_url", backendUrl)
                                .apply()
                            loginStatus = "Logged in as ${result.displayName} ($username)"
                            password = ""
                            Toast.makeText(context, "Saved", Toast.LENGTH_SHORT).show()
                        } else {
                            loginStatus = result.error ?: "Login failed"
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1B5E20)),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Login & Save", modifier = Modifier.padding(vertical = 4.dp))
            }

            if (loginStatus.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    loginStatus,
                    fontSize = 13.sp,
                    color = if (loginStatus.startsWith("Logged in")) Color(0xFF2E7D32) else Color(0xFFD32F2F)
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Logout button (only if logged in)
            if (prefs.getString("auth_token", "")?.isNotEmpty() == true) {
                OutlinedButton(
                    onClick = {
                        prefs.edit()
                            .remove("auth_token")
                            .remove("display_name")
                            .remove("user_role")
                            .apply()
                        loginStatus = ""
                        Toast.makeText(context, "Logged out", Toast.LENGTH_SHORT).show()
                    },
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Logout", color = Color(0xFFD32F2F))
                }

                Spacer(modifier = Modifier.height(12.dp))
            }

            Button(
                onClick = onBack,
                colors = ButtonDefaults.buttonColors(containerColor = Color.Gray),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Back", modifier = Modifier.padding(vertical = 4.dp))
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

private data class LoginResult(
    val success: Boolean,
    val token: String? = null,
    val displayName: String? = null,
    val role: String? = null,
    val error: String? = null
)

private suspend fun doLogin(backendUrl: String, username: String, password: String): LoginResult {
    return withContext(Dispatchers.IO) {
        try {
            val base = backendUrl.takeIf { it.isNotBlank() }
                ?: com.zanda.copilot.BuildConfig.DEFAULT_BACKEND_URL
            val url = URL(base.trimEnd('/') + "/auth/login")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.connectTimeout = 5000
            conn.readTimeout = 5000
            conn.setRequestProperty("Content-Type", "application/json")
            conn.doOutput = true

            val body = """{"username":"$username","password":"$password"}"""
            OutputStreamWriter(conn.outputStream).use { it.write(body) }

            if (conn.responseCode == 200) {
                val response = conn.inputStream.bufferedReader().readText()
                // Simple JSON parsing without Moshi dependency
                val token = extractJsonString(response, "token")
                val displayName = extractJsonString(response, "display_name")
                val role = extractJsonString(response, "role")
                conn.disconnect()
                LoginResult(success = true, token = token, displayName = displayName, role = role)
            } else {
                val error = try { conn.errorStream?.bufferedReader()?.readText() } catch (_: Exception) { null }
                val message = extractJsonString(error ?: "", "message") ?: "HTTP ${conn.responseCode}"
                conn.disconnect()
                LoginResult(success = false, error = message)
            }
        } catch (e: Exception) {
            LoginResult(success = false, error = "Connection failed: ${e.message}")
        }
    }
}

private fun extractJsonString(json: String, key: String): String? {
    val pattern = """"$key"\s*:\s*"([^"]+)"""".toRegex()
    return pattern.find(json)?.groupValues?.get(1)
}

private suspend fun testConnection(backendUrl: String): String {
    return withContext(Dispatchers.IO) {
        try {
            val base = backendUrl.takeIf { it.isNotBlank() }
                ?: com.zanda.copilot.BuildConfig.DEFAULT_BACKEND_URL
            val url = URL(base.trimEnd('/') + "/health")
            val conn = url.openConnection() as HttpURLConnection
            conn.connectTimeout = 5000
            conn.readTimeout = 5000
            val code = conn.responseCode
            conn.disconnect()
            if (code == 200) "OK — Connected to backend" else "Error — HTTP $code"
        } catch (e: Exception) {
            "Failed — ${e.message}"
        }
    }
}
