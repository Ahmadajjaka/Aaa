package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.example.R
import com.example.data.local.entity.UserEntity
import com.example.domain.model.UserRole
import com.example.ui.components.BiometricAuthHelper
import com.example.ui.components.MamoBrandLogo
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Crisp Daytime Editorial Palette for Welcome & Login Experience
private val DaylightCanvas = Color(0xFFF5F8FC)
private val DaylightSurface = Color(0xFFFFFFFF)
private val DaylightBorder = Color(0xFFE2E8F0)
private val RoyalNavy = Color(0xFF0F2D4A)
private val RoyalNavySoft = Color(0xFF334E68)
private val EmeraldAccent = Color(0xFF0F766E)
private val ChampagneGold = Color(0xFFC89B4B)
private val DaylightTint = Color(0xFFEAF2FB)

@Composable
fun MamoSplashScreen(
    storeName: String = "متجر المامو",
    storeSubtitle: String = "بإدارة أحمد نوار المامو"
) {
    val logoScale = remember { Animatable(0.68f) }
    val logoAlpha = remember { Animatable(0f) }
    var showTexts by remember { mutableStateOf(false) }
    var showBadge by remember { mutableStateOf(false) }

    val infinite = rememberInfiniteTransition(label = "splash_motion")
    val orbitAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart),
        label = "orbit"
    )
    val haloPulse by infinite.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "halo"
    )
    val shimmerProgress by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1200, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "shimmer"
    )

    LaunchedEffect(Unit) {
        coroutineScope {
            launch { logoAlpha.animateTo(1f, tween(420, easing = FastOutSlowInEasing)) }
            launch {
                logoScale.animateTo(
                    1f,
                    spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow)
                )
            }
            launch {
                delay(220)
                showTexts = true
                delay(180)
                showBadge = true
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF081A2E),
                        Color(0xFF0F2D4A),
                        Color(0xFF153E63)
                    )
                )
            )
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center
    ) {
        // Subtle ambient light glow in background
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height * 0.44f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ChampagneGold.copy(alpha = 0.20f),
                        Color(0xFF0F766E).copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = size.minDimension * 0.52f * haloPulse
                ),
                center = center,
                radius = size.minDimension * 0.52f * haloPulse
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .widthIn(max = 420.dp)
                .padding(28.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(164.dp)
                    .scale(logoScale.value)
                    .alpha(logoAlpha.value)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokeW = 3.dp.toPx()
                    drawCircle(
                        color = ChampagneGold.copy(alpha = 0.18f),
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                    drawArc(
                        brush = Brush.sweepGradient(
                            listOf(
                                Color.Transparent,
                                ChampagneGold.copy(alpha = 0.85f),
                                Color(0xFF5EEAD4),
                                Color.Transparent
                            )
                        ),
                        startAngle = orbitAngle,
                        sweepAngle = 210f,
                        useCenter = false,
                        topLeft = Offset(strokeW, strokeW),
                        size = Size(size.width - strokeW * 2, size.height - strokeW * 2),
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(30.dp),
                    color = Color(0xFF0F2D4A),
                    shadowElevation = 18.dp,
                    border = BorderStroke(1.5.dp, ChampagneGold.copy(alpha = 0.48f))
                ) {
                    MamoBrandLogo(size = 114.dp)
                }
            }

            Spacer(Modifier.height(28.dp))

            AnimatedVisibility(
                visible = showTexts,
                enter = fadeIn(tween(420)) + slideInVertically(tween(420)) { it / 3 }
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = storeName,
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = storeSubtitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White.copy(alpha = 0.84f),
                        textAlign = TextAlign.Center
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            AnimatedVisibility(
                visible = showBadge,
                enter = fadeIn(tween(380)) + slideInVertically(tween(380)) { it / 2 }
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.White.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = "MAMO Accounting • نظام محاسبة ومخزون ذكي",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color(0xFFFDE68A),
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 7.dp)
                        )
                    }

                    Spacer(Modifier.height(26.dp))

                    // Precision animated progress bar
                    Box(
                        modifier = Modifier
                            .width(150.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White.copy(alpha = 0.16f))
                    ) {
                        val barWidth = 54.dp
                        Box(
                            modifier = Modifier
                                .offset(x = (96.dp * shimmerProgress))
                                .width(barWidth)
                                .height(4.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(ChampagneGold, Color(0xFF5EEAD4))
                                    )
                                )
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MamoWelcomeScreen(
    hasAdmin: Boolean,
    storeName: String,
    storeSubtitle: String,
    onContinueClick: () -> Unit
) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        visible = true
    }

    val heroScale by animateFloatAsState(
        targetValue = if (visible) 1f else 1.06f,
        animationSpec = tween(700, easing = FastOutSlowInEasing),
        label = "heroScale"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DaylightCanvas)
            .safeDrawingPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 580.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Photorealistic Daytime Hero Card
            Card(
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = DaylightSurface),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_welcome_store_hero_1795931427946),
                        contentDescription = "صورة واقعية لمتجر المامو الحديث",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .scale(heroScale)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color(0x220F2D4A),
                                        Color.Transparent,
                                        Color(0xD90F2D4A)
                                    )
                                )
                            )
                    )

                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.White.copy(alpha = 0.92f),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.VerifiedUser,
                                contentDescription = null,
                                tint = EmeraldAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "يعمل 100% دون إنترنت • SQLite",
                                style = MaterialTheme.typography.labelMedium,
                                color = RoyalNavy,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(18.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.5.dp, ChampagneGold.copy(alpha = 0.7f)),
                            shadowElevation = 8.dp
                        ) {
                            MamoBrandLogo(size = 58.dp)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "أهلاً بك في $storeName",
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = storeSubtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.90f)
                            )
                        }
                    }
                }
            }

            // Feature highlights with staggered motion
            AnimatedVisibility(
                visible = visible,
                enter = fadeIn(tween(450)) + slideInVertically(tween(450)) { it / 4 }
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    WelcomeFeatureRow(
                        icon = Icons.Filled.Storage,
                        accent = RoyalNavy,
                        title = "قاعدة بيانات SQLite محلية موثوقة",
                        subtitle = "تسجيل المبيعات والمشتريات والمخزون والديون لحظياً بدون إنترنت"
                    )
                    WelcomeFeatureRow(
                        icon = Icons.Filled.CloudSync,
                        accent = EmeraldAccent,
                        title = "نسخ احتياطي مشفر مزدوج",
                        subtitle = "تشفير AES-256-GCM مع حفظ تلقائي على Render و Google Drive"
                    )
                    WelcomeFeatureRow(
                        icon = Icons.Filled.Analytics,
                        accent = ChampagneGold,
                        title = "أرباح وتقارير دقيقة بالدولار والليرة",
                        subtitle = "حساب تلقائي لتكلفة البضاعة وأرباح اليوم والشهر مع طباعة فواتير"
                    )
                }
            }

            Spacer(Modifier.height(4.dp))

            Button(
                onClick = onContinueClick,
                colors = ButtonDefaults.buttonColors(
                    containerColor = RoyalNavy,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("welcome_continue_button")
            ) {
                Text(
                    text = if (hasAdmin) "متابعة إلى تسجيل الدخول" else "ابدأ الإعداد الآن",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.width(8.dp))
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
            }
        }
    }
}

