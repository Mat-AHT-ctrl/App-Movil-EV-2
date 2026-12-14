package com.example.myapplication.ui.screens

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.myapplication.R
import com.example.myapplication.data.remote.ApiResult
import com.example.myapplication.viewmodel.AppViewModel
import com.example.myapplication.viewmodel.LoginResult
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Login(
    viewModel: AppViewModel,
    onLoginSuccess: () -> Unit,
    onNavigateToRegister: () -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    val isImeVisible = WindowInsets.isImeVisible
    val logoSize by animateDpAsState(
        targetValue = if (isImeVisible) 88.dp else 148.dp,
        label = "logoSize"
    )
    var usuario by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var errorMensaje by remember { mutableStateOf("") }
    var exitoMensaje by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var verPassword by remember { mutableStateOf(false) }

    var mostrarReset by remember { mutableStateOf(false) }
    var pasoReset by remember { mutableStateOf(1) }
    var resetEmail by remember { mutableStateOf("") }
    var resetCodigo by remember { mutableStateOf("") }
    var resetNueva by remember { mutableStateOf("") }
    var resetConfirmar by remember { mutableStateOf("") }
    var codigoDemo by remember { mutableStateOf("") }
    var resetError by remember { mutableStateOf("") }
    var resetLoading by remember { mutableStateOf(false) }


    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
            .imePadding()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            modifier = Modifier.size(logoSize),
            shape = RoundedCornerShape(24.dp),
            color = Color.White,
            shadowElevation = 6.dp
        ) {
            Image(
                bitmap = ImageBitmap.imageResource(R.drawable.logo_colegio),
                contentDescription = "Escudo Escuela Marcela Paz",
                modifier = Modifier
                    .fillMaxSize()
                    .padding(4.dp),
                contentScale = ContentScale.Fit,
                filterQuality = FilterQuality.High
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "Escuela Marcela Paz",
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Portal de Reservas",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(32.dp))

        if (errorMensaje.isNotEmpty()) {
            Text(text = errorMensaje, color = MaterialTheme.colorScheme.error)
            Spacer(modifier = Modifier.height(16.dp))
        }
        if (exitoMensaje.isNotEmpty()) {
            Text(
                text = exitoMensaje,
                color = Color(0xFF2E7D32),
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(modifier = Modifier.height(16.dp))
        }

        OutlinedTextField(
            value = usuario,
            onValueChange = { usuario = it; errorMensaje = ""; exitoMensaje = "" },
            label = { Text("Correo") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(16.dp))

        OutlinedTextField(
            value = password,
            onValueChange = { password = it; errorMensaje = ""; exitoMensaje = "" },
            label = { Text("Contraseña") },
            singleLine = true,
            visualTransformation = if (verPassword) {
                VisualTransformation.None
            } else {
                PasswordVisualTransformation()
            },
            trailingIcon = {
                IconButton(onClick = { verPassword = !verPassword }) {
                    Icon(
                        imageVector = if (verPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = if (verPassword) "Ocultar contraseña" else "Mostrar contraseña"
                    )
                }
            },
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(24.dp))

        Button(
            onClick = {
                if (usuario.isBlank() || password.isBlank()) {
                    errorMensaje = "Por favor, completa todos los campos"
                } else {
                    loading = true
                    coroutineScope.launch {
                        val resultado = viewModel.login(usuario, password)
                        loading = false
                        when (resultado) {
                            is LoginResult.Ok -> onLoginSuccess()
                            is LoginResult.CredencialesInvalidas ->
                                errorMensaje = "Correo o contraseña incorrectos"
                            is LoginResult.Error -> errorMensaje = resultado.mensaje
                        }
                    }
                }
            },
            enabled = !loading,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (loading) {
                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp))
            } else {
                Text("Ingresar")
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        TextButton(onClick = onNavigateToRegister) {
            Text("¿No tienes cuenta? Regístrate aquí")
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = {
                resetEmail = usuario
                resetCodigo = ""
                resetNueva = ""
                resetConfirmar = ""
                codigoDemo = ""
                resetError = ""
                pasoReset = 1
                mostrarReset = true
            }) {
                Text("¿Olvidaste tu contraseña?")
            }
        }
    }

    // ---------- Recuperación en 2 pasos ----------
    if (mostrarReset) {
        AlertDialog(
            onDismissRequest = { if (!resetLoading) mostrarReset = false },
            title = { Text("Recuperar contraseña") },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (pasoReset == 1) {
                        Text(
                            text = "Ingresa tu correo institucional para generar un código temporal de verificación.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = resetEmail,
                            onValueChange = { resetEmail = it; resetError = "" },
                            label = { Text("Correo electrónico") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (resetError.isNotEmpty()) {
                            Text(text = resetError, color = MaterialTheme.colorScheme.error)
                        }
                        Button(
                            onClick = {
                                if (resetEmail.isBlank()) {
                                    resetError = "Ingresa tu correo electrónico."
                                } else {
                                    resetLoading = true
                                    coroutineScope.launch {
                                        when (val r = viewModel.solicitarResetPassword(resetEmail)) {
                                            is ApiResult.Ok -> {
                                                codigoDemo = r.data.codigoDemo ?: ""
                                                pasoReset = 2
                                            }
                                            is ApiResult.Error -> resetError = r.mensaje
                                        }
                                        resetLoading = false
                                    }
                                }
                            },
                            enabled = !resetLoading,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (resetLoading) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Text("Solicitar código")
                            }
                        }
                    } else {
                        Text(
                            text = "Si $resetEmail está registrado, te llegará un código (revisa también spam). Ingrésalo y define tu nueva contraseña.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (codigoDemo.isNotBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = MaterialTheme.shapes.small
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Código generado (Servidor):",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = codigoDemo,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    TextButton(onClick = {
                                        resetCodigo = codigoDemo
                                        resetError = ""
                                    }) {
                                        Text("Autocompletar")
                                    }
                                }
                            }
                        }
                        OutlinedTextField(
                            value = resetCodigo,
                            onValueChange = { resetCodigo = it; resetError = "" },
                            label = { Text("Código de 6 dígitos") },
                            placeholder = { Text("Ej.: 482915") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = resetNueva,
                            onValueChange = { resetNueva = it; resetError = "" },
                            label = { Text("Nueva contraseña (mín. 6)") },
                            placeholder = { Text("Nueva clave") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = resetConfirmar,
                            onValueChange = { resetConfirmar = it; resetError = "" },
                            label = { Text("Confirmar contraseña") },
                            placeholder = { Text("Repite la nueva clave") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (resetError.isNotEmpty()) {
                            Text(text = resetError, color = MaterialTheme.colorScheme.error)
                        }
                        Button(
                            onClick = {
                                when {
                                    resetCodigo.isBlank() -> resetError = "Ingresa el código recibido."
                                    resetNueva.length < 6 -> resetError = "La contraseña debe tener al menos 6 caracteres."
                                    resetNueva != resetConfirmar -> resetError = "Las contraseñas no coinciden."
                                    else -> {
                                        resetLoading = true
                                        coroutineScope.launch {
                                            when (val r = viewModel.confirmarResetPassword(
                                                resetEmail, resetCodigo, resetNueva
                                            )) {
                                                is ApiResult.Ok -> {
                                                    mostrarReset = false
                                                    usuario = resetEmail
                                                    password = ""
                                                    exitoMensaje = "Contraseña restablecida. Ya puedes iniciar sesión."
                                                }
                                                is ApiResult.Error -> resetError = r.mensaje
                                            }
                                            resetLoading = false
                                        }
                                    }
                                }
                            },
                            enabled = !resetLoading,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Restablecer contraseña")
                        }
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (pasoReset == 2) {
                        TextButton(onClick = { pasoReset = 1 }) { Text("Volver") }
                    }
                    TextButton(onClick = { mostrarReset = false }) { Text("Cancelar") }
                }
            }
        )
    }
}