@Composable
private fun WelcomeFeatureRow(
    icon: ImageVector,
    accent: Color,
    title: String,
    subtitle: String
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = DaylightSurface),
        border = BorderStroke(1.dp, DaylightBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = accent.copy(alpha = 0.12f),
                modifier = Modifier.size(46.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = title, tint = accent)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = RoyalNavy,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = RoyalNavySoft
                )
            }
        }
    }
}

@Composable
private fun DaytimePhotoBanner(
    title: String,
    subtitle: String,
    onBackToWelcome: (() -> Unit)?
) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = DaylightSurface),
        border = BorderStroke(1.dp, DaylightBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(152.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_login_daytime_header_1795931428156),
                contentDescription = "صورة نهارية احترافية لمكتب إدارة المتجر",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color(0x33FFFFFF),
                                Color(0xE6FFFFFF)
                            )
                        )
                    )
            )

            if (onBackToWelcome != null) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.White.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, DaylightBorder),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                ) {
                    TextButton(
                        onClick = onBackToWelcome,
                        modifier = Modifier.height(34.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "رجوع للترحيب",
                            tint = RoyalNavy,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("الترحيب", style = MaterialTheme.typography.labelMedium, color = RoyalNavy)
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(14.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.6f)),
                    shadowElevation = 4.dp
                ) {
                    MamoBrandLogo(size = 54.dp)
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        color = RoyalNavy,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = RoyalNavySoft
                    )
                }
            }
        }
    }
}

@Composable
fun FirstRunSetupScreen(
    firebaseUser: FirebaseUser?,
    isBusy: Boolean,
    errorMessage: String?,
    onGoogleSignInClick: () -> Unit,
    onCompleteSetup: (adminName: String, pin: String, rate: Double, biometric: Boolean) -> Unit,
    onBackToWelcome: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val biometricSupported = remember(activity) {
        activity != null && BiometricAuthHelper.canUseBiometric(activity)
    }

    var adminName by remember { mutableStateOf("أحمد نوار المامو") }
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var rateText by remember { mutableStateOf("13500") }
    var biometricEnabled by remember { mutableStateOf(biometricSupported) }
    var localValidationError by remember { mutableStateOf<String?>(null) }

    val lightFieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = RoyalNavy,
        unfocusedBorderColor = DaylightBorder,
        focusedLabelColor = RoyalNavy,
        unfocusedLabelColor = RoyalNavySoft,
        focusedTextColor = RoyalNavy,
        unfocusedTextColor = RoyalNavy
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DaylightCanvas)
            .safeDrawingPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            DaytimePhotoBanner(
                title = "إعداد متجر المامو",
                subtitle = "تهيئة حساب المدير الوحيد لمرة واحدة • SQLite Offline-First",
                onBackToWelcome = onBackToWelcome
            )

            Card(
                colors = CardDefaults.cardColors(containerColor = DaylightSurface),
                border = BorderStroke(1.dp, DaylightBorder),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = adminName,
                        onValueChange = { adminName = it },
                        label = { Text("اسم المدير (صاحب المتجر)") },
                        singleLine = true,
                        colors = lightFieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("setup_admin_name_input")
                    )

                    OutlinedTextField(
                        value = pin,
                        onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) pin = it },
                        label = { Text("رمز الدخول السري PIN (4 إلى 8 أرقام)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        colors = lightFieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("setup_pin_input")
                    )

                    OutlinedTextField(
                        value = confirmPin,
                        onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) confirmPin = it },
                        label = { Text("تأكيد رمز PIN") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        colors = lightFieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("setup_confirm_pin_input")
                    )

                    OutlinedTextField(
                        value = rateText,
                        onValueChange = { rateText = it },
                        label = { Text("سعر الصرف الافتتاحي (1 دولار = ؟ ل.س)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        colors = lightFieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("setup_exchange_rate_input")
                    )

                    if (biometricSupported) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("قفل التطبيق ببصمة الإصبع", style = MaterialTheme.typography.titleSmall, color = RoyalNavy)
                                Text(
                                    "يُستخدم لفتح حساب المدير بسرعة وأمان",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RoyalNavySoft
                                )
                            }
                            Switch(
                                checked = biometricEnabled,
                                onCheckedChange = { biometricEnabled = it },
                                modifier = Modifier.testTag("setup_biometric_switch")
                            )
                        }
                    }
                }
            }

            // Firebase Auth Google Sign-In for Encrypted Cloud Backups (Render + Google Drive)
            Card(
                colors = CardDefaults.cardColors(containerColor = DaylightSurface),
                border = BorderStroke(1.dp, DaylightBorder),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "التحقق عبر حساب Google (Render + Google Drive)",
                        style = MaterialTheme.typography.titleSmall,
                        color = RoyalNavy,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "كل عمليات المتجر تعمل محلياً على SQLite دون إنترنت. ربط حساب Google يُستخدم للتحقق من الهوية عند رفع واستعادة النسخ الاحتياطية المشفرة على خادم Render و Google Drive.",
                        style = MaterialTheme.typography.bodySmall,
                        color = RoyalNavySoft
                    )
                    if (firebaseUser != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.CloudDone,
                                contentDescription = "مربوط",
                                tint = EmeraldAccent
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "تم الربط: ${firebaseUser.email ?: firebaseUser.uid}",
                                style = MaterialTheme.typography.labelLarge,
                                color = EmeraldAccent
                            )
                        }
                    } else {
                        OutlinedButton(
                            onClick = onGoogleSignInClick,
                            enabled = !isBusy,
                            border = BorderStroke(1.dp, RoyalNavy.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("setup_google_signin_button")
                        ) {
                            Icon(Icons.Filled.AccountCircle, contentDescription = null, tint = RoyalNavy)
                            Spacer(Modifier.width(8.dp))
                            Text("تسجيل الدخول بحساب Google (للنسخ الاحتياطي)", color = RoyalNavy)
                        }
                    }
                }
            }

            val err = localValidationError ?: errorMessage
            AnimatedVisibility(visible = err != null, enter = fadeIn()) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = err.orEmpty(),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Button(
                onClick = {
                    val rate = rateText.toDoubleOrNull()
                    when {
                        adminName.isBlank() -> localValidationError = "يرجى إدخال اسم المدير"
                        pin.length < 4 -> localValidationError = "رمز PIN يجب أن يكون 4 أرقام على الأقل"
                        pin != confirmPin -> localValidationError = "رمزا PIN غير متطابقين"
                        rate == null || rate <= 0.0 -> localValidationError = "يرجى إدخال سعر صرف صالح"
                        else -> {
                            localValidationError = null
                            onCompleteSetup(adminName.trim(), pin, rate, biometricEnabled)
                        }
                    }
                },
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent, contentColor = Color.White),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("complete_setup_button")
            ) {
                if (isBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), color = Color.White)
                } else {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("بدء العمل في متجر المامو", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun PinLoginScreen(
    users: List<UserEntity>,
    isBusy: Boolean,
    errorMessage: String?,
    onPinLogin: (userId: String, pin: String) -> Unit,
    onBiometricUnlock: () -> Unit,
    firebaseUser: FirebaseUser? = null,
    onGoogleSignInClick: (() -> Unit)? = null,
    onBackToWelcome: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val adminUser = remember(users) { users.firstOrNull { it.role == UserRole.ADMIN.name } }
    var selectedUserId by remember(users) { mutableStateOf(users.firstOrNull()?.id ?: "") }
    val selectedUser = remember(users, selectedUserId) {
        users.firstOrNull { it.id == selectedUserId } ?: users.firstOrNull()
    }
    var pin by remember { mutableStateOf("") }

    val showBiometric = selectedUser?.role == UserRole.ADMIN.name &&
        selectedUser.biometricEnabled &&
        activity != null &&
        BiometricAuthHelper.canUseBiometric(activity)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DaylightCanvas)
            .safeDrawingPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 500.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            DaytimePhotoBanner(
                title = "تسجيل الدخول",
                subtitle = "اختر الحساب وأدخل رمز PIN للعمل أو اربط Google للنسخ السحابي",
                onBackToWelcome = onBackToWelcome
            )

            // User selector (Strictly no "Register as Admin" option!)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                users.forEach { user ->
                    val isSelected = user.id == selectedUser?.id
                    val isAdmin = user.role == UserRole.ADMIN.name
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedUserId = user.id
                                pin = ""
                            }
                            .testTag("user_select_${user.id}"),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) RoyalNavy else DaylightBorder
                        ),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) DaylightTint else DaylightSurface
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (isAdmin) RoyalNavy.copy(alpha = 0.12f) else EmeraldAccent.copy(alpha = 0.12f),
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (isAdmin) Icons.Filled.AdminPanelSettings else Icons.Filled.Person,
                                        contentDescription = user.name,
                                        tint = if (isAdmin) RoyalNavy else EmeraldAccent
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(user.name, style = MaterialTheme.typography.titleSmall, color = RoyalNavy, fontWeight = FontWeight.Bold)
                                Text(
                                    text = if (isAdmin) "المدير العام" else "موظف مبيعات",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RoyalNavySoft
                                )
                            }
                        }
                    }
                }
            }

            // PIN dots display with spring bounce
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(4.coerceAtLeast(pin.length.coerceAtMost(8))) { idx ->
                    val filled = idx < pin.length
                    val dotScale by animateFloatAsState(
                        targetValue = if (filled) 1.18f else 1f,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                        label = "dotScale_$idx"
                    )
                    Surface(
                        modifier = Modifier
                            .size(16.dp)
                            .scale(dotScale),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, if (filled) RoyalNavy else DaylightBorder),
                        color = if (filled) RoyalNavy else DaylightSurface
                    ) {}
                }
            }

            if (errorMessage != null) {
                Text(
                    text = errorMessage,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center
                )
            }

            // Crisp Daytime Numeric Keypad
            val keys = listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9"),
                listOf("C", "0", "⌫")
            )
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                keys.forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        row.forEach { key ->
                            Surface(
                                shape = CircleShape,
                                color = DaylightSurface,
                                border = BorderStroke(1.dp, DaylightBorder),
                                shadowElevation = 2.dp,
                                modifier = Modifier
                                    .size(64.dp)
                                    .clickable(enabled = !isBusy) {
                                        when (key) {
                                            "C" -> pin = ""
                                            "⌫" -> if (pin.isNotEmpty()) pin = pin.dropLast(1)
                                            else -> if (pin.length < 8) pin += key
                                        }
                                    }
                                    .testTag("pin_key_$key")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (key == "⌫") {
                                        Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = "مسح", tint = RoyalNavy)
                                    } else {
                                        Text(
                                            key,
                                            style = MaterialTheme.typography.titleLarge,
                                            color = if (key == "C") EmeraldAccent else RoyalNavy,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (showBiometric && activity != null) {
                    OutlinedButton(
                        onClick = {
                            BiometricAuthHelper.authenticate(
                                activity = activity,
                                onSuccess = onBiometricUnlock,
                                onError = {}
                            )
                        },
                        border = BorderStroke(1.dp, RoyalNavy.copy(alpha = 0.4f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .testTag("biometric_login_button")
                    ) {
                        Icon(Icons.Filled.Fingerprint, contentDescription = "البصمة", tint = RoyalNavy)
                        Spacer(Modifier.width(6.dp))
                        Text("البصمة", color = RoyalNavy)
                    }
                }

                Button(
                    onClick = {
                        selectedUser?.let { onPinLogin(it.id, pin) }
                    },
                    enabled = !isBusy && pin.length >= 4 && selectedUser != null,
                    colors = ButtonDefaults.buttonColors(containerColor = RoyalNavy, contentColor = Color.White),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(52.dp)
                        .testTag("pin_submit_button")
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White)
                    } else {
                        Text("دخول للمتجر", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (onGoogleSignInClick != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = DaylightSurface,
                    border = BorderStroke(1.dp, DaylightBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = if (firebaseUser != null) Icons.Filled.CloudDone else Icons.Filled.AccountCircle,
                                contentDescription = null,
                                tint = if (firebaseUser != null) EmeraldAccent else RoyalNavySoft
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = firebaseUser?.email ?: "حساب Google للنسخ السحابي (Render / Drive)",
                                style = MaterialTheme.typography.labelMedium,
                                color = RoyalNavy
                            )
                        }
                        if (firebaseUser == null) {
                            TextButton(onClick = onGoogleSignInClick, enabled = !isBusy) {
                                Text("ربط Google", color = EmeraldAccent, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            if (adminUser == null) {
                Text("جاري التحقق من الحسابات...", style = MaterialTheme.typography.bodySmall, color = RoyalNavySoft)
            }
        }
    }
}
